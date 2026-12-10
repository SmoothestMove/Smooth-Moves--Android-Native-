import { before, beforeEach, describe, it } from "node:test";
import assert from "node:assert/strict";
import * as crypto from "node:crypto";
import { getApps, initializeApp } from "firebase-admin/app";
import { getAuth } from "firebase-admin/auth";
import { FieldValue, getFirestore, Timestamp } from "firebase-admin/firestore";
import { formatJoinCode } from "../src/codes";
import { computeDueDate } from "../src/seed";
import { FUNCTIONS_REGION, INVALID_JOIN_CODE_MESSAGE } from "../src/moves";

const PROJECT_ID = "demo-smoothmoves";
const AUTH_EMULATOR_HOST = process.env.FIREBASE_AUTH_EMULATOR_HOST ?? "127.0.0.1:9099";
const FIRESTORE_EMULATOR_HOST = process.env.FIRESTORE_EMULATOR_HOST ?? "127.0.0.1:8080";
const FUNCTIONS_EMULATOR_HOST = process.env.FIREBASE_FUNCTIONS_EMULATOR_HOST ?? "127.0.0.1:5001";

process.env.FIREBASE_AUTH_EMULATOR_HOST = AUTH_EMULATOR_HOST;
process.env.FIRESTORE_EMULATOR_HOST = FIRESTORE_EMULATOR_HOST;
process.env.GCLOUD_PROJECT = PROJECT_ID;

interface TestUser {
  uid: string;
  email: string;
  idToken: string;
}

interface CallableErrorShape {
  status: string;
  message: string;
}

class CallableInvokeError extends Error {
  readonly code: string;
  readonly httpStatus: number;

  constructor(code: string, message: string, httpStatus: number) {
    super(message);
    this.code = code;
    this.httpStatus = httpStatus;
  }
}

const CANONICAL_TO_FUNCTIONS_CODE: Record<string, string> = {
  UNAUTHENTICATED: "unauthenticated",
  INVALID_ARGUMENT: "invalid-argument",
  PERMISSION_DENIED: "permission-denied",
  NOT_FOUND: "not-found",
  FAILED_PRECONDITION: "failed-precondition",
  RESOURCE_EXHAUSTED: "resource-exhausted",
  ALREADY_EXISTS: "already-exists",
  INTERNAL: "internal",
};

let userCounter = 0;

async function clearEmulators(): Promise<void> {
  const [fsRes, authRes] = await Promise.all([
    fetch(
      `http://${FIRESTORE_EMULATOR_HOST}/emulator/v1/projects/${PROJECT_ID}/databases/(default)/documents`,
      { method: "DELETE" },
    ),
    fetch(`http://${AUTH_EMULATOR_HOST}/emulator/v1/projects/${PROJECT_ID}/accounts`, {
      method: "DELETE",
    }),
  ]);
  assert.equal(fsRes.ok, true, "Failed to clear Firestore emulator");
  assert.equal(authRes.ok, true, "Failed to clear Auth emulator");
}

async function createAuthUser(displayName = "Test User"): Promise<TestUser> {
  userCounter += 1;
  const email = `user${userCounter}-${Date.now()}@example.com`;
  const res = await fetch(
    `http://${AUTH_EMULATOR_HOST}/identitytoolkit.googleapis.com/v1/accounts:signUp?key=emulator-api-key`,
    {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({
        email,
        password: "Password123!",
        displayName,
        returnSecureToken: true,
      }),
    },
  );
  assert.equal(res.ok, true, `Auth signUp failed: ${res.status}`);
  const body = (await res.json()) as { localId: string; idToken: string };
  const db = getFirestore();
  await db.collection("users").doc(body.localId).set({
    displayName,
    createdAt: FieldValue.serverTimestamp(),
  });
  return {
    uid: body.localId,
    email,
    idToken: body.idToken,
  };
}

function makeStaleIdToken(freshToken: string, ageSeconds: number): string {
  const parts = freshToken.split(".");
  const headerJson = Buffer.from(parts[0], "base64url").toString("utf8");
  const payload = JSON.parse(Buffer.from(parts[1], "base64url").toString("utf8")) as Record<
    string,
    unknown
  >;
  const nowSec = Math.floor(Date.now() / 1000);
  const staleTime = nowSec - ageSeconds;
  payload.auth_time = staleTime;
  payload.iat = staleTime;
  payload.exp = staleTime + 3600;
  const encodedHeader = Buffer.from(headerJson, "utf8").toString("base64url");
  const encodedPayload = Buffer.from(JSON.stringify(payload), "utf8").toString("base64url");
  return `${encodedHeader}.${encodedPayload}.`;
}

async function callFunction<TRes = Record<string, unknown>>(
  fnName: string,
  data: Record<string, unknown>,
  idToken?: string | null,
): Promise<TRes> {
  const headers: Record<string, string> = {
    "Content-Type": "application/json",
  };
  if (idToken) {
    headers.Authorization = `Bearer ${idToken}`;
  }

  const url = `http://${FUNCTIONS_EMULATOR_HOST}/${PROJECT_ID}/${FUNCTIONS_REGION}/${fnName}`;
  const res = await fetch(url, {
    method: "POST",
    headers,
    body: JSON.stringify({ data }),
  });

  const json = (await res.json()) as { result?: TRes; error?: CallableErrorShape };
  if (!res.ok || json.error) {
    const rawStatus = json.error?.status ?? "INTERNAL";
    const mappedCode = CANONICAL_TO_FUNCTIONS_CODE[rawStatus] ?? rawStatus.toLowerCase();
    throw new CallableInvokeError(mappedCode, json.error?.message ?? "Error", res.status);
  }
  return json.result as TRes;
}

async function expectCallableError(
  promise: Promise<unknown>,
  expectedCode: string,
): Promise<CallableInvokeError> {
  try {
    await promise;
    assert.fail(`Expected callable error '${expectedCode}', but call succeeded.`);
  } catch (err) {
    assert.ok(err instanceof CallableInvokeError, `Unexpected error type: ${String(err)}`);
    assert.equal(err.code, expectedCode, `Expected '${expectedCode}', got '${err.code}' (${err.message})`);
    return err;
  }
}

describe("Smooth Moves Callable Cloud Functions (Emulator Integration)", () => {
  before(() => {
    if (getApps().length === 0) {
      initializeApp({ projectId: PROJECT_ID });
    }
  });

  beforeEach(async () => {
    await clearEmulators();
  });

  it("F-UNAUTH-01: every callable without authentication -> unauthenticated", async () => {
    const moveId = crypto.randomUUID().toLowerCase();
    const calls: Array<[string, Record<string, unknown>]> = [
      ["createMove", { name: "My Move" }],
      ["inspectJoinCode", { code: "AB12CD34XZ" }],
      ["joinMove", { code: "AB12CD34XZ" }],
      ["rotateJoinCode", { moveId }],
      ["manageRosterSlot", { moveId, action: "ADD", name: "Sam", initials: "SM" }],
      ["removeMember", { moveId, uid: "someone" }],
      ["leaveMove", { moveId }],
      ["deleteMove", { moveId }],
      ["updateDisplayName", { name: "New Name" }],
      ["deleteAccount", {}],
    ];

    for (const [fnName, payload] of calls) {
      await expectCallableError(callFunction(fnName, payload, null), "unauthenticated");
    }
  });

  it("F-CREATE-01: createMove valid -> move, owner member, moveRef, join code, 80 tasks, 6 categories, 6 spaces; memberCount == 1", async () => {
    const alice = await createAuthUser("Alice");
    const result = await callFunction<{ moveId: string; joinCode: string }>(
      "createMove",
      { name: "Riverfront Move", moveDate: "2027-03-15" },
      alice.idToken,
    );

    assert.match(result.moveId, /^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/);
    assert.match(result.joinCode, /^[0-9A-HJKMNP-TV-Z]{10}$/);

    const db = getFirestore();
    const moveRef = db.collection("moves").doc(result.moveId);
    const [moveSnap, ownerMemberSnap, moveRefSnap, joinCodeSnap, privateJoinSnap, tasksSnap, catsSnap, spacesSnap] =
      await Promise.all([
        moveRef.get(),
        moveRef.collection("members").doc(alice.uid).get(),
        db.collection("users").doc(alice.uid).collection("moveRefs").doc(result.moveId).get(),
        db.collection("joinCodes").doc(result.joinCode).get(),
        moveRef.collection("private").doc("join").get(),
        moveRef.collection("tasks").get(),
        moveRef.collection("categories").get(),
        moveRef.collection("spaces").get(),
      ]);

    assert.equal(moveSnap.exists, true);
    assert.equal(moveSnap.data()?.memberCount, 1);
    assert.equal(moveSnap.data()?.ownerUid, alice.uid);
    assert.equal(moveSnap.data()?.currency, "USD");
    assert.equal(moveSnap.data()?.schemaVersion, 3);

    assert.equal(ownerMemberSnap.data()?.role, "OWNER");
    assert.equal(ownerMemberSnap.data()?.displayName, "Alice");
    assert.equal(moveRefSnap.data()?.role, "OWNER");
    assert.equal(joinCodeSnap.data()?.moveId, result.moveId);
    assert.equal(privateJoinSnap.data()?.code, result.joinCode);

    assert.equal(tasksSnap.size, 80);
    assert.equal(catsSnap.size, 6);
    assert.equal(spacesSnap.size, 6);
  });

  it("F-CREATE-02: called twice with equal input -> two distinct moves; caller is capped at 5 owned moves", async () => {
    const alice = await createAuthUser("Alice");
    const m1 = await callFunction<{ moveId: string; joinCode: string }>(
      "createMove",
      { name: "Same Move Name" },
      alice.idToken,
    );
    const m2 = await callFunction<{ moveId: string; joinCode: string }>(
      "createMove",
      { name: "Same Move Name" },
      alice.idToken,
    );

    assert.notEqual(m1.moveId, m2.moveId);
    assert.notEqual(m1.joinCode, m2.joinCode);

    // Create 3 more (reaching 5 total owned moves)
    for (let i = 0; i < 3; i++) {
      await callFunction("createMove", { name: `Move ${i + 3}` }, alice.idToken);
    }

    // 6th move is rejected with resource-exhausted
    await expectCallableError(
      callFunction("createMove", { name: "Move 6" }, alice.idToken),
      "resource-exhausted",
    );
  });

  it("F-CREATE-03 & F-CREATE-04: moveDate given vs omitted sets dueDate = moveDate + offset or null; null offset -> NONE", async () => {
    const alice = await createAuthUser("Alice");
    const dated = await callFunction<{ moveId: string }>(
      "createMove",
      { name: "Dated Move", moveDate: "2027-03-15" },
      alice.idToken,
    );
    const undated = await callFunction<{ moveId: string }>(
      "createMove",
      { name: "Undated Move" },
      alice.idToken,
    );

    const db = getFirestore();
    const [datedTasksSnap, undatedTasksSnap] = await Promise.all([
      db.collection("moves").doc(dated.moveId).collection("tasks").get(),
      db.collection("moves").doc(undated.moveId).collection("tasks").get(),
    ]);

    let sawNullOffset = false;
    let sawDatedOffset = false;

    for (const docSnap of datedTasksSnap.docs) {
      const t = docSnap.data();
      if (t.dueOffsetDays === null) {
        sawNullOffset = true;
        assert.equal(t.dueSource, "NONE");
        assert.equal(t.dueDate, null);
      } else {
        sawDatedOffset = true;
        assert.equal(t.dueSource, "TEMPLATE");
        assert.equal(t.dueDate, computeDueDate("2027-03-15", t.dueOffsetDays as number));
      }
    }
    assert.equal(sawNullOffset, true);
    assert.equal(sawDatedOffset, true);

    for (const docSnap of undatedTasksSnap.docs) {
      const t = docSnap.data();
      assert.equal(t.dueDate, null);
      assert.equal(t.dueSource, t.dueOffsetDays === null ? "NONE" : "TEMPLATE");
    }
  });

  it("F-JOIN-01 & F-JOIN-02: memberCode claims roster slot as MEMBER; helperCode joins as HELPER; joining twice is idempotent", async () => {
    const alice = await createAuthUser("Alice");
    const bob = await createAuthUser("Bob");
    const helper = await createAuthUser("Helpful Dan");

    const { moveId, memberCode, helperCode } = await callFunction<{
      moveId: string;
      joinCode: string;
      memberCode: string;
      helperCode: string;
    }>(
      "createMove",
      {
        name: "Shared Move",
        creatorInitials: "AL",
        roster: [{ name: "Bob CoOwner", initials: "BC", color: "BLUE" }],
      },
      alice.idToken,
    );

    assert.notEqual(memberCode, helperCode);

    // Inspect member code -> returns unclaimed roster slot for Bob and takenMemberInitials
    const inspected = await callFunction<{
      moveId: string;
      codeType: string;
      unclaimedRoster: Array<{ rosterId: string; name: string; initials: string }>;
      takenMemberInitials: string[];
    }>("inspectJoinCode", { code: memberCode }, bob.idToken);
    assert.equal(inspected.moveId, moveId);
    assert.equal(inspected.codeType, "MEMBER_ROSTER");
    assert.equal(inspected.unclaimedRoster.length, 1);
    assert.equal(inspected.unclaimedRoster[0].initials, "BC");
    assert.deepEqual(inspected.takenMemberInitials, ["AL", "BC"]);

    // Bob claims his roster slot and becomes MEMBER
    const firstJoin = await callFunction<{ moveId: string; role: string }>(
      "joinMove",
      { code: memberCode, rosterId: inspected.unclaimedRoster[0].rosterId },
      bob.idToken,
    );
    assert.equal(firstJoin.moveId, moveId);
    assert.equal(firstJoin.role, "MEMBER");

    const db = getFirestore();
    let moveSnap = await db.collection("moves").doc(moveId).get();
    const bobMemberSnap = await db.collection("moves").doc(moveId).collection("members").doc(bob.uid).get();
    const bobMoveRefSnap = await db.collection("users").doc(bob.uid).collection("moveRefs").doc(moveId).get();

    assert.equal(moveSnap.data()?.memberCount, 2);
    assert.equal(bobMemberSnap.data()?.role, "MEMBER");
    assert.equal(bobMemberSnap.data()?.displayName, "Bob CoOwner");
    assert.equal(bobMemberSnap.data()?.initials, "BC");
    assert.equal(bobMoveRefSnap.data()?.role, "MEMBER");

    // Second join by Bob is idempotent
    const secondJoin = await callFunction<{ moveId: string; role: string }>(
      "joinMove",
      { code: memberCode, rosterId: inspected.unclaimedRoster[0].rosterId },
      bob.idToken,
    );
    assert.equal(secondJoin.moveId, moveId);
    assert.equal(secondJoin.role, "MEMBER");
    moveSnap = await db.collection("moves").doc(moveId).get();
    assert.equal(moveSnap.data()?.memberCount, 2);

    // Helper joins via helperCode -> becomes HELPER with linked Person
    const helperJoin = await callFunction<{ moveId: string; role: string }>(
      "joinMove",
      { code: helperCode },
      helper.idToken,
    );
    assert.equal(helperJoin.role, "HELPER");
    const helperMemberSnap = await db.collection("moves").doc(moveId).collection("members").doc(helper.uid).get();
    assert.equal(helperMemberSnap.data()?.role, "HELPER");
    assert.equal(typeof helperMemberSnap.data()?.linkedPersonId, "string");

    // Co-manager not pre-listed on roster can confirm & join as a new MEMBER via memberCode
    const carol = await createAuthUser("Carol Member");
    await expectCallableError(
      callFunction(
        "joinMove",
        { code: memberCode, joinAsNewMember: true, memberName: "Carol Member", memberInitials: "AL" },
        carol.idToken,
      ),
      "already-exists",
    );
    const carolJoin = await callFunction<{ moveId: string; role: string }>(
      "joinMove",
      { code: memberCode, joinAsNewMember: true, memberName: "Carol Member", memberInitials: "CM" },
      carol.idToken,
    );
    assert.equal(carolJoin.role, "MEMBER");
    const carolMemberSnap = await db.collection("moves").doc(moveId).collection("members").doc(carol.uid).get();
    assert.equal(carolMemberSnap.data()?.role, "MEMBER");
    assert.equal(carolMemberSnap.data()?.initials, "CM");
  });

  it("F-JOIN-03 & F-JOIN-04: expired, revoked, and unknown codes return identical not-found message; 11th failed attempt -> resource-exhausted", async () => {
    const alice = await createAuthUser("Alice");
    const bob = await createAuthUser("Bob");

    const { moveId } = await callFunction<{ moveId: string; joinCode: string }>(
      "createMove",
      { name: "Protected Move" },
      alice.idToken,
    );

    const db = getFirestore();
    const expiredCode = "EXP1RED000";
    const revokedCode = "REV0KED000";
    const unknownCode = "9NKN0WN000";

    await db.collection("joinCodes").doc(expiredCode).set({
      moveId,
      createdBy: alice.uid,
      createdAt: Timestamp.fromMillis(Date.now() - 100_000),
      expiresAt: Timestamp.fromMillis(Date.now() - 1_000),
      revokedAt: null,
    });
    await db.collection("joinCodes").doc(revokedCode).set({
      moveId,
      createdBy: alice.uid,
      createdAt: Timestamp.fromMillis(Date.now() - 100_000),
      expiresAt: Timestamp.fromMillis(Date.now() + 1_000_000),
      revokedAt: Timestamp.fromMillis(Date.now() - 500),
    });

    // Malformed code returns invalid-argument without counting toward rate limit
    await expectCallableError(callFunction("joinMove", { code: "SHORT" }, bob.idToken), "invalid-argument");

    const errExpired = await expectCallableError(
      callFunction("joinMove", { code: expiredCode }, bob.idToken),
      "not-found",
    );
    const errRevoked = await expectCallableError(
      callFunction("joinMove", { code: revokedCode }, bob.idToken),
      "not-found",
    );
    const errUnknown = await expectCallableError(
      callFunction("joinMove", { code: unknownCode }, bob.idToken),
      "not-found",
    );

    assert.equal(errExpired.message, INVALID_JOIN_CODE_MESSAGE);
    assert.equal(errRevoked.message, INVALID_JOIN_CODE_MESSAGE);
    assert.equal(errUnknown.message, INVALID_JOIN_CODE_MESSAGE);

    // 7 more failed attempts bring Bob to 10 failed attempts within the hour
    for (let i = 0; i < 7; i++) {
      await expectCallableError(callFunction("joinMove", { code: unknownCode }, bob.idToken), "not-found");
    }

    // 11th attempt within an hour -> resource-exhausted
    await expectCallableError(
      callFunction("joinMove", { code: unknownCode }, bob.idToken),
      "resource-exhausted",
    );
  });

  it("F-JOIN-05: move already at 10 members -> failed-precondition", async () => {
    const owner = await createAuthUser("Owner");
    const { joinCode } = await callFunction<{ moveId: string; joinCode: string }>(
      "createMove",
      { name: "Full House Move" },
      owner.idToken,
    );

    for (let i = 0; i < 9; i++) {
      const member = await createAuthUser(`Member ${i + 1}`);
      await callFunction("joinMove", { code: joinCode }, member.idToken);
    }

    const eleventh = await createAuthUser("Member 10");
    await expectCallableError(
      callFunction("joinMove", { code: joinCode }, eleventh.idToken),
      "failed-precondition",
    );
  });

  it("F-JOIN-06: code typed lowercase, with spaces, hyphens, or O/I/L for 0/1 -> accepted", async () => {
    const owner = await createAuthUser("Owner");
    const joiner = await createAuthUser("Joiner");
    const { moveId } = await callFunction<{ moveId: string }>(
      "createMove",
      { name: "Tolerant Code Move" },
      owner.idToken,
    );

    const db = getFirestore();
    const canonicalCode = "0110ABCDEF";
    await db.collection("joinCodes").doc(canonicalCode).set({
      moveId,
      createdBy: owner.uid,
      createdAt: FieldValue.serverTimestamp(),
      expiresAt: Timestamp.fromMillis(Date.now() + 86_400_000),
      revokedAt: null,
    });

    const messyInput = " oIl0a - bcdef ";
    const joined = await callFunction<{ moveId: string }>("joinMove", { code: messyInput }, joiner.idToken);
    assert.equal(joined.moveId, moveId);
  });

  it("F-ROT-01 & F-ROT-02: rotateJoinCode by owner revokes old code and updates private/join; by member -> permission-denied", async () => {
    const owner = await createAuthUser("Owner");
    const member = await createAuthUser("Member");
    const thirdUser = await createAuthUser("Third");
    const fourthUser = await createAuthUser("Fourth");

    const { moveId, joinCode: oldCode } = await callFunction<{ moveId: string; joinCode: string }>(
      "createMove",
      { name: "Rotate Code Move" },
      owner.idToken,
    );

    await callFunction("joinMove", { code: formatJoinCode(oldCode) }, member.idToken);

    // Member cannot rotate
    await expectCallableError(
      callFunction("rotateJoinCode", { moveId }, member.idToken),
      "permission-denied",
    );

    // Owner rotates
    const { joinCode: newCode } = await callFunction<{ joinCode: string }>(
      "rotateJoinCode",
      { moveId },
      owner.idToken,
    );
    assert.notEqual(newCode, oldCode);

    // Old code immediately rejected
    await expectCallableError(
      callFunction("joinMove", { code: oldCode }, thirdUser.idToken),
      "not-found",
    );

    // New code accepted and private/join updated
    const joined = await callFunction<{ moveId: string }>("joinMove", { code: newCode }, fourthUser.idToken);
    assert.equal(joined.moveId, moveId);

    const privateJoinSnap = await getFirestore()
      .collection("moves")
      .doc(moveId)
      .collection("private")
      .doc("join")
      .get();
    assert.equal(privateJoinSnap.data()?.code, newCode);
  });

  it("F-REM-01 & F-REM-02: owner removes member (access lost, linkedUid cleared, data stays, owner cannot remove self); member denied", async () => {
    const owner = await createAuthUser("Owner");
    const member = await createAuthUser("Member");
    const otherMember = await createAuthUser("Other");

    const { moveId, joinCode } = await callFunction<{ moveId: string; joinCode: string }>(
      "createMove",
      { name: "Remove Member Move" },
      owner.idToken,
    );
    await callFunction("joinMove", { code: joinCode }, member.idToken);
    await callFunction("joinMove", { code: joinCode }, otherMember.idToken);

    // Member cannot remove another member
    await expectCallableError(
      callFunction("removeMember", { moveId, uid: otherMember.uid }, member.idToken),
      "permission-denied",
    );

    // Owner cannot remove themselves
    await expectCallableError(
      callFunction("removeMember", { moveId, uid: owner.uid }, owner.idToken),
      "failed-precondition",
    );

    const db = getFirestore();
    const personId = crypto.randomUUID().toLowerCase();
    const boxId = crypto.randomUUID().toLowerCase();
    const now = FieldValue.serverTimestamp();
    await db.collection("moves").doc(moveId).collection("people").doc(personId).set({
      name: "Member Helper",
      initials: "MH",
      color: "ORANGE",
      linkedUid: member.uid,
      archivedAt: null,
      createdAt: now,
      createdBy: member.uid,
      updatedAt: now,
      updatedBy: member.uid,
    });
    await db.collection("moves").doc(moveId).collection("boxes").doc(boxId).set({
      shortCode: "MH-01",
      name: "Books",
      items: ["Novels"],
      notes: "",
      status: "PACKED",
      personId,
      destinationSpaceId: "spc-living_room",
      printedAt: null,
      createdAt: now,
      createdBy: member.uid,
      updatedAt: now,
      updatedBy: member.uid,
    });

    await callFunction("removeMember", { moveId, uid: member.uid }, owner.idToken);

    const [moveSnap, removedMemberSnap, removedMoveRef, personSnap, boxSnap] = await Promise.all([
      db.collection("moves").doc(moveId).get(),
      db.collection("moves").doc(moveId).collection("members").doc(member.uid).get(),
      db.collection("users").doc(member.uid).collection("moveRefs").doc(moveId).get(),
      db.collection("moves").doc(moveId).collection("people").doc(personId).get(),
      db.collection("moves").doc(moveId).collection("boxes").doc(boxId).get(),
    ]);

    assert.equal(moveSnap.data()?.memberCount, 2);
    assert.equal(removedMemberSnap.exists, false);
    assert.equal(removedMoveRef.exists, false);
    assert.equal(personSnap.data()?.linkedUid, null);
    assert.equal(boxSnap.exists, true);
  });

  it("F-LEAVE-01: member leaves; owner tries to leave -> failed-precondition", async () => {
    const owner = await createAuthUser("Owner");
    const member = await createAuthUser("Member");

    const { moveId, joinCode } = await callFunction<{ moveId: string; joinCode: string }>(
      "createMove",
      { name: "Leave Move Test" },
      owner.idToken,
    );
    await callFunction("joinMove", { code: joinCode }, member.idToken);

    await expectCallableError(callFunction("leaveMove", { moveId }, owner.idToken), "failed-precondition");

    await callFunction("leaveMove", { moveId }, member.idToken);

    const db = getFirestore();
    const [moveSnap, memberSnap, moveRefSnap] = await Promise.all([
      db.collection("moves").doc(moveId).get(),
      db.collection("moves").doc(moveId).collection("members").doc(member.uid).get(),
      db.collection("users").doc(member.uid).collection("moveRefs").doc(moveId).get(),
    ]);
    assert.equal(moveSnap.data()?.memberCount, 1);
    assert.equal(memberSnap.exists, false);
    assert.equal(moveRefSnap.exists, false);
  });

  it("F-DEL-01 & F-DEL-02: deleteMove by member -> permission-denied; by owner deletes everything and second call is a safe no-op", async () => {
    const owner = await createAuthUser("Owner");
    const member = await createAuthUser("Member");

    const { moveId, joinCode } = await callFunction<{ moveId: string; joinCode: string }>(
      "createMove",
      { name: "Delete Move Test" },
      owner.idToken,
    );
    await callFunction("joinMove", { code: joinCode }, member.idToken);

    // Member is denied
    await expectCallableError(callFunction("deleteMove", { moveId }, member.idToken), "permission-denied");

    // Owner deletes move
    await callFunction("deleteMove", { moveId }, owner.idToken);

    const db = getFirestore();
    const [moveSnap, tasksSnap, joinCodeSnap, ownerMoveRef, memberMoveRef] = await Promise.all([
      db.collection("moves").doc(moveId).get(),
      db.collection("moves").doc(moveId).collection("tasks").get(),
      db.collection("joinCodes").doc(joinCode).get(),
      db.collection("users").doc(owner.uid).collection("moveRefs").doc(moveId).get(),
      db.collection("users").doc(member.uid).collection("moveRefs").doc(moveId).get(),
    ]);

    assert.equal(moveSnap.exists, false);
    assert.equal(tasksSnap.empty, true);
    assert.equal(joinCodeSnap.exists, false);
    assert.equal(ownerMoveRef.exists, false);
    assert.equal(memberMoveRef.exists, false);

    // Calling deleteMove again is a safe no-op
    await assert.doesNotReject(() => callFunction("deleteMove", { moveId }, owner.idToken));
  });

  it("F-NAME-01: updateDisplayName updates users/{uid} and every members/{uid} copy", async () => {
    const alice = await createAuthUser("Alice Old");
    const bob = await createAuthUser("Bob");

    const m1 = await callFunction<{ moveId: string }>("createMove", { name: "Move 1" }, alice.idToken);
    const m2 = await callFunction<{ moveId: string; joinCode: string }>(
      "createMove",
      { name: "Move 2" },
      bob.idToken,
    );
    await callFunction("joinMove", { code: m2.joinCode }, alice.idToken);

    await callFunction("updateDisplayName", { name: "Alice Renamed" }, alice.idToken);

    const db = getFirestore();
    const [userSnap, member1Snap, member2Snap] = await Promise.all([
      db.collection("users").doc(alice.uid).get(),
      db.collection("moves").doc(m1.moveId).collection("members").doc(alice.uid).get(),
      db.collection("moves").doc(m2.moveId).collection("members").doc(alice.uid).get(),
    ]);

    assert.equal(userSnap.data()?.displayName, "Alice Renamed");
    assert.equal(member1Snap.data()?.displayName, "Alice Renamed");
    assert.equal(member2Snap.data()?.displayName, "Alice Renamed");
  });

  it("F-ACC-01: deleteAccount with a stale sign-in (> 5 minutes) -> failed-precondition", async () => {
    const alice = await createAuthUser("Alice");
    const staleToken = makeStaleIdToken(alice.idToken, 360);

    await expectCallableError(callFunction("deleteAccount", {}, staleToken), "failed-precondition");

    // Account still exists
    const authRecord = await getAuth().getUser(alice.uid);
    assert.equal(authRecord.uid, alice.uid);
  });

  it("F-ACC-02: sole owner deletes account -> move, user doc, and Auth user are deleted", async () => {
    const solo = await createAuthUser("Solo Owner");
    const { moveId, joinCode } = await callFunction<{ moveId: string; joinCode: string }>(
      "createMove",
      { name: "Solo Move" },
      solo.idToken,
    );

    await callFunction("deleteAccount", {}, solo.idToken);

    const db = getFirestore();
    const [moveSnap, joinSnap, userSnap] = await Promise.all([
      db.collection("moves").doc(moveId).get(),
      db.collection("joinCodes").doc(joinCode).get(),
      db.collection("users").doc(solo.uid).get(),
    ]);
    assert.equal(moveSnap.exists, false);
    assert.equal(joinSnap.exists, false);
    assert.equal(userSnap.exists, false);

    await assert.rejects(() => getAuth().getUser(solo.uid));
  });

  it("F-ACC-03: owner with other members deletes account -> earliest-joined member becomes OWNER and user is removed", async () => {
    const owner = await createAuthUser("Original Owner");
    const earlyMember = await createAuthUser("Earliest Member");
    const lateMember = await createAuthUser("Later Member");

    const { moveId, memberCode } = await callFunction<{ moveId: string; memberCode: string }>(
      "createMove",
      {
        name: "Handover Move",
        creatorInitials: "OO",
        roster: [
          { name: "Earliest Member", initials: "EM", color: "BLUE" },
          { name: "Later Member", initials: "LM", color: "GREEN" },
        ],
      },
      owner.idToken,
    );

    const inspected = await callFunction<{
      unclaimedRoster: Array<{ rosterId: string; initials: string }>;
    }>("inspectJoinCode", { code: memberCode }, earlyMember.idToken);
    const emSlot = inspected.unclaimedRoster.find((r) => r.initials === "EM")!;
    const lmSlot = inspected.unclaimedRoster.find((r) => r.initials === "LM")!;

    await callFunction("joinMove", { code: memberCode, rosterId: emSlot.rosterId }, earlyMember.idToken);
    // Ensure distinct joinedAt ordering
    await new Promise((resolve) => setTimeout(resolve, 25));
    await callFunction("joinMove", { code: memberCode, rosterId: lmSlot.rosterId }, lateMember.idToken);

    await callFunction("deleteAccount", {}, owner.idToken);

    const db = getFirestore();
    const [moveSnap, earlyMemberSnap, earlyMoveRefSnap, lateMemberSnap, oldOwnerMemberSnap] =
      await Promise.all([
        db.collection("moves").doc(moveId).get(),
        db.collection("moves").doc(moveId).collection("members").doc(earlyMember.uid).get(),
        db.collection("users").doc(earlyMember.uid).collection("moveRefs").doc(moveId).get(),
        db.collection("moves").doc(moveId).collection("members").doc(lateMember.uid).get(),
        db.collection("moves").doc(moveId).collection("members").doc(owner.uid).get(),
      ]);

    assert.equal(moveSnap.data()?.ownerUid, earlyMember.uid);
    assert.equal(moveSnap.data()?.memberCount, 2);
    assert.equal(earlyMemberSnap.data()?.role, "OWNER");
    assert.equal(earlyMoveRefSnap.data()?.role, "OWNER");
    assert.equal(lateMemberSnap.data()?.role, "MEMBER");
    assert.equal(oldOwnerMemberSnap.exists, false);
    await assert.rejects(() => getAuth().getUser(owner.uid));
  });

  it("F-ACC-04: member deletes account -> left all moves, user doc and Auth user deleted, created data remains", async () => {
    const owner = await createAuthUser("Owner");
    const member = await createAuthUser("Departing Member");

    const { moveId, joinCode } = await callFunction<{ moveId: string; joinCode: string }>(
      "createMove",
      { name: "Continuing Move" },
      owner.idToken,
    );
    await callFunction("joinMove", { code: joinCode }, member.idToken);

    const db = getFirestore();
    const boxId = crypto.randomUUID().toLowerCase();
    const now = FieldValue.serverTimestamp();
    await db.collection("moves").doc(moveId).collection("boxes").doc(boxId).set({
      shortCode: "DM-01",
      name: "Garage Tools",
      items: ["Wrench"],
      notes: "",
      status: "PACKED",
      personId: null,
      destinationSpaceId: "spc-garage",
      printedAt: null,
      createdAt: now,
      createdBy: member.uid,
      updatedAt: now,
      updatedBy: member.uid,
    });

    await callFunction("deleteAccount", {}, member.idToken);

    const [moveSnap, memberSnap, userSnap, boxSnap] = await Promise.all([
      db.collection("moves").doc(moveId).get(),
      db.collection("moves").doc(moveId).collection("members").doc(member.uid).get(),
      db.collection("users").doc(member.uid).get(),
      db.collection("moves").doc(moveId).collection("boxes").doc(boxId).get(),
    ]);

    assert.equal(moveSnap.data()?.memberCount, 1);
    assert.equal(memberSnap.exists, false);
    assert.equal(userSnap.exists, false);
    assert.equal(boxSnap.exists, true);
    assert.equal(boxSnap.data()?.createdBy, member.uid);
    await assert.rejects(() => getAuth().getUser(member.uid));
  });
});
