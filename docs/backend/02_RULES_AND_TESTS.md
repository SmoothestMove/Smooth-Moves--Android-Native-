# 02 — Security rules and test plan

This is the executable definition of "a move is private to its members". Write `backend/firestore.rules` and tests in `backend/rules-tests/` (and function tests in `backend/functions/test/`). **A rule without a test does not exist.** Use the Firebase Emulator Suite and the Firebase rules unit-testing library **[verify package name and current API]**. Background: Firebase warns that `request.auth != null` alone lets any signed-in user in, and that rules are not filters (a query is allowed or denied as a whole).

## 1. Principles
1. **Default deny.** The last match is `allow read, write: if false`.
2. **Membership & role separation is data.** `isParticipant(moveId)` = `moves/{moveId}/members/{uid}` exists. `isFullMember(moveId)` = role is `'OWNER'` or `'MEMBER'`. `isHelper(moveId)` = role is `'HELPER'`. `isMoveOwner(moveId)` = role is `'OWNER'`. Helpers can read move metadata, members, people, spaces, boxes, tasks, and activity, but are **denied all access to `categories` and `expenses`**, cannot create/delete boxes/tasks/people/spaces, can only update `status` on `boxes` (plus `name` when advancing unnamed `PREPARED -> PACKED`) and create `BOX_STATUS` `activity` entries, and can only update `status`/`subtasks`/`doneAt` on `tasks` assigned to their `linkedPersonId`.
3. **The server owns identity.** Clients can never write `members`, `moveRefs`, `joinCodes`, `rateLimits`, `private/*`, or the protected fields of `moves/{moveId}` (`ownerUid`, `memberCount`, `currency`, `templateVersion`, `schemaVersion`).
4. **Validate the shape** on create and update: required fields, types, enum membership, string lengths, array bounds, **no unknown fields**; on create `createdBy == request.auth.uid`, `createdAt == request.time`; on update `createdAt`/`createdBy` unchanged, `updatedBy == request.auth.uid`, `updatedAt == request.time`.
5. **Immutable fields:** `shortCode`, `createdAt`, `createdBy`, `templateKey`, and every field of an `activity` entry.
6. **Activity is append-only:** create allowed; update and delete denied.
7. **Deletes:** members may delete `boxes`, `tasks`, `expenses`, `categories`. They may **not** delete `people`, `spaces` (archive instead), `activity`, `members`, or the move.
8. **Listing:** a member may list any data collection of their move (the app listens to whole collections). Non-members are denied.
9. **Document ids** must match the id pattern for the collection (a UUID, or the fixed seeded ids `tpl-…` / `cat-…` / `spc-…` for tasks / categories / spaces).

Illustrative skeleton only (write, extend and test the real file):

```
rules_version = '2';
service cloud.firestore {
  match /databases/{db}/documents {
    function signedIn() { return request.auth != null; }
    function memberPath(m) { return /databases/$(db)/documents/moves/$(m)/members/$(request.auth.uid); }
    function isMember(m) { return signedIn() && exists(memberPath(m)); }
    function isOwner(m)  { return isMember(m) && get(memberPath(m)).data.role == 'OWNER'; }

    match /users/{uid} {
      allow read, write: if signedIn() && request.auth.uid == uid;      // + field validation
      match /moveRefs/{m} { allow read: if signedIn() && request.auth.uid == uid; allow write: if false; }
    }
    match /joinCodes/{c}  { allow read, write: if false; }
    match /rateLimits/{u} { allow read, write: if false; }
    match /moves/{m} {
      allow read: if isMember(m);
      allow create, delete: if false;                                    // functions only
      allow update: if isMember(m) /* only name, moveDate, budgetTotalMinor change, valid */;
      match /members/{u} { allow read: if isMember(m); allow write: if false; }
      match /private/{d} { allow read: if isOwner(m);  allow write: if false; }
      match /activity/{e} { allow read: if isMember(m); allow create: if isMember(m) /* && valid */; allow update, delete: if false; }
      match /boxes/{b}   { allow read: if isMember(m); allow create, update, delete: if isMember(m) /* && valid; delete allowed */; }
      // tasks, categories, expenses: same as boxes. people, spaces: create/update (archive) but no delete.
    }
    match /{document=**} { allow read, write: if false; }
  }
}
```

## 2. Rules test matrix (each row ≥ 1 test; put the id in the test name)

### 2.1 Access control
| Id | Scenario | Expected |
|---|---|---|
| R-AUTH-01 | Unauthenticated read of anything under `moves/**` or `users/**` | denied |
| R-AUTH-02 | Signed-in non-member reads `moves/{m}` | denied |
| R-AUTH-03 | Non-member lists each data collection | denied |
| R-AUTH-04 | Non-member creates, updates, deletes in each data collection | denied |
| R-AUTH-05 | Member reads the move and lists every data collection | allowed |
| R-AUTH-06 | Member of move A reads or writes move B | denied |
| R-AUTH-07 | A signed-in user reads `moves/default/**` or a guessed id | denied |
| R-AUTH-08 | A removed member (members doc deleted) loses all access immediately | denied |
| R-AUTH-09 | Any user reads or writes `joinCodes/*` or `rateLimits/*` | denied |
| R-AUTH-10 | User reads their own `users/{uid}` and `moveRefs`; reads another user's | own allowed, other denied |
| R-AUTH-11 | Client writes `moveRefs`, `members`, or `private/join` | denied |
| R-AUTH-12 | A member reads `private/join`; the owner reads it | member denied, owner allowed |

### 2.2 The move document
| Id | Scenario | Expected |
|---|---|---|
| R-MOVE-01 | Client creates or deletes `moves/{id}` | denied |
| R-MOVE-02 | Member updates `name`, `moveDate`, `budgetTotalMinor` with valid values | allowed |
| R-MOVE-03 | Member changes `ownerUid`, `memberCount`, `currency`, `schemaVersion`, `templateVersion` | denied |
| R-MOVE-04 | Invalid `moveDate` (not a real date), negative budget, name > 80 chars | denied |

### 2.3 Data collections (`people`, `spaces`, `boxes`, `tasks`, `categories`, `expenses`)
| Id | Scenario | Expected |
|---|---|---|
| R-DATA-01 | Member creates a valid document with `createdBy == uid` and `createdAt == request.time` | allowed |
| R-DATA-02 | Create with someone else's `createdBy`, or a client-supplied past `createdAt` | denied |
| R-DATA-03 | Update only changed fields with `updatedBy == uid`, `updatedAt == request.time` | allowed |
| R-DATA-04 | Update changing `createdAt`/`createdBy`, or a wrong `updatedBy` | denied |
| R-DATA-05 | Unknown enum, wrong type, missing required field, oversized string or array, **unknown extra field** | denied |
| R-DATA-06 | Archive a person/space (`archivedAt` set) and un-archive | allowed |
| R-DATA-07 | Delete a `box`, `task`, `expense`, `category` (member) | allowed |
| R-DATA-08 | Delete a `person` or `space` | denied |
| R-DATA-09 | A batch of 50, and a batch of 500, mixed writes by a member (the date-recompute and seeding shapes) | allowed (no "too many access calls" failure) |
| R-DATA-10 | Document id is not a UUID, or a fixed seeded id (`tpl-…`, `cat-…`, `spc-…`) in the collection where those apply | denied |

### 2.4 Collection-specific
| Id | Scenario | Expected |
|---|---|---|
| R-BOX-01 | Create a box whose `shortCode` does not match `^[A-Z]{1,3}-(0[1-9]|[1-9][0-9]{1,3})$` | denied |
| R-BOX-02 | Update `shortCode` | denied |
| R-BOX-03 | `status` outside the six values (`IN_TRANSIT`, `Packed`, `UNKNOWN`) | denied |
| R-BOX-04 | `items` with 101 entries, or an entry longer than 120 | denied |
| R-ACT-01 | Member creates an activity entry with `by == uid`, a valid `toStatus` and `source` | allowed |
| R-ACT-02 | Update or delete an activity entry | denied |
| R-ACT-03 | `by` differs from the caller | denied |
| R-TASK-01 | `status` outside `TODO`/`IN_PROGRESS`/`DONE` (e.g. `COMPLETED`, `todo`) | denied |
| R-TASK-02 | `dueSource == TEMPLATE` with `dueOffsetDays == null` | denied |
| R-TASK-03 | `subtasks` > 50, or a subtask title > 120 | denied |
| R-TASK-04 | Extra fields (e.g. `effort`, `labels`, `attachments`) | denied |
| R-TASK-05 | `phaseId` not one of the 11 phase ids | denied |
| R-EXP-01 | `amountMinor` ≤ 0, non-integer, or floating point | denied |
| R-EXP-02 | `date` not a real `YYYY-MM-DD` | denied |
| R-CAT-01 | `plannedMinor` < 0 | denied |
| R-PPL-01 | `color` not one of the 8 palette keys; `initials` longer than 3 | denied |

## 3. Function tests (emulator integration + unit)

| Id | Scenario | Expected |
|---|---|---|
| F-CREATE-01 | `createMove` valid | move, owner member, moveRef, join code, 80 tasks, 6 categories, 6 spaces exist; `memberCount == 1` |
| F-CREATE-02 | Called twice with equal input | two distinct moves; the caller is capped at 5 owned moves |
| F-CREATE-03 | `moveDate` given / omitted | `dueDate = moveDate + offset` for dated tasks / `null` |
| F-CREATE-04 | Tasks with `dueOffsetDays: null` | `dueSource NONE`, no `dueDate` |
| F-JOIN-01 | Valid code | caller becomes `MEMBER`; `memberCount + 1`; moveRef created |
| F-JOIN-02 | Same user joins twice | idempotent success; count unchanged |
| F-JOIN-03 | Expired, revoked, unknown codes | the identical generic `not-found` message |
| F-JOIN-04 | 11th failed attempt within an hour | `resource-exhausted` |
| F-JOIN-05 | Move already at 10 members | `failed-precondition` |
| F-JOIN-06 | Code typed lowercase, with spaces, hyphens, or `O` for `0` | accepted |
| F-ROT-01 | `rotateJoinCode` by the owner | old code rejected; new accepted; `private/join` updated |
| F-ROT-02 | By a member | `permission-denied` |
| F-REM-01 | Owner removes a member | the member loses access; owner cannot remove themself |
| F-REM-02 | A member calls `removeMember` | `permission-denied` |
| F-LEAVE-01 | Member leaves; the owner tries to leave | member ok; owner `failed-precondition` |
| F-DEL-01 | `deleteMove` by the owner | all documents, join codes, moveRefs gone; calling again is a safe no-op |
| F-DEL-02 | `deleteMove` by a member | `permission-denied` |
| F-ACC-01 | `deleteAccount` with a stale sign-in | `failed-precondition` (re-authenticate) |
| F-ACC-02 | Sole owner deletes the account | the move and the Auth user are deleted |
| F-ACC-03 | Owner with other members deletes the account | earliest-joined member becomes `OWNER`; the user is removed |
| F-ACC-04 | Member deletes the account | left all moves; user doc and Auth user deleted; created data remains |
| F-NAME-01 | `updateDisplayName` | `users/{uid}` and every `members/{uid}` copy updated |
| F-SEED-01 | Template validates (unique keys; every `phaseId` exists; priorities valid; offsets integer or null) | pass |
| F-SEED-02 | Seeding twice | identical ids and counts |
| F-CODE-01 | `normaliseCode` / generators against `test/vectors.json`; generated codes use only the alphabet | pass |
| F-UNAUTH-01 | Every callable without authentication | `unauthenticated` |

## 4. Running the tests
`firebase emulators:exec --project demo-smoothmoves "npm --prefix functions test && npm --prefix rules-tests test"` (adapt names). The `demo-` project id guarantees no cloud project is touched. CI runs this on every change under `backend/`; a failing rules test blocks the merge. You may also run Firebase's own rules-analysis tooling and agent skill (see `../AGENT_SKILLS.md`); treat its output as an aid, not an approval.

## 5. Review checklist before deploying rules to a shared project
- Every `allow` has a test proving the opposite case is denied.
- No rule grants data access on `request.auth != null` alone.
- A fresh test user who knows a valid move id and every document id still gets *permission denied*.
- `people`, `spaces`, `activity` cannot be deleted by clients.
- The rules in the repository are the rules deployed to staging (diff the deployed ruleset) before production.
