import { getAuth } from "firebase-admin/auth";
import { FieldValue, Firestore, getFirestore, Timestamp } from "firebase-admin/firestore";
import { logger } from "firebase-functions/v2";
import { HttpsError, onCall } from "firebase-functions/v2/https";
import { deriveInitialsFromName, normaliseInitials } from "./codes";
import { RECENT_SIGN_IN_MAX_AGE_SECONDS } from "./limits";
import {
  CALLABLE_OPTIONS,
  detachMemberFromMove,
  purgeMoveCompletely,
  requireAuthUid,
} from "./moves";

function getJoinedMillis(joinedAt: unknown): number {
  if (joinedAt instanceof Timestamp) {
    return joinedAt.toMillis();
  }
  return Number.MAX_SAFE_INTEGER;
}

async function transferMoveOwnershipAndLeave(
  db: Firestore,
  moveId: string,
  departingOwnerUid: string,
): Promise<void> {
  const moveRef = db.collection("moves").doc(moveId);
  const [membersSnap, linkedPeopleSnap] = await Promise.all([
    moveRef.collection("members").get(),
    moveRef.collection("people").where("linkedUid", "==", departingOwnerUid).get(),
  ]);

  const otherParticipants = membersSnap.docs.filter((d) => d.id !== departingOwnerUid);
  const eligibleCoMembers = otherParticipants
    .filter((d) => d.data().role === "MEMBER")
    .sort((a, b) => {
      const diff = getJoinedMillis(a.data().joinedAt) - getJoinedMillis(b.data().joinedAt);
      return diff !== 0 ? diff : a.id.localeCompare(b.id);
    });

  if (eligibleCoMembers.length === 0) {
    await purgeMoveCompletely(db, moveId);
    return;
  }

  const successorUid = eligibleCoMembers[0].id;
  const serverNow = FieldValue.serverTimestamp();
  const batch = db.batch();

  batch.update(moveRef, {
    ownerUid: successorUid,
    memberCount: otherParticipants.length,
    updatedAt: serverNow,
    updatedBy: successorUid,
  });
  batch.update(moveRef.collection("members").doc(successorUid), {
    role: "OWNER",
  });
  batch.set(
    db.collection("users").doc(successorUid).collection("moveRefs").doc(moveId),
    { role: "OWNER" },
    { merge: true },
  );
  batch.delete(moveRef.collection("members").doc(departingOwnerUid));
  batch.delete(db.collection("users").doc(departingOwnerUid).collection("moveRefs").doc(moveId));

  for (const pDoc of linkedPeopleSnap.docs) {
    batch.update(pDoc.ref, {
      linkedUid: null,
      updatedAt: serverNow,
      updatedBy: successorUid,
    });
  }

  await batch.commit();
}

export const updateDisplayName = onCall(CALLABLE_OPTIONS, async (request) => {
  const uid = requireAuthUid(request);
  const payload = (request.data ?? {}) as Record<string, unknown>;

  if (typeof payload.name !== "string") {
    throw new HttpsError("invalid-argument", "Display name is required.");
  }
  const trimmed = payload.name.trim();
  if (trimmed.length < 1 || trimmed.length > 60 || payload.name.length > 60) {
    throw new HttpsError("invalid-argument", "Display name must be between 1 and 60 characters.");
  }

  let explicitInitials: string | null = null;
  if (payload.initials !== undefined && payload.initials !== null) {
    explicitInitials = normaliseInitials(payload.initials);
    if (!explicitInitials) {
      throw new HttpsError("invalid-argument", "Initials must be 1 to 3 uppercase letters (A-Z).");
    }
  }

  const db = getFirestore();
  const userRef = db.collection("users").doc(uid);
  const [userSnap, moveRefsSnap] = await Promise.all([
    userRef.get(),
    userRef.collection("moveRefs").get(),
  ]);

  const memberSnaps = await Promise.all(
    moveRefsSnap.docs.map((mRef) =>
      db.collection("moves").doc(mRef.id).collection("members").doc(uid).get(),
    ),
  );

  const ops: Array<(b: FirebaseFirestore.WriteBatch) => void> = [];
  if (userSnap.exists) {
    const userUpdate: { displayName: string; initials?: string } = { displayName: trimmed };
    if (explicitInitials) {
      userUpdate.initials = explicitInitials;
    }
    ops.push((b) => b.update(userRef, userUpdate));
  } else {
    const derived = explicitInitials ?? deriveInitialsFromName(trimmed);
    ops.push((b) =>
      b.set(userRef, {
        displayName: trimmed,
        initials: derived,
        createdAt: FieldValue.serverTimestamp(),
      }),
    );
  }

  for (const mSnap of memberSnaps) {
    if (mSnap.exists) {
      const memberUpdate: { displayName: string; initials?: string } = { displayName: trimmed };
      if (explicitInitials) {
        memberUpdate.initials = explicitInitials;
      }
      ops.push((b) => b.update(mSnap.ref, memberUpdate));
    }
  }

  for (let i = 0; i < ops.length; i += 400) {
    const batch = db.batch();
    for (const op of ops.slice(i, i + 400)) {
      op(batch);
    }
    await batch.commit();
  }

  try {
    await getAuth().updateUser(uid, { displayName: trimmed });
  } catch {
    // Ignore if Auth record is managed externally in synthetic tests.
  }

  logger.info("Display name updated");
  return {};
});

export const deleteAccount = onCall(CALLABLE_OPTIONS, async (request) => {
  const uid = requireAuthUid(request);
  const authTime = request.auth?.token?.auth_time;
  const nowSeconds = Math.floor(Date.now() / 1000);

  if (typeof authTime !== "number" || nowSeconds - authTime > RECENT_SIGN_IN_MAX_AGE_SECONDS) {
    throw new HttpsError(
      "failed-precondition",
      "Please sign in again to reauthenticate before deleting your account.",
    );
  }

  const db = getFirestore();
  const userRef = db.collection("users").doc(uid);
  const [moveRefsSnap, ownedMovesSnap] = await Promise.all([
    userRef.collection("moveRefs").get(),
    db.collection("moves").where("ownerUid", "==", uid).get(),
  ]);

  const moveIds = new Set<string>();
  for (const d of moveRefsSnap.docs) {
    moveIds.add(d.id);
  }
  for (const d of ownedMovesSnap.docs) {
    moveIds.add(d.id);
  }

  for (const moveId of moveIds) {
    const moveRef = db.collection("moves").doc(moveId);
    const [moveSnap, memberSnap] = await Promise.all([
      moveRef.get(),
      moveRef.collection("members").doc(uid).get(),
    ]);

    if (!moveSnap.exists) {
      await userRef.collection("moveRefs").doc(moveId).delete();
      continue;
    }

    const isOwner = moveSnap.data()?.ownerUid === uid || memberSnap.data()?.role === "OWNER";
    if (isOwner) {
      await transferMoveOwnershipAndLeave(db, moveId, uid);
    } else {
      await detachMemberFromMove(db, moveId, uid, uid);
    }
  }

  await db.recursiveDelete(userRef);
  await db.collection("rateLimits").doc(uid).delete();

  try {
    await getAuth().deleteUser(uid);
  } catch (err: unknown) {
    const code = (err as { code?: string })?.code;
    if (code !== "auth/user-not-found") {
      throw err;
    }
  }

  logger.info("Account deleted");
  return {};
});
