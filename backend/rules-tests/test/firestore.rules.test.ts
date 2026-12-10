import { after, before, beforeEach, describe, it } from "node:test";
import assert from "node:assert/strict";
import * as fs from "node:fs";
import * as path from "node:path";
import * as crypto from "node:crypto";
import {
  assertFails,
  assertSucceeds,
  initializeTestEnvironment,
  RulesTestEnvironment,
} from "@firebase/rules-unit-testing";
import {
  collection,
  deleteDoc,
  doc,
  getDoc,
  getDocs,
  serverTimestamp,
  setDoc,
  Timestamp,
  updateDoc,
  writeBatch,
  Firestore,
} from "firebase/firestore";

const PROJECT_ID = "demo-smoothmoves";
const MOVE_A = "11111111-1111-4111-8111-111111111111";
const MOVE_B = "22222222-2222-4222-8222-222222222222";

const OWNER_UID = "user-owner-a";
const MEMBER_UID = "user-member-a";
const HELPER_UID = "user-helper-a";
const HELPER_PERSON_ID = "33333333-3333-4333-8333-333333333333";
const OUTSIDER_UID = "user-outsider";

function newUuid(): string {
  return crypto.randomUUID().toLowerCase();
}

function parseFirestoreEmulatorHost(): { host: string; port: number } {
  const raw = process.env.FIRESTORE_EMULATOR_HOST ?? "127.0.0.1:8080";
  const [host, portStr] = raw.split(":");
  return { host: host || "127.0.0.1", port: Number(portStr || "8080") };
}

let testEnv: RulesTestEnvironment;

async function seedBaseMoves(): Promise<void> {
  const fixedTime = Timestamp.fromMillis(1_700_000_000_000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore() as unknown as Firestore;

    // Users and moveRefs
    await setDoc(doc(db, "users", OWNER_UID), {
      displayName: "Alex",
      createdAt: fixedTime,
    });
    await setDoc(doc(db, "users", OWNER_UID, "moveRefs", MOVE_A), {
      role: "OWNER",
      joinedAt: fixedTime,
    });
    await setDoc(doc(db, "users", MEMBER_UID), {
      displayName: "Sam",
      createdAt: fixedTime,
    });
    await setDoc(doc(db, "users", MEMBER_UID, "moveRefs", MOVE_A), {
      role: "MEMBER",
      joinedAt: fixedTime,
    });
    await setDoc(doc(db, "users", OUTSIDER_UID), {
      displayName: "Casey",
      createdAt: fixedTime,
    });
    await setDoc(doc(db, "users", OUTSIDER_UID, "moveRefs", MOVE_B), {
      role: "OWNER",
      joinedAt: fixedTime,
    });

    // Server-only collections
    await setDoc(doc(db, "joinCodes", "AB12CD34XZ"), {
      moveId: MOVE_A,
      createdBy: OWNER_UID,
      createdAt: fixedTime,
      expiresAt: Timestamp.fromMillis(1_800_000_000_000),
      revokedAt: null,
    });
    await setDoc(doc(db, "rateLimits", OUTSIDER_UID), {
      failedJoins: [fixedTime],
    });

    // Move A (OWNER_UID + MEMBER_UID)
    await setDoc(doc(db, "moves", MOVE_A), {
      name: "Oak Street Move",
      ownerUid: OWNER_UID,
      moveDate: "2027-03-15",
      currency: "USD",
      budgetTotalMinor: 250000,
      memberCount: 2,
      templateVersion: 1,
      schemaVersion: 3,
      createdAt: fixedTime,
      createdBy: OWNER_UID,
      updatedAt: fixedTime,
      updatedBy: OWNER_UID,
    });
    await setDoc(doc(db, "moves", MOVE_A, "members", OWNER_UID), {
      role: "OWNER",
      displayName: "Alex",
      joinedAt: fixedTime,
      linkedPersonId: null,
    });
    await setDoc(doc(db, "moves", MOVE_A, "members", MEMBER_UID), {
      role: "MEMBER",
      displayName: "Sam",
      initials: "SM",
      joinedAt: fixedTime,
      linkedPersonId: null,
    });
    await setDoc(doc(db, "moves", MOVE_A, "members", HELPER_UID), {
      role: "HELPER",
      displayName: "Pat Helper",
      initials: "PH",
      joinedAt: fixedTime,
      linkedPersonId: HELPER_PERSON_ID,
    });
    await setDoc(doc(db, "moves", MOVE_A, "roster", "44444444-4444-4444-8444-444444444444"), {
      name: "Taylor",
      initials: "TY",
      color: "PURPLE",
      personId: "55555555-5555-4555-8555-555555555555",
      claimedByUid: null,
      claimedAt: null,
      createdAt: fixedTime,
      createdBy: OWNER_UID,
      updatedAt: fixedTime,
      updatedBy: OWNER_UID,
    });
    await setDoc(doc(db, "moves", MOVE_A, "private", "join"), {
      code: "AB12CD34XZ",
      expiresAt: Timestamp.fromMillis(1_800_000_000_000),
      createdAt: fixedTime,
    });

    // Move B (OUTSIDER_UID owns Move B)
    await setDoc(doc(db, "moves", MOVE_B), {
      name: "Maple Move",
      ownerUid: OUTSIDER_UID,
      moveDate: null,
      currency: "USD",
      budgetTotalMinor: null,
      memberCount: 1,
      templateVersion: 1,
      schemaVersion: 3,
      createdAt: fixedTime,
      createdBy: OUTSIDER_UID,
      updatedAt: fixedTime,
      updatedBy: OUTSIDER_UID,
    });
    await setDoc(doc(db, "moves", MOVE_B, "members", OUTSIDER_UID), {
      role: "OWNER",
      displayName: "Casey",
      joinedAt: fixedTime,
      linkedPersonId: null,
    });
  });
}

function dbFor(uid: string | null): Firestore {
  if (uid === null) {
    return testEnv.unauthenticatedContext().firestore() as unknown as Firestore;
  }
  return testEnv.authenticatedContext(uid).firestore() as unknown as Firestore;
}

function clientProvenance(uid: string) {
  return {
    createdAt: serverTimestamp(),
    createdBy: uid,
    updatedAt: serverTimestamp(),
    updatedBy: uid,
  };
}

function validPersonPayload(uid: string) {
  return {
    name: "Jordan",
    initials: "J",
    color: "ORANGE",
    linkedUid: null,
    archivedAt: null,
    ...clientProvenance(uid),
  };
}

function validSpacePayload(uid: string) {
  return {
    name: "Kitchen",
    kind: "ROOM",
    color: "BLUE",
    icon: "kitchen",
    archivedAt: null,
    ...clientProvenance(uid),
  };
}

function validBoxPayload(uid: string) {
  return {
    shortCode: "JK-01",
    name: "Pots and Pans",
    items: ["Skillet", "Saucepan"],
    notes: "Heavy bottom",
    status: "PACKED",
    personId: null,
    destinationSpaceId: "spc-kitchen",
    printedAt: null,
    ...clientProvenance(uid),
  };
}

function validActivityPayload(uid: string, boxId: string) {
  return {
    boxId,
    boxLabel: "Pots and Pans (K7M2-QD4X)",
    fromStatus: "PREPARED",
    toStatus: "PACKED",
    source: "SCAN",
    at: serverTimestamp(),
    by: uid,
    ...clientProvenance(uid),
  };
}

function validTaskPayload(uid: string) {
  return {
    phaseId: "packing",
    title: "Pack kitchen cookware",
    description: "Wrap cast iron and lids",
    status: "TODO",
    priority: "HIGH",
    dueOffsetDays: -14,
    dueDate: "2027-03-01",
    dueSource: "TEMPLATE",
    assignedPersonId: null,
    subtasks: [
      { id: newUuid(), title: "Buy bubble wrap", done: false },
    ],
    templateKey: null,
    doneAt: null,
    ...clientProvenance(uid),
  };
}

function validCategoryPayload(uid: string) {
  return {
    name: "Packing Supplies",
    plannedMinor: 15000,
    color: "BLUE",
    icon: "inventory_2",
    systemKey: null,
    ...clientProvenance(uid),
  };
}

function validExpensePayload(uid: string, categoryId: string) {
  return {
    categoryId,
    amountMinor: 4299,
    date: "2027-02-20",
    merchant: "Hardware Co",
    note: "Tape and markers",
    ...clientProvenance(uid),
  };
}

describe("Smooth Moves Firestore Security Rules", () => {
  before(async () => {
    const rulesPath = path.resolve(__dirname, "../../firestore.rules");
    const rules = fs.readFileSync(rulesPath, "utf8");
    const { host, port } = parseFirestoreEmulatorHost();
    testEnv = await initializeTestEnvironment({
      projectId: PROJECT_ID,
      firestore: { rules, host, port },
    });
  });

  after(async () => {
    if (testEnv) {
      await testEnv.cleanup();
    }
  });

  beforeEach(async () => {
    await testEnv.clearFirestore();
    await seedBaseMoves();
  });

  describe("2.1 Access control", () => {
    it("R-AUTH-01: unauthenticated read of anything under moves/** or users/** is denied", async () => {
      const anonDb = dbFor(null);
      await assertFails(getDoc(doc(anonDb, "moves", MOVE_A)));
      await assertFails(getDocs(collection(anonDb, "moves", MOVE_A, "boxes")));
      await assertFails(getDoc(doc(anonDb, "users", OWNER_UID)));
      await assertFails(getDocs(collection(anonDb, "users", OWNER_UID, "moveRefs")));
    });

    it("R-AUTH-02: signed-in non-member reads moves/{m} -> denied", async () => {
      const outsiderDb = dbFor(OUTSIDER_UID);
      await assertFails(getDoc(doc(outsiderDb, "moves", MOVE_A)));
    });

    it("R-AUTH-03: non-member lists each data collection -> denied", async () => {
      const outsiderDb = dbFor(OUTSIDER_UID);
      const subcollections = [
        "members",
        "people",
        "spaces",
        "boxes",
        "activity",
        "tasks",
        "categories",
        "expenses",
      ];
      for (const colName of subcollections) {
        await assertFails(getDocs(collection(outsiderDb, "moves", MOVE_A, colName)));
      }
    });

    it("R-AUTH-04: non-member creates, updates, deletes in each data collection -> denied", async () => {
      const personId = newUuid();
      const spaceId = newUuid();
      const boxId = newUuid();
      const actId = newUuid();
      const taskId = newUuid();
      const catId = newUuid();
      const expId = newUuid();

      // Pre-seed valid docs in Move A as member so we can test outsider update & delete too
      const memberDb = dbFor(MEMBER_UID);
      await assertSucceeds(setDoc(doc(memberDb, "moves", MOVE_A, "people", personId), validPersonPayload(MEMBER_UID)));
      await assertSucceeds(setDoc(doc(memberDb, "moves", MOVE_A, "spaces", spaceId), validSpacePayload(MEMBER_UID)));
      await assertSucceeds(setDoc(doc(memberDb, "moves", MOVE_A, "boxes", boxId), validBoxPayload(MEMBER_UID)));
      await assertSucceeds(setDoc(doc(memberDb, "moves", MOVE_A, "activity", actId), validActivityPayload(MEMBER_UID, boxId)));
      await assertSucceeds(setDoc(doc(memberDb, "moves", MOVE_A, "tasks", taskId), validTaskPayload(MEMBER_UID)));
      await assertSucceeds(setDoc(doc(memberDb, "moves", MOVE_A, "categories", catId), validCategoryPayload(MEMBER_UID)));
      await assertSucceeds(setDoc(doc(memberDb, "moves", MOVE_A, "expenses", expId), validExpensePayload(MEMBER_UID, catId)));

      const outsiderDb = dbFor(OUTSIDER_UID);
      // Creates
      await assertFails(setDoc(doc(outsiderDb, "moves", MOVE_A, "people", newUuid()), validPersonPayload(OUTSIDER_UID)));
      await assertFails(setDoc(doc(outsiderDb, "moves", MOVE_A, "spaces", newUuid()), validSpacePayload(OUTSIDER_UID)));
      await assertFails(setDoc(doc(outsiderDb, "moves", MOVE_A, "boxes", newUuid()), validBoxPayload(OUTSIDER_UID)));
      await assertFails(setDoc(doc(outsiderDb, "moves", MOVE_A, "activity", newUuid()), validActivityPayload(OUTSIDER_UID, boxId)));
      await assertFails(setDoc(doc(outsiderDb, "moves", MOVE_A, "tasks", newUuid()), validTaskPayload(OUTSIDER_UID)));
      await assertFails(setDoc(doc(outsiderDb, "moves", MOVE_A, "categories", newUuid()), validCategoryPayload(OUTSIDER_UID)));
      await assertFails(setDoc(doc(outsiderDb, "moves", MOVE_A, "expenses", newUuid()), validExpensePayload(OUTSIDER_UID, catId)));

      // Updates
      const upd = { updatedAt: serverTimestamp(), updatedBy: OUTSIDER_UID };
      await assertFails(updateDoc(doc(outsiderDb, "moves", MOVE_A, "people", personId), { name: "Hack", ...upd }));
      await assertFails(updateDoc(doc(outsiderDb, "moves", MOVE_A, "spaces", spaceId), { name: "Hack", ...upd }));
      await assertFails(updateDoc(doc(outsiderDb, "moves", MOVE_A, "boxes", boxId), { name: "Hack", ...upd }));
      await assertFails(updateDoc(doc(outsiderDb, "moves", MOVE_A, "tasks", taskId), { title: "Hack", ...upd }));
      await assertFails(updateDoc(doc(outsiderDb, "moves", MOVE_A, "categories", catId), { name: "Hack", ...upd }));
      await assertFails(updateDoc(doc(outsiderDb, "moves", MOVE_A, "expenses", expId), { note: "Hack", ...upd }));

      // Deletes
      for (const [colName, id] of [
        ["people", personId],
        ["spaces", spaceId],
        ["boxes", boxId],
        ["activity", actId],
        ["tasks", taskId],
        ["categories", catId],
        ["expenses", expId],
      ] as const) {
        await assertFails(deleteDoc(doc(outsiderDb, "moves", MOVE_A, colName, id)));
      }
    });

    it("R-AUTH-05: member reads the move and lists every data collection -> allowed", async () => {
      const memberDb = dbFor(MEMBER_UID);
      await assertSucceeds(getDoc(doc(memberDb, "moves", MOVE_A)));
      for (const colName of ["members", "people", "spaces", "boxes", "activity", "tasks", "categories", "expenses"]) {
        await assertSucceeds(getDocs(collection(memberDb, "moves", MOVE_A, colName)));
      }
    });

    it("R-AUTH-06: member of move A reads or writes move B -> denied", async () => {
      const memberADb = dbFor(MEMBER_UID);
      await assertFails(getDoc(doc(memberADb, "moves", MOVE_B)));
      await assertFails(getDocs(collection(memberADb, "moves", MOVE_B, "boxes")));
      await assertFails(setDoc(doc(memberADb, "moves", MOVE_B, "boxes", newUuid()), validBoxPayload(MEMBER_UID)));
    });

    it("R-AUTH-07: signed-in user reads moves/default/** or a guessed id -> denied", async () => {
      const memberDb = dbFor(MEMBER_UID);
      await assertFails(getDoc(doc(memberDb, "moves", "default")));
      await assertFails(getDocs(collection(memberDb, "moves", "default", "boxes")));
      const guessedMoveId = newUuid();
      await assertFails(getDoc(doc(memberDb, "moves", guessedMoveId)));
      await assertFails(getDocs(collection(memberDb, "moves", guessedMoveId, "tasks")));
    });

    it("R-AUTH-08: a removed member (members doc deleted) loses all access immediately -> denied", async () => {
      const memberDb = dbFor(MEMBER_UID);
      await assertSucceeds(getDoc(doc(memberDb, "moves", MOVE_A)));

      await testEnv.withSecurityRulesDisabled(async (ctx) => {
        const adminDb = ctx.firestore() as unknown as Firestore;
        await deleteDoc(doc(adminDb, "moves", MOVE_A, "members", MEMBER_UID));
      });

      await assertFails(getDoc(doc(memberDb, "moves", MOVE_A)));
      await assertFails(getDocs(collection(memberDb, "moves", MOVE_A, "boxes")));
      await assertFails(setDoc(doc(memberDb, "moves", MOVE_A, "boxes", newUuid()), validBoxPayload(MEMBER_UID)));
    });

    it("R-AUTH-09: any user reads or writes joinCodes/* or rateLimits/* -> denied", async () => {
      for (const uid of [null, OWNER_UID, MEMBER_UID, OUTSIDER_UID]) {
        const db = dbFor(uid);
        await assertFails(getDoc(doc(db, "joinCodes", "AB12CD34XZ")));
        await assertFails(setDoc(doc(db, "joinCodes", "ZZZZZZZZZZ"), { moveId: MOVE_A }));
        await assertFails(getDoc(doc(db, "rateLimits", OUTSIDER_UID)));
        await assertFails(setDoc(doc(db, "rateLimits", OWNER_UID), { failedJoins: [] }));
      }
    });

    it("R-AUTH-10: user reads their own users/{uid} and moveRefs; reads another user's -> own allowed, other denied", async () => {
      const ownerDb = dbFor(OWNER_UID);
      await assertSucceeds(getDoc(doc(ownerDb, "users", OWNER_UID)));
      await assertSucceeds(getDocs(collection(ownerDb, "users", OWNER_UID, "moveRefs")));
      await assertSucceeds(updateDoc(doc(ownerDb, "users", OWNER_UID), { displayName: "Alex Updated" }));

      await assertFails(getDoc(doc(ownerDb, "users", MEMBER_UID)));
      await assertFails(getDocs(collection(ownerDb, "users", MEMBER_UID, "moveRefs")));
      await assertFails(updateDoc(doc(ownerDb, "users", MEMBER_UID), { displayName: "Hijack" }));
      await assertFails(deleteDoc(doc(ownerDb, "users", OWNER_UID)));
    });

    it("R-AUTH-11: client writes moveRefs, members, or private/join -> denied", async () => {
      const ownerDb = dbFor(OWNER_UID);
      await assertFails(
        setDoc(doc(ownerDb, "users", OWNER_UID, "moveRefs", MOVE_B), {
          role: "OWNER",
          joinedAt: serverTimestamp(),
        }),
      );
      await assertFails(
        setDoc(doc(ownerDb, "moves", MOVE_A, "members", OUTSIDER_UID), {
          role: "MEMBER",
          displayName: "Escalated",
          joinedAt: serverTimestamp(),
          linkedPersonId: null,
        }),
      );
      await assertFails(
        updateDoc(doc(ownerDb, "moves", MOVE_A, "members", MEMBER_UID), {
          role: "OWNER",
        }),
      );
      await assertFails(
        setDoc(doc(ownerDb, "moves", MOVE_A, "private", "join"), {
          code: "1234567890",
          expiresAt: serverTimestamp(),
          createdAt: serverTimestamp(),
        }),
      );
    });

    it("R-AUTH-12: owner and full member read private/join; helper and outsider denied", async () => {
      const memberDb = dbFor(MEMBER_UID);
      const ownerDb = dbFor(OWNER_UID);
      const helperDb = dbFor(HELPER_UID);
      const outsiderDb = dbFor(OUTSIDER_UID);
      await assertSucceeds(getDoc(doc(memberDb, "moves", MOVE_A, "private", "join")));
      const snap = await assertSucceeds(getDoc(doc(ownerDb, "moves", MOVE_A, "private", "join")));
      assert.equal(snap.data()?.code, "AB12CD34XZ");
      await assertFails(getDoc(doc(helperDb, "moves", MOVE_A, "private", "join")));
      await assertFails(getDoc(doc(outsiderDb, "moves", MOVE_A, "private", "join")));
    });
  });

  describe("2.2 The move document", () => {
    it("R-MOVE-01: client creates or deletes moves/{id} -> denied", async () => {
      const ownerDb = dbFor(OWNER_UID);
      await assertFails(
        setDoc(doc(ownerDb, "moves", newUuid()), {
          name: "Client Created Move",
          ownerUid: OWNER_UID,
          moveDate: null,
          currency: "USD",
          budgetTotalMinor: null,
          memberCount: 1,
          templateVersion: 1,
          schemaVersion: 3,
          ...clientProvenance(OWNER_UID),
        }),
      );
      await assertFails(deleteDoc(doc(ownerDb, "moves", MOVE_A)));
    });

    it("R-MOVE-02: member updates name, moveDate, budgetTotalMinor with valid values -> allowed", async () => {
      const memberDb = dbFor(MEMBER_UID);
      await assertSucceeds(
        updateDoc(doc(memberDb, "moves", MOVE_A), {
          name: "Pine Avenue Move",
          moveDate: "2028-02-29",
          budgetTotalMinor: 300000,
          updatedAt: serverTimestamp(),
          updatedBy: MEMBER_UID,
        }),
      );
      await assertSucceeds(
        updateDoc(doc(memberDb, "moves", MOVE_A), {
          moveDate: null,
          budgetTotalMinor: null,
          updatedAt: serverTimestamp(),
          updatedBy: MEMBER_UID,
        }),
      );
    });

    it("R-MOVE-03: member changes ownerUid, memberCount, currency, schemaVersion, templateVersion -> denied", async () => {
      const ownerDb = dbFor(OWNER_UID);
      const memberDb = dbFor(MEMBER_UID);
      const baseUpd = { updatedAt: serverTimestamp(), updatedBy: MEMBER_UID };

      await assertFails(updateDoc(doc(memberDb, "moves", MOVE_A), { ownerUid: MEMBER_UID, ...baseUpd }));
      await assertFails(updateDoc(doc(memberDb, "moves", MOVE_A), { memberCount: 5, ...baseUpd }));
      await assertFails(updateDoc(doc(ownerDb, "moves", MOVE_A), { currency: "EUR", updatedAt: serverTimestamp(), updatedBy: OWNER_UID }));
      await assertFails(updateDoc(doc(memberDb, "moves", MOVE_A), { schemaVersion: 4, ...baseUpd }));
      await assertFails(updateDoc(doc(memberDb, "moves", MOVE_A), { templateVersion: 2, ...baseUpd }));
    });

    it("R-MOVE-04: invalid moveDate, negative budget, name > 80 chars -> denied", async () => {
      const memberDb = dbFor(MEMBER_UID);
      const baseUpd = { updatedAt: serverTimestamp(), updatedBy: MEMBER_UID };

      await assertFails(updateDoc(doc(memberDb, "moves", MOVE_A), { moveDate: "2027-02-29", ...baseUpd }));
      await assertFails(updateDoc(doc(memberDb, "moves", MOVE_A), { moveDate: "2027-04-31", ...baseUpd }));
      await assertFails(updateDoc(doc(memberDb, "moves", MOVE_A), { moveDate: "2027-13-01", ...baseUpd }));
      await assertFails(updateDoc(doc(memberDb, "moves", MOVE_A), { moveDate: "not-a-date", ...baseUpd }));
      await assertFails(updateDoc(doc(memberDb, "moves", MOVE_A), { budgetTotalMinor: -1, ...baseUpd }));
      await assertFails(updateDoc(doc(memberDb, "moves", MOVE_A), { budgetTotalMinor: 12.5, ...baseUpd }));
      await assertFails(updateDoc(doc(memberDb, "moves", MOVE_A), { name: "x".repeat(81), ...baseUpd }));
      await assertFails(updateDoc(doc(memberDb, "moves", MOVE_A), { name: "", ...baseUpd }));
    });
  });

  describe("2.3 Data collections", () => {
    it("R-DATA-01: member creates a valid document in each collection with createdBy == uid and createdAt == request.time -> allowed", async () => {
      const memberDb = dbFor(MEMBER_UID);
      const catId = newUuid();
      await assertSucceeds(setDoc(doc(memberDb, "moves", MOVE_A, "people", newUuid()), validPersonPayload(MEMBER_UID)));
      await assertSucceeds(setDoc(doc(memberDb, "moves", MOVE_A, "spaces", newUuid()), validSpacePayload(MEMBER_UID)));
      await assertSucceeds(setDoc(doc(memberDb, "moves", MOVE_A, "boxes", newUuid()), validBoxPayload(MEMBER_UID)));
      await assertSucceeds(setDoc(doc(memberDb, "moves", MOVE_A, "tasks", newUuid()), validTaskPayload(MEMBER_UID)));
      await assertSucceeds(setDoc(doc(memberDb, "moves", MOVE_A, "categories", catId), validCategoryPayload(MEMBER_UID)));
      await assertSucceeds(setDoc(doc(memberDb, "moves", MOVE_A, "expenses", newUuid()), validExpensePayload(MEMBER_UID, catId)));
    });

    it("R-DATA-02: create with someone else's createdBy, or a client-supplied past createdAt -> denied", async () => {
      const memberDb = dbFor(MEMBER_UID);
      await assertFails(
        setDoc(doc(memberDb, "moves", MOVE_A, "boxes", newUuid()), {
          ...validBoxPayload(MEMBER_UID),
          createdBy: OWNER_UID,
        }),
      );
      await assertFails(
        setDoc(doc(memberDb, "moves", MOVE_A, "boxes", newUuid()), {
          ...validBoxPayload(MEMBER_UID),
          createdAt: Timestamp.fromMillis(1_600_000_000_000),
        }),
      );
    });

    it("R-DATA-03: update only changed fields with updatedBy == uid, updatedAt == request.time -> allowed", async () => {
      const ownerDb = dbFor(OWNER_UID);
      const memberDb = dbFor(MEMBER_UID);
      const boxId = newUuid();
      await assertSucceeds(setDoc(doc(ownerDb, "moves", MOVE_A, "boxes", boxId), validBoxPayload(OWNER_UID)));

      await assertSucceeds(
        updateDoc(doc(memberDb, "moves", MOVE_A, "boxes", boxId), {
          notes: "Updated by Sam",
          updatedBy: MEMBER_UID,
          updatedAt: serverTimestamp(),
        }),
      );
    });

    it("R-DATA-04: update changing createdAt/createdBy, or a wrong updatedBy -> denied", async () => {
      const ownerDb = dbFor(OWNER_UID);
      const memberDb = dbFor(MEMBER_UID);
      const boxId = newUuid();
      await assertSucceeds(setDoc(doc(ownerDb, "moves", MOVE_A, "boxes", boxId), validBoxPayload(OWNER_UID)));

      await assertFails(
        updateDoc(doc(memberDb, "moves", MOVE_A, "boxes", boxId), {
          createdBy: MEMBER_UID,
          updatedBy: MEMBER_UID,
          updatedAt: serverTimestamp(),
        }),
      );
      await assertFails(
        updateDoc(doc(memberDb, "moves", MOVE_A, "boxes", boxId), {
          createdAt: serverTimestamp(),
          updatedBy: MEMBER_UID,
          updatedAt: serverTimestamp(),
        }),
      );
      await assertFails(
        updateDoc(doc(memberDb, "moves", MOVE_A, "boxes", boxId), {
          notes: "Spoofed updater",
          updatedBy: OWNER_UID,
          updatedAt: serverTimestamp(),
        }),
      );
      await assertFails(
        updateDoc(doc(memberDb, "moves", MOVE_A, "boxes", boxId), {
          notes: "Spoofed timestamp",
          updatedBy: MEMBER_UID,
          updatedAt: Timestamp.fromMillis(1_600_000_000_000),
        }),
      );
    });

    it("R-DATA-05: unknown enum, wrong type, missing required field, oversized string or array, unknown extra field -> denied", async () => {
      const memberDb = dbFor(MEMBER_UID);

      // Unknown enum on space
      await assertFails(
        setDoc(doc(memberDb, "moves", MOVE_A, "spaces", newUuid()), {
          ...validSpacePayload(MEMBER_UID),
          kind: "ATTIC",
        }),
      );
      // Wrong type on box notes
      await assertFails(
        setDoc(doc(memberDb, "moves", MOVE_A, "boxes", newUuid()), {
          ...validBoxPayload(MEMBER_UID),
          notes: 12345,
        }),
      );
      // Missing required field (initials omitted on person)
      const missingFieldPerson: Record<string, unknown> = { ...validPersonPayload(MEMBER_UID) };
      delete missingFieldPerson.initials;
      await assertFails(setDoc(doc(memberDb, "moves", MOVE_A, "people", newUuid()), missingFieldPerson));

      // Oversized string on box notes (> 500)
      await assertFails(
        setDoc(doc(memberDb, "moves", MOVE_A, "boxes", newUuid()), {
          ...validBoxPayload(MEMBER_UID),
          notes: "n".repeat(501),
        }),
      );

      // Unknown extra field on create AND on update
      await assertFails(
        setDoc(doc(memberDb, "moves", MOVE_A, "boxes", newUuid()), {
          ...validBoxPayload(MEMBER_UID),
          fragile: true,
        }),
      );
      const validBoxId = newUuid();
      await assertSucceeds(setDoc(doc(memberDb, "moves", MOVE_A, "boxes", validBoxId), validBoxPayload(MEMBER_UID)));
      await assertFails(
        updateDoc(doc(memberDb, "moves", MOVE_A, "boxes", validBoxId), {
          extraField: "not-allowed",
          updatedBy: MEMBER_UID,
          updatedAt: serverTimestamp(),
        }),
      );
    });

    it("R-DATA-06: archive a person/space (archivedAt set) and un-archive -> allowed", async () => {
      const memberDb = dbFor(MEMBER_UID);
      const personId = newUuid();
      const spaceId = newUuid();
      await assertSucceeds(setDoc(doc(memberDb, "moves", MOVE_A, "people", personId), validPersonPayload(MEMBER_UID)));
      await assertSucceeds(setDoc(doc(memberDb, "moves", MOVE_A, "spaces", spaceId), validSpacePayload(MEMBER_UID)));

      await assertSucceeds(
        updateDoc(doc(memberDb, "moves", MOVE_A, "people", personId), {
          archivedAt: serverTimestamp(),
          updatedAt: serverTimestamp(),
          updatedBy: MEMBER_UID,
        }),
      );
      await assertSucceeds(
        updateDoc(doc(memberDb, "moves", MOVE_A, "people", personId), {
          archivedAt: null,
          updatedAt: serverTimestamp(),
          updatedBy: MEMBER_UID,
        }),
      );
      await assertSucceeds(
        updateDoc(doc(memberDb, "moves", MOVE_A, "spaces", spaceId), {
          archivedAt: serverTimestamp(),
          updatedAt: serverTimestamp(),
          updatedBy: MEMBER_UID,
        }),
      );
      await assertSucceeds(
        updateDoc(doc(memberDb, "moves", MOVE_A, "spaces", spaceId), {
          archivedAt: null,
          updatedAt: serverTimestamp(),
          updatedBy: MEMBER_UID,
        }),
      );
    });

    it("R-DATA-07: delete a box, task, expense, category (member) -> allowed", async () => {
      const memberDb = dbFor(MEMBER_UID);
      const boxId = newUuid();
      const taskId = newUuid();
      const catId = newUuid();
      const expId = newUuid();

      await assertSucceeds(setDoc(doc(memberDb, "moves", MOVE_A, "boxes", boxId), validBoxPayload(MEMBER_UID)));
      await assertSucceeds(setDoc(doc(memberDb, "moves", MOVE_A, "tasks", taskId), validTaskPayload(MEMBER_UID)));
      await assertSucceeds(setDoc(doc(memberDb, "moves", MOVE_A, "categories", catId), validCategoryPayload(MEMBER_UID)));
      await assertSucceeds(setDoc(doc(memberDb, "moves", MOVE_A, "expenses", expId), validExpensePayload(MEMBER_UID, catId)));

      await assertSucceeds(deleteDoc(doc(memberDb, "moves", MOVE_A, "boxes", boxId)));
      await assertSucceeds(deleteDoc(doc(memberDb, "moves", MOVE_A, "tasks", taskId)));
      await assertSucceeds(deleteDoc(doc(memberDb, "moves", MOVE_A, "expenses", expId)));
      await assertSucceeds(deleteDoc(doc(memberDb, "moves", MOVE_A, "categories", catId)));
    });

    it("R-DATA-08: delete a person or space -> denied", async () => {
      const ownerDb = dbFor(OWNER_UID);
      const personId = newUuid();
      const spaceId = newUuid();
      await assertSucceeds(setDoc(doc(ownerDb, "moves", MOVE_A, "people", personId), validPersonPayload(OWNER_UID)));
      await assertSucceeds(setDoc(doc(ownerDb, "moves", MOVE_A, "spaces", spaceId), validSpacePayload(OWNER_UID)));

      await assertFails(deleteDoc(doc(ownerDb, "moves", MOVE_A, "people", personId)));
      await assertFails(deleteDoc(doc(ownerDb, "moves", MOVE_A, "spaces", spaceId)));
    });

    it("R-DATA-09: a batch of 50, and a batch of 500, mixed writes by a member -> allowed", async () => {
      const memberDb = dbFor(MEMBER_UID);

      // Batch of 50 mixed writes (tasks + boxes + activity entries)
      const batch50 = writeBatch(memberDb);
      for (let i = 0; i < 20; i++) {
        const bId = newUuid();
        batch50.set(doc(memberDb, "moves", MOVE_A, "boxes", bId), {
          ...validBoxPayload(MEMBER_UID),
          name: "",
          status: "PREPARED",
        });
        batch50.set(doc(memberDb, "moves", MOVE_A, "activity", newUuid()), {
          ...validActivityPayload(MEMBER_UID, bId),
          fromStatus: null,
          toStatus: "PREPARED",
        });
      }
      for (let i = 0; i < 10; i++) {
        batch50.set(doc(memberDb, "moves", MOVE_A, "tasks", `tpl-batch50-task-${i}`), {
          ...validTaskPayload(MEMBER_UID),
          templateKey: `batch50-task-${i}`,
        });
      }
      await assertSucceeds(batch50.commit());

      // Batch of 500 mixed writes (date-recompute + seeding/label-sheet scale)
      const batch500 = writeBatch(memberDb);
      batch500.update(doc(memberDb, "moves", MOVE_A), {
        moveDate: "2027-04-01",
        updatedAt: serverTimestamp(),
        updatedBy: MEMBER_UID,
      });
      for (let i = 0; i < 10; i++) {
        batch500.update(doc(memberDb, "moves", MOVE_A, "tasks", `tpl-batch50-task-${i}`), {
          dueDate: "2027-03-18",
          updatedAt: serverTimestamp(),
          updatedBy: MEMBER_UID,
        });
      }
      for (let i = 0; i < 489; i++) {
        batch500.set(doc(memberDb, "moves", MOVE_A, "tasks", newUuid()), {
          ...validTaskPayload(MEMBER_UID),
          subtasks: [],
        });
      }
      await assertSucceeds(batch500.commit());
    });

    it("R-DATA-10: document id is not a UUID, or a fixed seeded id outside its collection -> denied", async () => {
      const memberDb = dbFor(MEMBER_UID);

      // Fixed seeded IDs allowed in their designated collections
      await assertSucceeds(
        setDoc(doc(memberDb, "moves", MOVE_A, "tasks", "tpl-set-your-move-date"), {
          ...validTaskPayload(MEMBER_UID),
          templateKey: "set-your-move-date",
        }),
      );
      await assertSucceeds(
        setDoc(doc(memberDb, "moves", MOVE_A, "categories", "cat-miscellaneous"), {
          ...validCategoryPayload(MEMBER_UID),
          systemKey: "miscellaneous",
        }),
      );
      await assertSucceeds(
        setDoc(doc(memberDb, "moves", MOVE_A, "spaces", "spc-kitchen"), validSpacePayload(MEMBER_UID)),
      );

      // Non-UUID IDs denied everywhere
      await assertFails(setDoc(doc(memberDb, "moves", MOVE_A, "people", "person-jordan"), validPersonPayload(MEMBER_UID)));
      await assertFails(setDoc(doc(memberDb, "moves", MOVE_A, "boxes", "K7M2QD4X"), validBoxPayload(MEMBER_UID)));
      await assertFails(setDoc(doc(memberDb, "moves", MOVE_A, "expenses", "exp-1"), validExpensePayload(MEMBER_UID, "cat-miscellaneous")));
      await assertFails(setDoc(doc(memberDb, "moves", MOVE_A, "tasks", "task-1"), validTaskPayload(MEMBER_UID)));
      await assertFails(setDoc(doc(memberDb, "moves", MOVE_A, "categories", "custom_cat"), validCategoryPayload(MEMBER_UID)));
      await assertFails(setDoc(doc(memberDb, "moves", MOVE_A, "spaces", "room-1"), validSpacePayload(MEMBER_UID)));

      // Uppercase UUID rejected (contract requires lowercase UUID v4)
      await assertFails(
        setDoc(doc(memberDb, "moves", MOVE_A, "boxes", newUuid().toUpperCase()), validBoxPayload(MEMBER_UID)),
      );

      // Seeded IDs in the wrong collections denied
      await assertFails(setDoc(doc(memberDb, "moves", MOVE_A, "boxes", "tpl-wrong"), validBoxPayload(MEMBER_UID)));
      await assertFails(setDoc(doc(memberDb, "moves", MOVE_A, "people", "spc-kitchen"), validPersonPayload(MEMBER_UID)));
      await assertFails(setDoc(doc(memberDb, "moves", MOVE_A, "tasks", "cat-packing_supplies"), validTaskPayload(MEMBER_UID)));
      await assertFails(setDoc(doc(memberDb, "moves", MOVE_A, "categories", "tpl-task"), validCategoryPayload(MEMBER_UID)));
      await assertFails(setDoc(doc(memberDb, "moves", MOVE_A, "spaces", "cat-packing_supplies"), validSpacePayload(MEMBER_UID)));
    });
  });

  describe("2.4 Collection-specific rules", () => {
    it("R-BOX-01: create a box whose shortCode does not match ^[A-Z]{1,3}-(0[1-9]|[1-9][0-9]{1,3})$ -> denied", async () => {
      const memberDb = dbFor(MEMBER_UID);
      for (const badCode of ["k7m2qd4x", "K7M2-QD4X", "jk-01", "JK-1", "JK-00", "ABCD-01", "12-01", "JK-10000", ""]) {
        await assertFails(
          setDoc(doc(memberDb, "moves", MOVE_A, "boxes", newUuid()), {
            ...validBoxPayload(MEMBER_UID),
            shortCode: badCode,
          }),
        );
      }
    });

    it("R-BOX-02: update shortCode -> denied", async () => {
      const memberDb = dbFor(MEMBER_UID);
      const boxId = newUuid();
      await assertSucceeds(setDoc(doc(memberDb, "moves", MOVE_A, "boxes", boxId), validBoxPayload(MEMBER_UID)));
      await assertFails(
        updateDoc(doc(memberDb, "moves", MOVE_A, "boxes", boxId), {
          shortCode: "JK-02",
          updatedAt: serverTimestamp(),
          updatedBy: MEMBER_UID,
        }),
      );
    });

    it("R-BOX-03: status outside the six values (IN_TRANSIT, Packed, UNKNOWN) -> denied", async () => {
      const memberDb = dbFor(MEMBER_UID);
      for (const badStatus of ["IN_TRANSIT", "Packed", "UNKNOWN", ""]) {
        await assertFails(
          setDoc(doc(memberDb, "moves", MOVE_A, "boxes", newUuid()), {
            ...validBoxPayload(MEMBER_UID),
            status: badStatus,
          }),
        );
      }
      // UNLOADED is valid in Contract v3.2
      await assertSucceeds(
        setDoc(doc(memberDb, "moves", MOVE_A, "boxes", newUuid()), {
          ...validBoxPayload(MEMBER_UID),
          status: "UNLOADED",
        }),
      );
    });

    it("R-BOX-05: Contract v3.2 box photos, stagingLocation, and destinationLocation rules enforced", async () => {
      const memberDb = dbFor(MEMBER_UID);
      const helperDb = dbFor(HELPER_UID);
      const outsiderDb = dbFor(OUTSIDER_UID);
      const boxId = newUuid();

      await assertSucceeds(
        setDoc(doc(memberDb, "moves", MOVE_A, "boxes", boxId), {
          ...validBoxPayload(MEMBER_UID),
          status: "UNLOADED",
          stagingLocation: "Garage near side door",
          destinationLocation: "Upstairs hallway",
          boxIconBase64: "abc123base64icon==",
          hasContentsPhoto: true,
        }),
      );

      // Oversized stagingLocation (> 80 chars) denied
      await assertFails(
        updateDoc(doc(memberDb, "moves", MOVE_A, "boxes", boxId), {
          stagingLocation: "x".repeat(81),
          updatedAt: serverTimestamp(),
          updatedBy: MEMBER_UID,
        }),
      );

      // Contents photo subcollection: Member can create/update/delete 'contents'; Helper can read but not write; Outsider denied
      await assertSucceeds(
        setDoc(doc(memberDb, "moves", MOVE_A, "boxes", boxId, "photos", "contents"), {
          imageBase64: "contentsPhotoBase64Payload==",
          ...clientProvenance(MEMBER_UID),
        }),
      );
      await assertSucceeds(getDoc(doc(helperDb, "moves", MOVE_A, "boxes", boxId, "photos", "contents")));
      await assertFails(getDoc(doc(outsiderDb, "moves", MOVE_A, "boxes", boxId, "photos", "contents")));
      await assertFails(
        setDoc(doc(helperDb, "moves", MOVE_A, "boxes", boxId, "photos", "contents"), {
          imageBase64: "tampered==",
          ...clientProvenance(HELPER_UID),
        }),
      );
      await assertFails(
        setDoc(doc(memberDb, "moves", MOVE_A, "boxes", boxId, "photos", "arbitrary_slot"), {
          imageBase64: "wrongId==",
          ...clientProvenance(MEMBER_UID),
        }),
      );
      await assertSucceeds(deleteDoc(doc(memberDb, "moves", MOVE_A, "boxes", boxId, "photos", "contents")));
    });

    it("R-BOX-04: items with 101 entries, or an entry longer than 120 -> denied", async () => {
      const memberDb = dbFor(MEMBER_UID);

      // 100 valid items (including hostile characters) -> allowed
      const maxValidItems = Array.from({ length: 100 }, (_, i) =>
        i === 0 ? "Plates, bowls || cups ## fragile!" : `Item-${i}-${"x".repeat(100)}`,
      );
      await assertSucceeds(
        setDoc(doc(memberDb, "moves", MOVE_A, "boxes", newUuid()), {
          ...validBoxPayload(MEMBER_UID),
          items: maxValidItems,
        }),
      );

      // 101 entries -> denied
      const tooManyItems = Array.from({ length: 101 }, (_, i) => `Item ${i}`);
      await assertFails(
        setDoc(doc(memberDb, "moves", MOVE_A, "boxes", newUuid()), {
          ...validBoxPayload(MEMBER_UID),
          items: tooManyItems,
        }),
      );

      // Entry longer than 120 chars at the end of a 100-item list -> denied
      const oversizedEntryList = Array.from({ length: 100 }, (_, i) => (i === 99 ? "z".repeat(121) : `Item ${i}`));
      await assertFails(
        setDoc(doc(memberDb, "moves", MOVE_A, "boxes", newUuid()), {
          ...validBoxPayload(MEMBER_UID),
          items: oversizedEntryList,
        }),
      );

      // Empty string entry -> denied
      await assertFails(
        setDoc(doc(memberDb, "moves", MOVE_A, "boxes", newUuid()), {
          ...validBoxPayload(MEMBER_UID),
          items: ["Valid item", ""],
        }),
      );
    });

    it("R-ACT-01: member creates an activity entry with by == uid, valid toStatus and source -> allowed", async () => {
      const memberDb = dbFor(MEMBER_UID);
      const boxId = newUuid();
      await assertSucceeds(
        setDoc(doc(memberDb, "moves", MOVE_A, "activity", newUuid()), validActivityPayload(MEMBER_UID, boxId)),
      );
    });

    it("R-ACT-02: update or delete an activity entry -> denied", async () => {
      const ownerDb = dbFor(OWNER_UID);
      const entryId = newUuid();
      await assertSucceeds(
        setDoc(doc(ownerDb, "moves", MOVE_A, "activity", entryId), validActivityPayload(OWNER_UID, newUuid())),
      );
      await assertFails(
        updateDoc(doc(ownerDb, "moves", MOVE_A, "activity", entryId), {
          toStatus: "LOADED",
          updatedAt: serverTimestamp(),
          updatedBy: OWNER_UID,
        }),
      );
      await assertFails(deleteDoc(doc(ownerDb, "moves", MOVE_A, "activity", entryId)));
    });

    it("R-ACT-03: by differs from the caller -> denied", async () => {
      const memberDb = dbFor(MEMBER_UID);
      await assertFails(
        setDoc(doc(memberDb, "moves", MOVE_A, "activity", newUuid()), {
          ...validActivityPayload(MEMBER_UID, newUuid()),
          by: OWNER_UID,
        }),
      );
    });

    it("R-TASK-01: status outside TODO/IN_PROGRESS/DONE (COMPLETED, todo) -> denied", async () => {
      const memberDb = dbFor(MEMBER_UID);
      for (const badStatus of ["COMPLETED", "todo", "UNKNOWN", ""]) {
        await assertFails(
          setDoc(doc(memberDb, "moves", MOVE_A, "tasks", newUuid()), {
            ...validTaskPayload(MEMBER_UID),
            status: badStatus,
          }),
        );
      }
    });

    it("R-TASK-02: dueSource == TEMPLATE with dueOffsetDays == null -> denied", async () => {
      const memberDb = dbFor(MEMBER_UID);
      await assertFails(
        setDoc(doc(memberDb, "moves", MOVE_A, "tasks", newUuid()), {
          ...validTaskPayload(MEMBER_UID),
          dueSource: "TEMPLATE",
          dueOffsetDays: null,
        }),
      );
    });

    it("R-TASK-03: subtasks > 50, or a subtask title > 120 -> denied", async () => {
      const memberDb = dbFor(MEMBER_UID);

      // 50 valid subtasks (including hostile delimiter chars & emoji) -> allowed
      const fiftyValid = Array.from({ length: 50 }, (_, i) => ({
        id: newUuid(),
        title: i === 0 ? "Check, pipes || valves ## 📦" : `Subtask ${i}`,
        done: i % 2 === 0,
      }));
      await assertSucceeds(
        setDoc(doc(memberDb, "moves", MOVE_A, "tasks", newUuid()), {
          ...validTaskPayload(MEMBER_UID),
          subtasks: fiftyValid,
        }),
      );

      // 51 subtasks -> denied
      const fiftyOne = Array.from({ length: 51 }, (_, i) => ({
        id: newUuid(),
        title: `Subtask ${i}`,
        done: false,
      }));
      await assertFails(
        setDoc(doc(memberDb, "moves", MOVE_A, "tasks", newUuid()), {
          ...validTaskPayload(MEMBER_UID),
          subtasks: fiftyOne,
        }),
      );

      // Subtask title > 120 at index 49 -> denied
      const oversizedSubtasks = fiftyValid.map((s, idx) =>
        idx === 49 ? { ...s, title: "t".repeat(121) } : s,
      );
      await assertFails(
        setDoc(doc(memberDb, "moves", MOVE_A, "tasks", newUuid()), {
          ...validTaskPayload(MEMBER_UID),
          subtasks: oversizedSubtasks,
        }),
      );
    });

    it("R-TASK-04: extra fields on tasks (effort, labels, attachments) -> denied", async () => {
      const memberDb = dbFor(MEMBER_UID);
      for (const extraKey of ["effort", "labels", "attachments"]) {
        await assertFails(
          setDoc(doc(memberDb, "moves", MOVE_A, "tasks", newUuid()), {
            ...validTaskPayload(MEMBER_UID),
            [extraKey]: "extra",
          }),
        );
      }
      // Also test templateKey immutability on update
      const seededTaskId = "tpl-immutable-check";
      await assertSucceeds(
        setDoc(doc(memberDb, "moves", MOVE_A, "tasks", seededTaskId), {
          ...validTaskPayload(MEMBER_UID),
          templateKey: "immutable-check",
        }),
      );
      await assertFails(
        updateDoc(doc(memberDb, "moves", MOVE_A, "tasks", seededTaskId), {
          templateKey: "tampered-key",
          updatedAt: serverTimestamp(),
          updatedBy: MEMBER_UID,
        }),
      );
    });

    it("R-TASK-05: phaseId not one of the 11 phase ids -> denied", async () => {
      const memberDb = dbFor(MEMBER_UID);
      for (const badPhase of ["pre_move", "PACKING", "unknown", ""]) {
        await assertFails(
          setDoc(doc(memberDb, "moves", MOVE_A, "tasks", newUuid()), {
            ...validTaskPayload(MEMBER_UID),
            phaseId: badPhase,
          }),
        );
      }
    });

    it("R-EXP-01: amountMinor <= 0, non-integer, or floating point -> denied", async () => {
      const memberDb = dbFor(MEMBER_UID);
      for (const badAmount of [0, -1, -500, 12.34, "1000"]) {
        await assertFails(
          setDoc(doc(memberDb, "moves", MOVE_A, "expenses", newUuid()), {
            ...validExpensePayload(MEMBER_UID, "cat-miscellaneous"),
            amountMinor: badAmount,
          }),
        );
      }
    });

    it("R-EXP-02: date not a real YYYY-MM-DD -> denied", async () => {
      const memberDb = dbFor(MEMBER_UID);
      for (const badDate of ["2027-02-29", "2027-02-30", "2027-04-31", "2027-13-01", "2027-00-10", "03-15-2027", "2027/03/15", ""]) {
        await assertFails(
          setDoc(doc(memberDb, "moves", MOVE_A, "expenses", newUuid()), {
            ...validExpensePayload(MEMBER_UID, "cat-miscellaneous"),
            date: badDate,
          }),
        );
      }
    });

    it("R-CAT-01: plannedMinor < 0 -> denied", async () => {
      const memberDb = dbFor(MEMBER_UID);
      await assertFails(
        setDoc(doc(memberDb, "moves", MOVE_A, "categories", newUuid()), {
          ...validCategoryPayload(MEMBER_UID),
          plannedMinor: -1,
        }),
      );
      await assertFails(
        setDoc(doc(memberDb, "moves", MOVE_A, "categories", newUuid()), {
          ...validCategoryPayload(MEMBER_UID),
          plannedMinor: 99.5,
        }),
      );
    });

    it("R-PPL-01: color not one of the 8 palette keys; initials longer than 3 -> denied", async () => {
      const memberDb = dbFor(MEMBER_UID);
      for (const badColor of ["#FF5722", "YELLOW", "blue", "UNKNOWN"]) {
        await assertFails(
          setDoc(doc(memberDb, "moves", MOVE_A, "people", newUuid()), {
            ...validPersonPayload(MEMBER_UID),
            color: badColor,
          }),
        );
      }
      await assertFails(
        setDoc(doc(memberDb, "moves", MOVE_A, "people", newUuid()), {
          ...validPersonPayload(MEMBER_UID),
          initials: "ABCD",
        }),
      );
      await assertFails(
        setDoc(doc(memberDb, "moves", MOVE_A, "people", newUuid()), {
          ...validPersonPayload(MEMBER_UID),
          initials: "",
        }),
      );
    });

    it("R-HELPER-01: helper denied budget (categories/expenses), roster, move updates, and create/delete on boxes/tasks/people/spaces", async () => {
      const memberDb = dbFor(MEMBER_UID);
      const helperDb = dbFor(HELPER_UID);
      const catId = newUuid();
      const expId = newUuid();
      const boxId = newUuid();

      await assertSucceeds(setDoc(doc(memberDb, "moves", MOVE_A, "categories", catId), validCategoryPayload(MEMBER_UID)));
      await assertSucceeds(setDoc(doc(memberDb, "moves", MOVE_A, "expenses", expId), validExpensePayload(MEMBER_UID, catId)));
      await assertSucceeds(setDoc(doc(memberDb, "moves", MOVE_A, "boxes", boxId), validBoxPayload(MEMBER_UID)));

      // Member reads roster; Helper denied roster and budget
      await assertSucceeds(getDocs(collection(memberDb, "moves", MOVE_A, "roster")));
      await assertFails(getDocs(collection(helperDb, "moves", MOVE_A, "roster")));
      await assertFails(getDocs(collection(helperDb, "moves", MOVE_A, "categories")));
      await assertFails(getDocs(collection(helperDb, "moves", MOVE_A, "expenses")));
      await assertFails(getDoc(doc(helperDb, "moves", MOVE_A, "categories", catId)));
      await assertFails(getDoc(doc(helperDb, "moves", MOVE_A, "expenses", expId)));

      // Helper denied move update and collection creates/deletes
      await assertFails(
        updateDoc(doc(helperDb, "moves", MOVE_A), {
          name: "Helper Rename",
          updatedAt: serverTimestamp(),
          updatedBy: HELPER_UID,
        }),
      );
      await assertFails(setDoc(doc(helperDb, "moves", MOVE_A, "boxes", newUuid()), validBoxPayload(HELPER_UID)));
      await assertFails(deleteDoc(doc(helperDb, "moves", MOVE_A, "boxes", boxId)));
      await assertFails(setDoc(doc(helperDb, "moves", MOVE_A, "tasks", newUuid()), validTaskPayload(HELPER_UID)));
      await assertFails(setDoc(doc(helperDb, "moves", MOVE_A, "people", newUuid()), validPersonPayload(HELPER_UID)));
      await assertFails(setDoc(doc(helperDb, "moves", MOVE_A, "spaces", newUuid()), validSpacePayload(HELPER_UID)));
    });

    it("R-HELPER-02 & R-HELPER-03 & R-ACT-04 & R-USER-01: helper can scan/advance box status and update assigned tasks only; member logs move-date changes; user initials validated", async () => {
      const memberDb = dbFor(MEMBER_UID);
      const helperDb = dbFor(HELPER_UID);

      const packedBoxId = newUuid();
      const preparedBoxId = newUuid();
      const assignedTaskId = newUuid();
      const unassignedTaskId = newUuid();

      await assertSucceeds(setDoc(doc(memberDb, "moves", MOVE_A, "boxes", packedBoxId), validBoxPayload(MEMBER_UID)));
      await assertSucceeds(
        setDoc(doc(memberDb, "moves", MOVE_A, "boxes", preparedBoxId), {
          ...validBoxPayload(MEMBER_UID),
          shortCode: "JK-02",
          name: "",
          status: "PREPARED",
        }),
      );
      await assertSucceeds(
        setDoc(doc(memberDb, "moves", MOVE_A, "tasks", assignedTaskId), {
          ...validTaskPayload(MEMBER_UID),
          assignedPersonId: HELPER_PERSON_ID,
        }),
      );
      await assertSucceeds(setDoc(doc(memberDb, "moves", MOVE_A, "tasks", unassignedTaskId), validTaskPayload(MEMBER_UID)));

      // Helper advances box status and appends BOX_STATUS activity
      await assertSucceeds(
        updateDoc(doc(helperDb, "moves", MOVE_A, "boxes", packedBoxId), {
          status: "LOADED",
          updatedAt: serverTimestamp(),
          updatedBy: HELPER_UID,
        }),
      );
      await assertSucceeds(
        setDoc(doc(helperDb, "moves", MOVE_A, "activity", newUuid()), validActivityPayload(HELPER_UID, packedBoxId)),
      );
      // Helper advances unnamed PREPARED -> PACKED with a name
      await assertSucceeds(
        updateDoc(doc(helperDb, "moves", MOVE_A, "boxes", preparedBoxId), {
          name: "Linen Closet",
          status: "PACKED",
          updatedAt: serverTimestamp(),
          updatedBy: HELPER_UID,
        }),
      );
      // Helper denied modifying box notes or items
      await assertFails(
        updateDoc(doc(helperDb, "moves", MOVE_A, "boxes", packedBoxId), {
          notes: "Tampered",
          updatedAt: serverTimestamp(),
          updatedBy: HELPER_UID,
        }),
      );

      // Helper updates assigned task status/doneAt, denied on unassigned task or title change
      await assertSucceeds(
        updateDoc(doc(helperDb, "moves", MOVE_A, "tasks", assignedTaskId), {
          status: "DONE",
          doneAt: serverTimestamp(),
          updatedAt: serverTimestamp(),
          updatedBy: HELPER_UID,
        }),
      );
      await assertFails(
        updateDoc(doc(helperDb, "moves", MOVE_A, "tasks", assignedTaskId), {
          title: "Retitled by helper",
          updatedAt: serverTimestamp(),
          updatedBy: HELPER_UID,
        }),
      );
      await assertFails(
        updateDoc(doc(helperDb, "moves", MOVE_A, "tasks", unassignedTaskId), {
          status: "DONE",
          doneAt: serverTimestamp(),
          updatedAt: serverTimestamp(),
          updatedBy: HELPER_UID,
        }),
      );

      // Move-date activity: allowed for Member, denied for Helper
      const moveDateActPayload = (uid: string) => ({
        kind: "MOVE_DATE_CHANGED",
        previousMoveDate: "2027-03-15",
        newMoveDate: "2027-04-01",
        at: serverTimestamp(),
        by: uid,
        ...clientProvenance(uid),
      });
      await assertSucceeds(setDoc(doc(memberDb, "moves", MOVE_A, "activity", newUuid()), moveDateActPayload(MEMBER_UID)));
      await assertFails(setDoc(doc(helperDb, "moves", MOVE_A, "activity", newUuid()), moveDateActPayload(HELPER_UID)));

      // User initials validation
      await assertSucceeds(updateDoc(doc(memberDb, "users", MEMBER_UID), { initials: "SM" }));
      await assertFails(updateDoc(doc(memberDb, "users", MEMBER_UID), { initials: "sm" }));
      await assertFails(updateDoc(doc(memberDb, "users", MEMBER_UID), { initials: "ABCD" }));
    });
  });
});
