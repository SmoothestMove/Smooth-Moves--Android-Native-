import * as crypto from "node:crypto";
import * as fs from "node:fs";
import * as path from "node:path";
import { getAuth } from "firebase-admin/auth";
import { FieldValue, Firestore, getFirestore, Timestamp } from "firebase-admin/firestore";
import { logger } from "firebase-functions/v2";
import { CallableRequest, HttpsError, onCall } from "firebase-functions/v2/https";
import {
  deriveInitialsFromName,
  generateJoinCode,
  JOIN_CODE_LENGTH,
  normaliseCode,
  normaliseInitials,
} from "./codes";
import {
  assertJoinNotThrottled,
  JOIN_CODE_TTL_MS,
  MAX_MEMBERS_PER_MOVE,
  MAX_OWNED_MOVES,
  recordFailedJoinAttempt,
} from "./limits";
import {
  buildSeed,
  isValidCalendarDate,
  PaletteColor,
  PlannerTemplate,
  VALID_COLORS,
} from "./seed";

export const FUNCTIONS_REGION = process.env.SMOOTH_MOVES_REGION || "us-central1";
export const ENFORCE_APP_CHECK = process.env.SMOOTH_MOVES_ENFORCE_APP_CHECK === "true";

export const CALLABLE_OPTIONS = {
  region: FUNCTIONS_REGION,
  enforceAppCheck: ENFORCE_APP_CHECK,
} as const;

export const INVALID_JOIN_CODE_MESSAGE = "That code is not valid or has expired";

export type JoinCodeType = "MEMBER_ROSTER" | "HELPER";

export interface RosterSlotInput {
  name: string;
  initials: string;
  color: PaletteColor;
}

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

export async function resolveCallerProfile(
  db: Firestore,
  uid: string,
  tokenName?: unknown,
): Promise<{ displayName: string; initials: string }> {
  const userSnap = await db.collection("users").doc(uid).get();
  const userData = userSnap.data();
  let displayName = "";

  const storedName = userData?.displayName;
  if (typeof storedName === "string" && storedName.trim().length > 0) {
    displayName = storedName.trim().slice(0, 60);
  } else if (typeof tokenName === "string" && tokenName.trim().length > 0) {
    displayName = tokenName.trim().slice(0, 60);
  } else {
    try {
      const authUser = await getAuth().getUser(uid);
      if (authUser.displayName && authUser.displayName.trim().length > 0) {
        displayName = authUser.displayName.trim().slice(0, 60);
      }
    } catch {
      // Fallback to "Me" if Auth profile lookup is unavailable.
    }
  }
  if (!displayName) {
    displayName = "Me";
  }

  const storedInitials = normaliseInitials(userData?.initials);
  const initials = storedInitials ?? deriveInitialsFromName(displayName);
  return { displayName, initials };
}

export async function resolveCallerDisplayName(
  db: Firestore,
  uid: string,
  tokenName?: unknown,
): Promise<string> {
  const profile = await resolveCallerProfile(db, uid, tokenName);
  return profile.displayName;
}

async function allocateUniqueJoinCode(db: Firestore, exclude?: Set<string>): Promise<string> {
  for (let attempt = 0; attempt < 12; attempt++) {
    const candidate = generateJoinCode();
    if (exclude?.has(candidate)) {
      continue;
    }
    const existing = await db.collection("joinCodes").doc(candidate).get();
    if (!existing.exists) {
      return candidate;
    }
  }
  throw new HttpsError("already-exists", "Could not allocate a unique join code. Please try again.");
}

function parseRosterInputs(rawRoster: unknown, ownerInitials: string): RosterSlotInput[] {
  if (rawRoster === undefined || rawRoster === null) {
    return [];
  }
  if (!Array.isArray(rawRoster)) {
    throw new HttpsError("invalid-argument", "Roster must be an array.");
  }
  if (rawRoster.length > MAX_MEMBERS_PER_MOVE - 1) {
    throw new HttpsError("invalid-argument", "A move can have at most 9 additional roster members.");
  }

  const seenInitials = new Set<string>([ownerInitials]);
  const parsed: RosterSlotInput[] = [];

  for (let idx = 0; idx < rawRoster.length; idx++) {
    const entry = rawRoster[idx] as Record<string, unknown> | null;
    if (!entry || typeof entry !== "object") {
      throw new HttpsError("invalid-argument", "Invalid roster member entry.");
    }
    if (typeof entry.name !== "string") {
      throw new HttpsError("invalid-argument", "Each roster member needs a name.");
    }
    const trimmedName = entry.name.trim();
    if (trimmedName.length < 1 || trimmedName.length > 60) {
      throw new HttpsError("invalid-argument", "Roster member names must be 1 to 60 characters.");
    }
    const rawInit = entry.initials !== undefined ? entry.initials : deriveInitialsFromName(trimmedName);
    const cleanInit = normaliseInitials(rawInit);
    if (!cleanInit) {
      throw new HttpsError("invalid-argument", "Roster member initials must be 1 to 3 letters (A-Z).");
    }
    if (seenInitials.has(cleanInit)) {
      throw new HttpsError(
        "invalid-argument",
        `Duplicate member initials '${cleanInit}'. Each member must have unique initials.`,
      );
    }
    seenInitials.add(cleanInit);

    const rawColor = typeof entry.color === "string" ? entry.color : VALID_COLORS[(idx + 1) % VALID_COLORS.length];
    if (!(VALID_COLORS as readonly string[]).includes(rawColor)) {
      throw new HttpsError("invalid-argument", "Invalid roster member color.");
    }

    parsed.push({
      name: trimmedName,
      initials: cleanInit,
      color: rawColor as PaletteColor,
    });
  }

  return parsed;
}

export async function detachMemberFromMove(
  db: Firestore,
  moveId: string,
  targetUid: string,
  actorUid: string,
): Promise<void> {
  const [linkedPeopleSnap, claimedRosterSnap] = await Promise.all([
    db.collection("moves").doc(moveId).collection("people").where("linkedUid", "==", targetUid).get(),
    db.collection("moves").doc(moveId).collection("roster").where("claimedByUid", "==", targetUid).get(),
  ]);

  await db.runTransaction(async (tx) => {
    const moveRef = db.collection("moves").doc(moveId);
    const memberRef = moveRef.collection("members").doc(targetUid);
    const userMoveRef = db.collection("users").doc(targetUid).collection("moveRefs").doc(moveId);

    const [moveSnap, memberSnap] = await Promise.all([tx.get(moveRef), tx.get(memberRef)]);
    const peopleSnaps = await Promise.all(linkedPeopleSnap.docs.map((d) => tx.get(d.ref)));
    const rosterSnaps = await Promise.all(claimedRosterSnap.docs.map((d) => tx.get(d.ref)));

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

    for (const rSnap of rosterSnaps) {
      if (rSnap.exists && rSnap.data()?.claimedByUid === targetUid) {
        tx.update(rSnap.ref, {
          claimedByUid: null,
          claimedAt: null,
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

  const callerProfile = await resolveCallerProfile(db, uid, request.auth?.token?.name);
  let ownerInitials = callerProfile.initials;
  if (payload.creatorInitials !== undefined && payload.creatorInitials !== null) {
    const explicitInit = normaliseInitials(payload.creatorInitials);
    if (!explicitInit) {
      throw new HttpsError("invalid-argument", "Initials must be 1 to 3 uppercase letters (A-Z).");
    }
    ownerInitials = explicitInit;
  }

  const rosterInputs = parseRosterInputs(payload.roster, ownerInitials);

  const moveId = crypto.randomUUID().toLowerCase();
  const helperCode = await allocateUniqueJoinCode(db);
  const memberCode = await allocateUniqueJoinCode(db, new Set([helperCode]));
  const template = loadPlannerTemplate();

  const serverNow = FieldValue.serverTimestamp();
  const expiresAt = Timestamp.fromMillis(Date.now() + JOIN_CODE_TTL_MS);
  const seed = buildSeed(template, { createdBy: uid, timestamp: serverNow, moveDate });

  const provenance = {
    createdAt: serverNow,
    createdBy: uid,
    updatedAt: serverNow,
    updatedBy: uid,
  };

  const batch = db.batch();
  const moveRef = db.collection("moves").doc(moveId);
  const ownerPersonId = crypto.randomUUID().toLowerCase();

  batch.set(moveRef, {
    name: trimmedName,
    ownerUid: uid,
    moveDate,
    currency: "USD",
    budgetTotalMinor: null,
    memberCount: 1,
    templateVersion: seed.templateVersion,
    schemaVersion: 3,
    ...provenance,
  });

  batch.set(moveRef.collection("people").doc(ownerPersonId), {
    name: callerProfile.displayName,
    initials: ownerInitials,
    color: "ORANGE",
    roleKind: "MEMBER",
    linkedUid: uid,
    archivedAt: null,
    ...provenance,
  });

  batch.set(moveRef.collection("members").doc(uid), {
    role: "OWNER",
    displayName: callerProfile.displayName,
    initials: ownerInitials,
    joinedAt: serverNow,
    linkedPersonId: ownerPersonId,
  });

  batch.set(db.collection("users").doc(uid).collection("moveRefs").doc(moveId), {
    role: "OWNER",
    joinedAt: serverNow,
  });

  for (const slot of rosterInputs) {
    const rosterId = crypto.randomUUID().toLowerCase();
    const slotPersonId = crypto.randomUUID().toLowerCase();

    batch.set(moveRef.collection("people").doc(slotPersonId), {
      name: slot.name,
      initials: slot.initials,
      color: slot.color,
      roleKind: "MEMBER",
      linkedUid: null,
      archivedAt: null,
      ...provenance,
    });

    batch.set(moveRef.collection("roster").doc(rosterId), {
      name: slot.name,
      initials: slot.initials,
      color: slot.color,
      personId: slotPersonId,
      claimedByUid: null,
      claimedAt: null,
      ...provenance,
    });
  }

  batch.set(db.collection("joinCodes").doc(helperCode), {
    moveId,
    codeType: "HELPER",
    createdBy: uid,
    createdAt: serverNow,
    expiresAt,
    revokedAt: null,
  });

  batch.set(db.collection("joinCodes").doc(memberCode), {
    moveId,
    codeType: "MEMBER_ROSTER",
    createdBy: uid,
    createdAt: serverNow,
    expiresAt,
    revokedAt: null,
  });

  batch.set(moveRef.collection("private").doc("join"), {
    code: helperCode,
    expiresAt,
    helperCode,
    helperCodeExpiresAt: expiresAt,
    memberCode,
    memberCodeExpiresAt: expiresAt,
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
  logger.info("Move created", { moveId, rosterCount: rosterInputs.length });
  return {
    moveId,
    joinCode: helperCode,
    helperCode,
    memberCode,
  };
});

async function resolveValidJoinCodeDoc(
  db: Firestore,
  uid: string,
  rawCode: unknown,
): Promise<{
  normalised: string;
  codeRef: FirebaseFirestore.DocumentReference;
  moveId: string;
  codeType: JoinCodeType;
}> {
  const normalised = normaliseCode(rawCode, JOIN_CODE_LENGTH);
  if (!normalised) {
    throw new HttpsError("invalid-argument", "Enter a valid 10-character join code.");
  }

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

  const codeType: JoinCodeType =
    codeData.codeType === "MEMBER_ROSTER" ? "MEMBER_ROSTER" : "HELPER";

  return {
    normalised,
    codeRef,
    moveId: codeData.moveId as string,
    codeType,
  };
}

export const inspectJoinCode = onCall(CALLABLE_OPTIONS, async (request) => {
  const uid = requireAuthUid(request);
  const payload = (request.data ?? {}) as Record<string, unknown>;
  const db = getFirestore();

  const { moveId, codeType } = await resolveValidJoinCodeDoc(db, uid, payload.code);
  const moveRef = db.collection("moves").doc(moveId);
  const [moveSnap, memberSnap, allMembersSnap, rosterSnap] = await Promise.all([
    moveRef.get(),
    moveRef.collection("members").doc(uid).get(),
    codeType === "MEMBER_ROSTER" ? moveRef.collection("members").get() : Promise.resolve(null),
    codeType === "MEMBER_ROSTER" ? moveRef.collection("roster").get() : Promise.resolve(null),
  ]);

  if (!moveSnap.exists) {
    throw new HttpsError("not-found", INVALID_JOIN_CODE_MESSAGE);
  }

  const alreadyJoinedRole = memberSnap.exists ? String(memberSnap.data()?.role ?? "HELPER") : null;
  const unclaimedRoster =
    codeType === "MEMBER_ROSTER" && rosterSnap
      ? rosterSnap.docs
          .filter((d) => d.data().claimedByUid == null)
          .map((d) => ({
            rosterId: d.id,
            name: String(d.data().name ?? ""),
            initials: String(d.data().initials ?? ""),
            color: String(d.data().color ?? "BLUE"),
          }))
      : [];

  const takenInitialsSet = new Set<string>();
  if (codeType === "MEMBER_ROSTER") {
    for (const mDoc of allMembersSnap?.docs ?? []) {
      const mRole = String(mDoc.data().role ?? "");
      if (mRole === "OWNER" || mRole === "MEMBER") {
        const clean = normaliseInitials(mDoc.data().initials);
        if (clean) takenInitialsSet.add(clean);
      }
    }
    for (const rDoc of rosterSnap?.docs ?? []) {
      if (rDoc.data().claimedByUid == null) {
        const clean = normaliseInitials(rDoc.data().initials);
        if (clean) takenInitialsSet.add(clean);
      }
    }
  }

  return {
    moveId,
    moveName: String(moveSnap.data()?.name ?? ""),
    codeType,
    alreadyJoinedRole,
    unclaimedRoster,
    takenMemberInitials: Array.from(takenInitialsSet).sort(),
  };
});

export const joinMove = onCall(CALLABLE_OPTIONS, async (request) => {
  const uid = requireAuthUid(request);
  const payload = (request.data ?? {}) as Record<string, unknown>;
  const db = getFirestore();

  const { codeRef, moveId, codeType } = await resolveValidJoinCodeDoc(db, uid, payload.code);
  const callerProfile = await resolveCallerProfile(db, uid, request.auth?.token?.name);

  let requestedRosterId: string | null = null;
  const joinAsNewMember = codeType === "MEMBER_ROSTER" && payload.joinAsNewMember === true;
  let customMemberName: string | null = null;
  let customMemberInitials: string | null = null;
  if (codeType === "MEMBER_ROSTER") {
    if (payload.rosterId !== undefined && payload.rosterId !== null && !joinAsNewMember) {
      requestedRosterId = assertUuidV4(payload.rosterId, "rosterId");
    } else if (joinAsNewMember) {
      const rawName = typeof payload.memberName === "string" ? payload.memberName.trim() : callerProfile.displayName;
      if (rawName.length < 1 || rawName.length > 60) {
        throw new HttpsError("invalid-argument", "Member name must be 1 to 60 characters.");
      }
      customMemberName = rawName;
      const rawInit = payload.memberInitials !== undefined && payload.memberInitials !== null
        ? payload.memberInitials
        : callerProfile.initials;
      const cleanInit = normaliseInitials(rawInit);
      if (!cleanInit) {
        throw new HttpsError("invalid-argument", "Initials must be 1 to 3 uppercase letters (A-Z).");
      }
      customMemberInitials = cleanInit;
    }
  }

  let assignedRole = "HELPER";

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
      assignedRole = String(memberSnap.data()?.role ?? "HELPER");
      return;
    }

    const currentCount = Number(moveSnap.data()?.memberCount ?? 0);
    if (currentCount >= MAX_MEMBERS_PER_MOVE) {
      throw new HttpsError("failed-precondition", "This move already has 10 participants.");
    }

    const serverNow = FieldValue.serverTimestamp();

    if (codeType === "MEMBER_ROSTER") {
      if (joinAsNewMember) {
        const [allMembersTx, allRosterTx, allPeopleTx] = await Promise.all([
          tx.get(moveRef.collection("members")),
          tx.get(moveRef.collection("roster")),
          tx.get(moveRef.collection("people")),
        ]);
        const usedInitials = new Set<string>();
        for (const mDoc of allMembersTx.docs) {
          const r = String(mDoc.data().role ?? "");
          if (r === "OWNER" || r === "MEMBER") {
            const c = normaliseInitials(mDoc.data().initials);
            if (c) usedInitials.add(c);
          }
        }
        for (const rDoc of allRosterTx.docs) {
          if (rDoc.data().claimedByUid == null) {
            const c = normaliseInitials(rDoc.data().initials);
            if (c) usedInitials.add(c);
          }
        }
        const resolvedName = customMemberName ?? callerProfile.displayName;
        const resolvedInit = customMemberInitials ?? callerProfile.initials;
        if (usedInitials.has(resolvedInit)) {
          throw new HttpsError(
            "already-exists",
            `Initials '${resolvedInit}' are already used by another member on this move.`,
          );
        }
        const usedColors = new Set<string>(
          allPeopleTx.docs.map((p) => String(p.data().color ?? "")),
        );
        const chosenColor =
          VALID_COLORS.find((c) => !usedColors.has(c)) ??
          VALID_COLORS[allMembersTx.size % VALID_COLORS.length];
        const newPersonId = crypto.randomUUID().toLowerCase();
        tx.set(moveRef.collection("people").doc(newPersonId), {
          name: resolvedName,
          initials: resolvedInit,
          color: chosenColor,
          roleKind: "MEMBER",
          linkedUid: uid,
          archivedAt: null,
          createdAt: serverNow,
          createdBy: uid,
          updatedAt: serverNow,
          updatedBy: uid,
        });
        tx.set(memberRef, {
          role: "MEMBER",
          displayName: resolvedName,
          initials: resolvedInit,
          joinedAt: serverNow,
          linkedPersonId: newPersonId,
        });
        tx.set(userMoveRef, {
          role: "MEMBER",
          joinedAt: serverNow,
        });
        assignedRole = "MEMBER";
      } else {
        if (!requestedRosterId) {
          throw new HttpsError(
            "invalid-argument",
            "Select which member of the roster you are before joining.",
          );
        }
        const rosterRef = moveRef.collection("roster").doc(requestedRosterId);
        const rosterSnap = await tx.get(rosterRef);
        const rosterData = rosterSnap.data();
        if (!rosterSnap.exists || !rosterData || rosterData.claimedByUid != null) {
          throw new HttpsError(
            "failed-precondition",
            "That roster member has already been claimed or does not exist.",
          );
        }

        const linkedPersonId = String(rosterData.personId ?? "");
        const slotName = String(rosterData.name ?? callerProfile.displayName);
        const slotInitials = normaliseInitials(rosterData.initials) ?? callerProfile.initials;

        if (linkedPersonId) {
          const personRef = moveRef.collection("people").doc(linkedPersonId);
          const personSnap = await tx.get(personRef);
          if (personSnap.exists) {
            tx.update(personRef, {
              linkedUid: uid,
              updatedAt: serverNow,
              updatedBy: uid,
            });
          }
        }

        tx.update(rosterRef, {
          claimedByUid: uid,
          claimedAt: serverNow,
          updatedAt: serverNow,
          updatedBy: uid,
        });

        tx.set(memberRef, {
          role: "MEMBER",
          displayName: slotName,
          initials: slotInitials,
          joinedAt: serverNow,
          linkedPersonId: linkedPersonId || null,
        });
        tx.set(userMoveRef, {
          role: "MEMBER",
          joinedAt: serverNow,
        });
        assignedRole = "MEMBER";
      }
    } else {
      const helperPersonId = crypto.randomUUID().toLowerCase();
      tx.set(moveRef.collection("people").doc(helperPersonId), {
        name: callerProfile.displayName,
        initials: callerProfile.initials,
        color: "TEAL",
        roleKind: "HELPER",
        linkedUid: uid,
        archivedAt: null,
        createdAt: serverNow,
        createdBy: uid,
        updatedAt: serverNow,
        updatedBy: uid,
      });
      tx.set(memberRef, {
        role: "HELPER",
        displayName: callerProfile.displayName,
        initials: callerProfile.initials,
        joinedAt: serverNow,
        linkedPersonId: helperPersonId,
      });
      tx.set(userMoveRef, {
        role: "HELPER",
        joinedAt: serverNow,
      });
      assignedRole = "HELPER";
    }

    tx.update(moveRef, {
      memberCount: currentCount + 1,
      updatedAt: serverNow,
      updatedBy: uid,
    });
  });

  logger.info("Participant joined move", { moveId, role: assignedRole });
  return { moveId, role: assignedRole };
});

export const rotateJoinCode = onCall(CALLABLE_OPTIONS, async (request) => {
  const uid = requireAuthUid(request);
  const payload = (request.data ?? {}) as Record<string, unknown>;
  const moveId = assertUuidV4(payload.moveId, "moveId");
  const targetType: JoinCodeType =
    payload.codeType === "MEMBER_ROSTER" ? "MEMBER_ROSTER" : "HELPER";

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
      throw new HttpsError("permission-denied", "Only the move owner can rotate join codes.");
    }

    const codeSnaps = await Promise.all(existingCodesSnap.docs.map((d) => tx.get(d.ref)));
    const serverNow = FieldValue.serverTimestamp();
    const expiresAt = Timestamp.fromMillis(Date.now() + JOIN_CODE_TTL_MS);

    for (const cSnap of codeSnaps) {
      if (!cSnap.exists || cSnap.data()?.revokedAt != null) {
        continue;
      }
      const docType: JoinCodeType =
        cSnap.data()?.codeType === "MEMBER_ROSTER" ? "MEMBER_ROSTER" : "HELPER";
      if (docType === targetType) {
        tx.update(cSnap.ref, { revokedAt: serverNow });
      }
    }

    const privateData = privateJoinSnap.data() ?? {};
    const currentTrackedCode =
      targetType === "MEMBER_ROSTER"
        ? privateData.memberCode
        : (privateData.helperCode ?? privateData.code);
    if (
      typeof currentTrackedCode === "string" &&
      !existingCodesSnap.docs.some((d) => d.id === currentTrackedCode)
    ) {
      tx.set(
        db.collection("joinCodes").doc(currentTrackedCode),
        { revokedAt: serverNow },
        { merge: true },
      );
    }

    tx.set(db.collection("joinCodes").doc(newCode), {
      moveId,
      codeType: targetType,
      createdBy: uid,
      createdAt: serverNow,
      expiresAt,
      revokedAt: null,
    });

    const updatedPrivateFields =
      targetType === "MEMBER_ROSTER"
        ? {
            memberCode: newCode,
            memberCodeExpiresAt: expiresAt,
          }
        : {
            code: newCode,
            expiresAt,
            helperCode: newCode,
            helperCodeExpiresAt: expiresAt,
          };

    tx.set(
      privateJoinRef,
      {
        ...updatedPrivateFields,
        createdAt: privateData.createdAt ?? serverNow,
      },
      { merge: true },
    );
  });

  logger.info("Join code rotated", { moveId, codeType: targetType });
  return { joinCode: newCode, codeType: targetType };
});

export const manageRosterSlot = onCall(CALLABLE_OPTIONS, async (request) => {
  const uid = requireAuthUid(request);
  const payload = (request.data ?? {}) as Record<string, unknown>;
  const moveId = assertUuidV4(payload.moveId, "moveId");
  const action = payload.action;
  if (action !== "ADD" && action !== "UPDATE" && action !== "REMOVE") {
    throw new HttpsError("invalid-argument", "Action must be ADD, UPDATE, or REMOVE.");
  }

  const db = getFirestore();
  const moveRef = db.collection("moves").doc(moveId);
  const [moveSnap, callerSnap, membersSnap, rosterSnap] = await Promise.all([
    moveRef.get(),
    moveRef.collection("members").doc(uid).get(),
    moveRef.collection("members").get(),
    moveRef.collection("roster").get(),
  ]);

  if (!moveSnap.exists) {
    throw new HttpsError("not-found", "Move not found.");
  }
  if (moveSnap.data()?.ownerUid !== uid || callerSnap.data()?.role !== "OWNER") {
    throw new HttpsError("permission-denied", "Only the move owner can manage the Member Roster.");
  }

  const serverNow = FieldValue.serverTimestamp();

  if (action === "REMOVE") {
    const rosterId = assertUuidV4(payload.rosterId, "rosterId");
    const targetDoc = rosterSnap.docs.find((d) => d.id === rosterId);
    if (!targetDoc) {
      return {};
    }
    if (targetDoc.data().claimedByUid != null) {
      throw new HttpsError(
        "failed-precondition",
        "Claimed roster members must be removed from the Members list.",
      );
    }
    const personId = targetDoc.data().personId;
    const batch = db.batch();
    batch.delete(targetDoc.ref);
    if (typeof personId === "string" && personId.length > 0) {
      batch.update(moveRef.collection("people").doc(personId), {
        archivedAt: serverNow,
        updatedAt: serverNow,
        updatedBy: uid,
      });
    }
    await batch.commit();
    return {};
  }

  if (typeof payload.name !== "string" || payload.name.trim().length < 1 || payload.name.trim().length > 60) {
    throw new HttpsError("invalid-argument", "Roster member name must be 1 to 60 characters.");
  }
  const trimmedName = payload.name.trim();
  const cleanInitials = normaliseInitials(payload.initials ?? deriveInitialsFromName(trimmedName));
  if (!cleanInitials) {
    throw new HttpsError("invalid-argument", "Initials must be 1 to 3 uppercase letters (A-Z).");
  }
  const colorRaw = typeof payload.color === "string" ? payload.color : "BLUE";
  if (!(VALID_COLORS as readonly string[]).includes(colorRaw)) {
    throw new HttpsError("invalid-argument", "Invalid color key.");
  }

  const editingRosterId = action === "UPDATE" ? assertUuidV4(payload.rosterId, "rosterId") : null;
  const targetRosterDoc = editingRosterId ? rosterSnap.docs.find((d) => d.id === editingRosterId) : null;
  if (action === "UPDATE" && !targetRosterDoc) {
    throw new HttpsError("not-found", "Roster slot not found.");
  }

  const claimedUidForSlot = targetRosterDoc?.data().claimedByUid ?? null;

  // Enforce unique initials across all OWNER/MEMBER accounts and other roster slots
  for (const rDoc of rosterSnap.docs) {
    if (rDoc.id !== editingRosterId && rDoc.data().initials === cleanInitials) {
      throw new HttpsError("already-exists", `Initials '${cleanInitials}' are already used on this roster.`);
    }
  }
  for (const mDoc of membersSnap.docs) {
    const mRole = mDoc.data().role;
    if ((mRole === "OWNER" || mRole === "MEMBER") && mDoc.id !== claimedUidForSlot) {
      if (mDoc.data().initials === cleanInitials) {
        throw new HttpsError("already-exists", `Initials '${cleanInitials}' are already used by another member.`);
      }
    }
  }

  if (action === "ADD") {
    if (rosterSnap.size >= MAX_MEMBERS_PER_MOVE - 1) {
      throw new HttpsError("failed-precondition", "Roster limit reached (9 additional members).");
    }
    const newRosterId = crypto.randomUUID().toLowerCase();
    const newPersonId = crypto.randomUUID().toLowerCase();
    const provenance = {
      createdAt: serverNow,
      createdBy: uid,
      updatedAt: serverNow,
      updatedBy: uid,
    };
    const batch = db.batch();
    batch.set(moveRef.collection("people").doc(newPersonId), {
      name: trimmedName,
      initials: cleanInitials,
      color: colorRaw,
      roleKind: "MEMBER",
      linkedUid: null,
      archivedAt: null,
      ...provenance,
    });
    batch.set(moveRef.collection("roster").doc(newRosterId), {
      name: trimmedName,
      initials: cleanInitials,
      color: colorRaw,
      personId: newPersonId,
      claimedByUid: null,
      claimedAt: null,
      ...provenance,
    });
    await batch.commit();
    return { rosterId: newRosterId, personId: newPersonId };
  }

  // UPDATE
  const personId = targetRosterDoc!.data().personId;
  const batch = db.batch();
  batch.update(targetRosterDoc!.ref, {
    name: trimmedName,
    initials: cleanInitials,
    color: colorRaw,
    updatedAt: serverNow,
    updatedBy: uid,
  });
  if (typeof personId === "string" && personId.length > 0) {
    batch.update(moveRef.collection("people").doc(personId), {
      name: trimmedName,
      initials: cleanInitials,
      color: colorRaw,
      updatedAt: serverNow,
      updatedBy: uid,
    });
  }
  if (typeof claimedUidForSlot === "string" && claimedUidForSlot.length > 0) {
    batch.update(moveRef.collection("members").doc(claimedUidForSlot), {
      displayName: trimmedName,
      initials: cleanInitials,
    });
  }
  await batch.commit();
  return { rosterId: editingRosterId, personId };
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
  logger.info("Participant removed from move", { moveId });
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
  logger.info("Participant left move", { moveId });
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
