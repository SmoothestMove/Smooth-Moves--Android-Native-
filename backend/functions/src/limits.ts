import { Firestore, Timestamp } from "firebase-admin/firestore";
import { HttpsError } from "firebase-functions/v2/https";

export const MAX_OWNED_MOVES = 5;
export const MAX_MEMBERS_PER_MOVE = 10;
export const JOIN_CODE_TTL_MS = 30 * 24 * 60 * 60 * 1000;
export const JOIN_FAILURE_WINDOW_MS = 60 * 60 * 1000;
export const MAX_FAILED_JOINS_PER_HOUR = 10;
export const RECENT_SIGN_IN_MAX_AGE_SECONDS = 5 * 60;

export function filterRecentFailures(rawTimestamps: unknown, nowMs: number): Timestamp[] {
  if (!Array.isArray(rawTimestamps)) {
    return [];
  }
  const cutoffMs = nowMs - JOIN_FAILURE_WINDOW_MS;
  return rawTimestamps.filter(
    (entry): entry is Timestamp => entry instanceof Timestamp && entry.toMillis() > cutoffMs,
  );
}

export async function assertJoinNotThrottled(
  db: Firestore,
  uid: string,
  nowMs: number = Date.now(),
): Promise<void> {
  const rateRef = db.collection("rateLimits").doc(uid);
  const snap = await rateRef.get();
  if (!snap.exists) {
    return;
  }
  const recent = filterRecentFailures(snap.data()?.failedJoins, nowMs);
  if (recent.length >= MAX_FAILED_JOINS_PER_HOUR) {
    throw new HttpsError(
      "resource-exhausted",
      "Too many failed join attempts. Please wait before trying again.",
    );
  }
}

export async function recordFailedJoinAttempt(
  db: Firestore,
  uid: string,
  nowMs: number = Date.now(),
): Promise<void> {
  const rateRef = db.collection("rateLimits").doc(uid);
  await db.runTransaction(async (tx) => {
    const snap = await tx.get(rateRef);
    const recent = snap.exists ? filterRecentFailures(snap.data()?.failedJoins, nowMs) : [];
    recent.push(Timestamp.fromMillis(nowMs));
    tx.set(rateRef, { failedJoins: recent });
  });
}
