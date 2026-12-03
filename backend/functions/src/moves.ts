import * as crypto from "node:crypto";
import * as fs from "node:fs";
import * as path from "node:path";
import { getAuth } from "firebase-admin/auth";
import { FieldValue, Firestore, getFirestore, Timestamp } from "firebase-admin/firestore";
import { logger } from "firebase-functions/v2";
import { CallableRequest, HttpsError, onCall } from "firebase-functions/v2/https";
import { generateJoinCode, JOIN_CODE_LENGTH, normaliseCode } from "./codes";
import {
  assertJoinNotThrottled,
  JOIN_CODE_TTL_MS,
  MAX_MEMBERS_PER_MOVE,
  MAX_OWNED_MOVES,
  recordFailedJoinAttempt,
} from "./limits";
import { buildSeed, isValidCalendarDate, PlannerTemplate } from "./seed";

export const FUNCTIONS_REGION = process.env.SMOOTH_MOVES_REGION || "us-central1";
export const ENFORCE_APP_CHECK = process.env.SMOOTH_MOVES_ENFORCE_APP_CHECK === "true";

export const CALLABLE_OPTIONS = {
  region: FUNCTIONS_REGION,
  enforceAppCheck: ENFORCE_APP_CHECK,
} as const;

export const INVALID_JOIN_CODE_MESSAGE = "That code is not valid or has expired";

const UUID_V4_REGEX = /^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/;

let cachedTemplate: PlannerTemplate | null = null;

export function loadPlannerTemplate(): PlannerTemplate {
  if (cachedTemplate) {
    return cachedTemplate;
  }
  const candidates = [
    path.resolve(__dirname, "../templates/planner.v1.json"),
    path.resolve(__dirname, "../../templates/planner.v1.json"),
  ];
  for (const candidate of candidates) {
    if (fs.existsSync(candidate)) {
      cachedTemplate = JSON.parse(fs.readFileSync(candidate, "utf8")) as PlannerTemplate;
      return cachedTemplate;
    }
  }
  throw new Error("Planner template file planner.v1.json not found.");
}

export function requireAuthUid(request: CallableRequest<unknown>): string {
  const uid = request.auth?.uid;
  if (!uid) {
    throw new HttpsError("unauthenticated", "You must be signed in.");
  }
  return uid;
}

export function assertUuidV4(value: unknown, label = "id"): string {
  if (typeof value !== "string" || !UUID_V4_REGEX.test(value)) {
    throw new HttpsError("invalid-argument", `Invalid ${label}.`);
  }
  return value;
}

export async function resolveCallerDisplayName(
  db: Firestore,
  uid: string,
  tokenName?: unknown,
): Promise<string> {
  const userSnap = await db.collection("users").doc(uid).get();
  const storedName = userSnap.data()?.displayName;
  if (typeof storedName === "string" && storedName.trim().length > 0) {
    return storedName.trim().slice(0, 60);
  }
  if (typeof tokenName === "string" && tokenName.trim().length > 0) {
    return tokenName.trim().slice(0, 60);
  }
  try {
    const authUser = await getAuth().getUser(uid);
    if (authUser.displayName && authUser.displayName.trim().length > 0) {
      return authUser.displayName.trim().slice(0, 60);
    }
  } catch {
    // Fallback to "Me" if Auth profile lookup is unavailable.
  }
  return "Me";
}

async function allocateUniqueJoinCode(db: Firestore): Promise<string> {
  for (let attempt = 0; attempt < 8; attempt++) {
    const candidate = generateJoinCode();
    const existing = await db.collection("joinCodes").doc(candidate).get();
    if (!existing.exists) {
      return candidate;
    }
  }
  throw new HttpsError("already-exists", "Could not allocate a unique join code. Please try again.");
}

export async function detachMemberFromMove(
  db: Firestore,
  moveId: string,
  targetUid: string,
  actorUid: string,
): Promise<void> {
  const linkedPeopleSnap = await db
    .collection("moves")
    .doc(moveId)
    .collection("people")
    .where("linkedUid", "==", targetUid)
    .get();

  await db.runTransaction(async (tx) => {
    const moveRef = db.collection("moves").doc(moveId);
    const memberRef = moveRef.collection("members").doc(targetUid);
    const userMoveRef = db.collection("users").doc(targetUid).collection("moveRefs").doc(moveId);

    const [moveSnap, memberSnap] = await Promise.all([tx.get(moveRef), tx.get(memberRef)]);
    const peopleSnaps = await Promise.all(linkedPeopleSnap.docs.map((d) => tx.get(d.ref)));

    tx.delete(userMoveRef);
    if (memberSnap.exists) {
      tx.delete(memberRef);
      if (moveSnap.exists) {
        const currentCount = Number(moveSnap.data()?.memberCount ?? 1);
        tx.update(moveRef, {
          memberCount: Math.max(1, currentCount - 1),
          updatedAt: FieldValue.serverTimestamp(),
          updatedBy: actorUid,
        });
      }
    }

    for (const pSnap of peopleSnaps) {
      if (pSnap.exists && pSnap.data()?.linkedUid === targetUid) {
        tx.update(pSnap.ref, {
          linkedUid: null,
          updatedAt: FieldValue.serverTimestamp(),
          updatedBy: actorUid,
        });
      }
    }
  });
}

export async function purgeMoveCompletely(db: Firestore, moveId: string): Promise<void> {
  const moveRef = db.collection("moves").doc(moveId);
  const [moveSnap, membersSnap, joinCodesSnap] = await Promise.all([
    moveRef.get(),
    moveRef.collection("members").get(),
    db.collection("joinCodes").where("moveId", "==", moveId).get(),
  ]);

  const memberUids = new Set<string>();
  if (typeof moveSnap.data()?.ownerUid === "string") {
    memberUids.add(moveSnap.data()!.ownerUid as string);
  }
  for (const docSnap of membersSnap.docs) {
    memberUids.add(docSnap.id);
  }

  const refsToDelete = [
    ...Array.from(memberUids).map((mUid) =>
      db.collection("users").doc(mUid).collection("moveRefs").doc(moveId),
    ),
    ...joinCodesSnap.docs.map((d) => d.ref),
  ];

  for (let i = 0; i < refsToDelete.length; i += 400) {
    const batch = db.batch();
    for (const ref of refsToDelete.slice(i, i + 400)) {
      batch.delete(ref);
    }
    await batch.commit();
  }

  await db.recursiveDelete(moveRef);
}

export const createMove = onCall(CALLABLE_OPTIONS, async (request) => {
  const uid = requireAuthUid(request);
  const payload = (request.data ?? {}) as Record<string, unknown>;

  if (typeof payload.name !== "string") {
    throw new HttpsError("invalid-argument", "Move name is required.");
  }
  const trimmedName = payload.name.trim();
  if (trimmedName.length < 1 || trimmedName.length > 80 || payload.name.length > 80) {
    throw new HttpsError("invalid-argument", "Move name must be between 1 and 80 characters.");
  }

  let moveDate: string | null = null;
  if (payload.moveDate !== undefined && payload.moveDate !== null) {
    if (!isValidCalendarDate(payload.moveDate)) {
      throw new HttpsError("invalid-argument", "Move date must be a valid YYYY-MM-DD calendar date.");
    }
    moveDate = payload.moveDate;
  }

  const db = getFirestore();
  const ownedSnap = await db.collection("moves").where("ownerUid", "==", uid).get();
  if (ownedSnap.size >= MAX_OWNED_MOVES) {
    throw new HttpsError("resource-exhausted", "You can own at most 5 moves.");
  }

  const moveId = crypto.randomUUID().toLowerCase();
  const joinCode = await allocateUniqueJoinCode(db);
  const displayName = await resolveCallerDisplayName(db, uid, request.auth?.token?.name);
  const template = loadPlannerTemplate();

  const serverNow = FieldValue.serverTimestamp();
  const expiresAt = Timestamp.fromMillis(Date.now() + JOIN_CODE_TTL_MS);
  const seed = buildSeed(template, { createdBy: uid, timestamp: serverNow, moveDate });

  const batch = db.batch();
  const moveRef = db.collection("moves").doc(moveId);

  batch.set(moveRef, {
    name: trimmedName,
    ownerUid: uid,
    moveDate,
    currency: "USD",
    budgetTotalMinor: null,
    memberCount: 1,
    templateVersion: seed.templateVersion,
    schemaVersion: 3,
    createdAt: serverNow,
    createdBy: uid,
    updatedAt: serverNow,
    updatedBy: uid,
  });

  batch.set(moveRef.collection("members").doc(uid), {
    role: "OWNER",
    displayName,
    joinedAt: serverNow,
    linkedPersonId: null,
  });

  batch.set(db.collection("users").doc(uid).collection("moveRefs").doc(moveId), {
    role: "OWNER",
    joinedAt: serverNow,
  });

  batch.set(db.collection("joinCodes").doc(joinCode), {
    moveId,
    createdBy: uid,
    createdAt: serverNow,
    expiresAt,
    revokedAt: null,
  });

  batch.set(moveRef.collection("private").doc("join"), {
    code: joinCode,
    expiresAt,
    createdAt: serverNow,
  });

  for (const taskDoc of seed.tasks) {
    batch.set(moveRef.collection("tasks").doc(taskDoc.id), taskDoc.data);
  }
  for (const catDoc of seed.categories) {
    batch.set(moveRef.collection("categories").doc(catDoc.id), catDoc.data);
  }
  for (const spcDoc of seed.spaces) {
    batch.set(moveRef.collection("spaces").doc(spcDoc.id), spcDoc.data);
  }

  await batch.commit();
  logger.info("Move created", { moveId });
  return { moveId, joinCode };
});

export const joinMove = onCall(CALLABLE_OPTIONS, async (request) => {
  const uid = requireAuthUid(request);
  const payload = (request.data ?? {}) as Record<string, unknown>;
  const normalised = normaliseCode(payload.code, JOIN_CODE_LENGTH);
  if (!normalised) {
    throw new HttpsError("invalid-argument", "Enter a valid 10-character join code.");
  }

  const db = getFirestore();
  const nowMs = Date.now();
  await assertJoinNotThrottled(db, uid, nowMs);

  const codeRef = db.collection("joinCodes").doc(normalised);
  const codeSnap = await codeRef.get();
  const codeData = codeSnap.data();

  const isExpiredOrRevoked =
    !codeSnap.exists ||
    !codeData ||
    codeData.revokedAt != null ||
    !(codeData.expiresAt instanceof Timestamp) ||
    codeData.expiresAt.toMillis() <= nowMs ||
    typeof codeData.moveId !== "string";

  if (isExpiredOrRevoked) {
    await recordFailedJoinAttempt(db, uid, nowMs);
    throw new HttpsError("not-found", INVALID_JOIN_CODE_MESSAGE);
  }

  const moveId = codeData.moveId as string;
  const displayName = await resolveCallerDisplayName(db, uid, request.auth?.token?.name);

  await db.runTransaction(async (tx) => {
    const moveRef = db.collection("moves").doc(moveId);
    const memberRef = moveRef.collection("members").doc(uid);
    const userMoveRef = db.collection("users").doc(uid).collection("moveRefs").doc(moveId);

    const [freshCodeSnap, moveSnap, memberSnap] = await Promise.all([
      tx.get(codeRef),
      tx.get(moveRef),
      tx.get(memberRef),
    ]);

    const freshCode = freshCodeSnap.data();
    if (
      !freshCodeSnap.exists ||
      !freshCode ||
      freshCode.revokedAt != null ||
      !(freshCode.expiresAt instanceof Timestamp) ||
      freshCode.expiresAt.toMillis() <= Date.now() ||
      !moveSnap.exists
    ) {
      throw new HttpsError("not-found", INVALID_JOIN_CODE_MESSAGE);
    }

    if (memberSnap.exists) {
      return;
    }

    const currentCount = Number(moveSnap.data()?.memberCount ?? 0);
    if (currentCount >= MAX_MEMBERS_PER_MOVE) {
      throw new HttpsError("failed-precondition", "This move already has 10 members.");
    }

    const serverNow = FieldValue.serverTimestamp();
    tx.set(memberRef, {
      role: "MEMBER",
      displayName,
      joinedAt: serverNow,
      linkedPersonId: null,
    });
    tx.set(userMoveRef, {
      role: "MEMBER",
      joinedAt: serverNow,
    });
    tx.update(moveRef, {
      memberCount: currentCount + 1,
      updatedAt: serverNow,
      updatedBy: uid,
    });
  });

  logger.info("Member joined move", { moveId });
  return { moveId };
});

export const rotateJoinCode = onCall(CALLABLE_OPTIONS, async (request) => {
  const uid = requireAuthUid(request);
  const payload = (request.data ?? {}) as Record<string, unknown>;
  const moveId = assertUuidV4(payload.moveId, "moveId");

  const db = getFirestore();
  const newCode = await allocateUniqueJoinCode(db);
  const existingCodesSnap = await db.collection("joinCodes").where("moveId", "==", moveId).get();

  await db.runTransaction(async (tx) => {
    const moveRef = db.collection("moves").doc(moveId);
    const memberRef = moveRef.collection("members").doc(uid);
    const privateJoinRef = moveRef.collection("private").doc("join");

    const [moveSnap, memberSnap, privateJoinSnap] = await Promise.all([
      tx.get(moveRef),
      tx.get(memberRef),
      tx.get(privateJoinRef),
    ]);

    if (!moveSnap.exists) {
      throw new HttpsError("not-found", "Move not found.");
    }
    if (moveSnap.data()?.ownerUid !== uid || memberSnap.data()?.role !== "OWNER") {
      throw new HttpsError("permission-denied", "Only the move owner can rotate the join code.");
    }

    const codeSnaps = await Promise.all(existingCodesSnap.docs.map((d) => tx.get(d.ref)));
    const serverNow = FieldValue.serverTimestamp();
    const expiresAt = Timestamp.fromMillis(Date.now() + JOIN_CODE_TTL_MS);

    for (const cSnap of codeSnaps) {
      if (cSnap.exists && cSnap.data()?.revokedAt == null) {
        tx.update(cSnap.ref, { revokedAt: serverNow });
      }
    }

    const currentPrivateCode = privateJoinSnap.data()?.code;
    if (typeof currentPrivateCode === "string" && !existingCodesSnap.docs.some((d) => d.id === currentPrivateCode)) {
      tx.set(db.collection("joinCodes").doc(currentPrivateCode), { revokedAt: serverNow }, { merge: true });
    }

    tx.set(db.collection("joinCodes").doc(newCode), {
      moveId,
      createdBy: uid,
      createdAt: serverNow,
      expiresAt,
      revokedAt: null,
    });
    tx.set(privateJoinRef, {
      code: newCode,
      expiresAt,
      createdAt: serverNow,
    });
  });

  logger.info("Join code rotated", { moveId });
  return { joinCode: newCode };
});

export const removeMember = onCall(CALLABLE_OPTIONS, async (request) => {
  const callerUid = requireAuthUid(request);
  const payload = (request.data ?? {}) as Record<string, unknown>;
  const moveId = assertUuidV4(payload.moveId, "moveId");
  if (typeof payload.uid !== "string" || payload.uid.trim().length === 0) {
    throw new HttpsError("invalid-argument", "Target member uid is required.");
  }
  const targetUid = payload.uid.trim();

  const db = getFirestore();
  const moveRef = db.collection("moves").doc(moveId);
  const [moveSnap, callerMemberSnap] = await Promise.all([
    moveRef.get(),
    moveRef.collection("members").doc(callerUid).get(),
  ]);

  if (!moveSnap.exists) {
    throw new HttpsError("not-found", "Move not found.");
  }
  if (moveSnap.data()?.ownerUid !== callerUid || callerMemberSnap.data()?.role !== "OWNER") {
    throw new HttpsError("permission-denied", "Only the move owner can remove members.");
  }
  if (targetUid === callerUid || targetUid === moveSnap.data()?.ownerUid) {
    throw new HttpsError("failed-precondition", "The move owner cannot remove themselves.");
  }

  await detachMemberFromMove(db, moveId, targetUid, callerUid);
  logger.info("Member removed from move", { moveId });
  return {};
});

export const leaveMove = onCall(CALLABLE_OPTIONS, async (request) => {
  const callerUid = requireAuthUid(request);
  const payload = (request.data ?? {}) as Record<string, unknown>;
  const moveId = assertUuidV4(payload.moveId, "moveId");

  const db = getFirestore();
  const moveRef = db.collection("moves").doc(moveId);
  const [moveSnap, memberSnap] = await Promise.all([
    moveRef.get(),
    moveRef.collection("members").doc(callerUid).get(),
  ]);

  if (!moveSnap.exists) {
    throw new HttpsError("not-found", "Move not found.");
  }
  if (!memberSnap.exists) {
    throw new HttpsError("permission-denied", "You are not a member of this move.");
  }
  if (moveSnap.data()?.ownerUid === callerUid || memberSnap.data()?.role === "OWNER") {
    throw new HttpsError(
      "failed-precondition",
      "The move owner cannot leave. Delete the move or remove other members first.",
    );
  }

  await detachMemberFromMove(db, moveId, callerUid, callerUid);
  logger.info("Member left move", { moveId });
  return {};
});

export const deleteMove = onCall(CALLABLE_OPTIONS, async (request) => {
  const callerUid = requireAuthUid(request);
  const payload = (request.data ?? {}) as Record<string, unknown>;
  const moveId = assertUuidV4(payload.moveId, "moveId");

  const db = getFirestore();
  const moveRef = db.collection("moves").doc(moveId);
  const [moveSnap, callerMemberSnap] = await Promise.all([
    moveRef.get(),
    moveRef.collection("members").doc(callerUid).get(),
  ]);

  // Safe idempotent no-op if the move has already been completely deleted
  if (!moveSnap.exists && !callerMemberSnap.exists) {
    const lingeringRef = db.collection("users").doc(callerUid).collection("moveRefs").doc(moveId);
    const lingeringSnap = await lingeringRef.get();
    if (lingeringSnap.exists && lingeringSnap.data()?.role === "OWNER") {
      await purgeMoveCompletely(db, moveId);
    }
    return {};
  }

  if (moveSnap.data()?.ownerUid !== callerUid && callerMemberSnap.data()?.role !== "OWNER") {
    throw new HttpsError("permission-denied", "Only the move owner can delete this move.");
  }

  await purgeMoveCompletely(db, moveId);
  logger.info("Move deleted", { moveId });
  return {};
});
