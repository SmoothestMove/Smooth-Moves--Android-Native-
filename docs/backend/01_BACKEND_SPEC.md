# 01 — Backend specification (Firebase)

Audience: an AI coding agent that builds the **backend only**, from nothing, without touching the Android app. Read first: `../shared/00_PRODUCT_BRIEF.md`, `../shared/01_DATA_CONTRACT.md` (the contract), `../shared/02_DECISIONS.md`, `../shared/03_GUARDRAILS.md`, `../GLOSSARY.md`. This file says what to build; `02_RULES_AND_TESTS.md` says how it is proven. Nothing here was run when it was written; details that depend on current Firebase behaviour are marked **[verify]** — check the current Firebase documentation before relying on them.

## 1. Goals

1. A **move** is private to its members. Only members can read or write its data.
2. **Membership, join codes and account deletion** are handled by trusted server code, never by the client.
3. Everyday data (boxes, tasks, expenses…) is read and written by the app **directly through Firestore**, guarded by security rules, so the app works offline with Firestore's cache.
4. Three environments exist (local emulators, staging, production) and cannot be confused.
5. Everything is covered by automated emulator tests that run in CI.

Non-goals (v1): a REST API, Cloud Storage, notifications, receipts, reminders, analytics.

## 2. What to create (in a new top-level folder `backend/`)

```
backend/
  README.md                       setup, commands, owner actions, rollback
  firebase.json                   emulators, hosting, functions, rules paths
  .firebaserc                     aliases: staging, prod (no secrets)
  firestore.rules
  firestore.indexes.json
  functions/
    package.json  tsconfig.json  .eslintrc  (lockfile committed)
    src/index.ts                  exports every function
    src/moves.ts                  createMove, joinMove, rotateJoinCode, removeMember, leaveMove, deleteMove
    src/account.ts                updateDisplayName, deleteAccount
    src/codes.ts                  code generation and normalisation (pure)
    src/seed.ts                   builds the seed documents from the template (pure)
    src/limits.ts                 throttling helpers
    templates/planner.v1.json     COPY of ../shared/planner-template.v1.json
    test/                         unit tests + emulator integration tests
    test/vectors.json             COPY of ../shared/test-vectors.json
  rules-tests/                    Firestore rules tests
  hosting/delete-account/         static account-deletion page
```

**Dependency budget (G29):** `firebase-admin`, `firebase-functions` (2nd generation, callable), TypeScript, a test runner, `@firebase/rules-unit-testing`, `firebase-tools` (dev), ESLint. Nothing else without a one-sentence justification. Use the current Node LTS that Cloud Functions supports **[verify]**; pin versions; commit the lockfile.

## 3. Environments and Firebase projects

| Env | Project | Notes |
|---|---|---|
| Local | the emulator suite, project id `demo-smoothmoves` | All tests run here; no cloud project is contacted. |
| Staging | `smooth-moves-staging` (exists) or a new project | May contain old test data in unrelated shapes; ignore it, never migrate it. |
| Production | a new project the owner creates (D24) | Region per D19. |

`.firebaserc` defines `staging` and `prod`. Deploys are explicit (`firebase deploy --project staging`). CI deploys staging only; production is a manual step by the owner. The same commit's rules/functions go to both.

Per project enable: Authentication (Email/Password and Google), Firestore (Native mode), Cloud Functions (needs the paid plan **[verify]**), Hosting, App Check (Play Integrity provider, D18). The Android app registration for each variant needs the right package name and the SHA-1/SHA-256 fingerprints of the **debug key, upload key and Play app-signing key**; this is what makes Google sign-in work. The owner supplies the resulting `google-services.json` to the front-end agent. Never commit service-account keys.

## 4. Authentication
Providers: Email/Password and Google. No anonymous sign-in, no custom claims. Authorization is data-driven (the `members` document). Email verification: D20. `deleteAccount` requires a **recent sign-in** (`auth_time` within the last 5 minutes); other functions do not.

## 5. Data model
Exactly `../shared/01_DATA_CONTRACT.md`. Backend additions: `rateLimits/{uid}` = `{ failedJoins: [timestamps] }` (functions only). Seed data comes from `../shared/planner-template.v1.json` (80 tasks, 6 categories, 6 spaces).

## 6. Callable functions
All require an authenticated caller. Validate every input (type, length, pattern, enum). Errors are `HttpsError` with one of: `unauthenticated`, `invalid-argument`, `permission-denied`, `not-found`, `failed-precondition`, `resource-exhausted`, `already-exists`. Messages are safe to show and reveal nothing about other moves. Log ids and codes of errors only, never names or free text. Functions are idempotent where possible. Set the function region to the project region (D19).

### 6.1 `createMove({ name, moveDate?, creatorInitials?, roster? }) → { moveId, joinCode, memberCode, helperCode }`
1. Validate `name` (1–80), `moveDate` (`YYYY-MM-DD` that is a real date, or omitted), optional `creatorInitials` (`^[A-Z]{1,3}$`), and optional `roster` array (`≤ 9` entries of `{ name, initials, color }` with unique uppercase initials).
2. A user may own at most 5 moves (`resource-exhausted`).
3. Generate `moveId` (UUID v4) and two distinct 10-char join codes: `memberCode` (`MEMBER_ROSTER`) and `helperCode` (`HELPER`).
4. In **one batch**: `moves/{moveId}`, `members/{uid}` (`OWNER`, `displayName`, `initials`, `linkedPersonId`), `people/{ownerPersonId}` (`roleKind: 'MEMBER'`), each roster entry's `roster/{rosterId}` + `people/{personId}` (`roleKind: 'MEMBER'`), `users/{uid}/moveRefs/{moveId}`, both `joinCodes/{code}` docs (expire in 30 days), `private/join`, the 80 seed tasks (§8), the 6 default categories and the 6 starter spaces with unique `icon` keys (§8).
5. Return `{ moveId, joinCode: helperCode, memberCode, helperCode }`.

### 6.1b `inspectJoinCode({ code }) → { moveId, moveName, codeType, unclaimedRoster, takenMemberInitials }`
Validates and throttles `code` identically to `joinMove`. For `MEMBER_ROSTER` codes, returns the list of unclaimed `roster/{rosterId}` entries (`{ rosterId, name, initials, color }`) and `takenMemberInitials` (uppercase initials already used by active full Members or unclaimed Roster slots) so the joining co-manager can confirm which Member they are or join as a new Member.

### 6.2 `joinMove({ code, rosterId?, joinAsNewMember?, memberName?, memberInitials? }) → { moveId, role }`
1. Normalise `code` (§7). If malformed return `invalid-argument` without counting an attempt.
2. Throttle: if `rateLimits/{uid}` shows ≥ 10 failed attempts within the last hour → `resource-exhausted`.
3. Look up `joinCodes/{code}`. If missing, revoked, or expired: record a failed attempt and return **one generic** `not-found` ("That code is not valid or has expired").
4. Transactionally: if the caller is already a participant, succeed (idempotent); if `memberCount ≥ 10` → `failed-precondition`; if `codeType == 'MEMBER_ROSTER'`, either claim the specified unclaimed `roster/{rosterId}` slot and link its `people/{personId}`, OR (when `joinAsNewMember == true`) create a new `MEMBER` `people/{personId}` with unique uppercase `memberInitials` and `memberName`, and create `members/{uid}` + `moveRefs/{moveId}` with `role = 'MEMBER'`; if `codeType == 'HELPER'`, create/link a Helper `people/{personId}` (`roleKind: 'HELPER'`) and create `members/{uid}` + `moveRefs/{moveId}` with `role = 'HELPER'`.

### 6.3 `rotateJoinCode({ moveId, codeType? }) → { joinCode, codeType }` (owner only)
Mark the active code for `codeType` (`HELPER` default or `MEMBER_ROSTER`) revoked, create a new one, and update `private/join` while leaving the other code type untouched.

### 6.3b `manageRosterSlot({ moveId, action, rosterId?, name?, initials?, color? })` (owner only)
Add, update, or remove an unclaimed Member Roster slot (and create/update/archive its paired `people/{personId}`). Enforces unique `initials` across all Members and Roster slots in the move.

### 6.4 `removeMember({ moveId, uid })` (owner only)
Cannot remove the owner. Delete `members/{uid}` and `users/{uid}/moveRefs/{moveId}`, decrement `memberCount`, clear any `people.linkedUid` equal to `uid`. Data the member created stays.

### 6.5 `leaveMove({ moveId })` (member)
The same clean-up as 6.4 for the caller. The **owner cannot leave** (`failed-precondition`: delete the move or remove the others first).

### 6.6 `deleteMove({ moveId })` (owner only)
Recursively delete the move and all its subcollections, every `joinCodes` document for it, and every member's `moveRefs` entry. Use the Admin SDK's recursive delete **[verify]**; make it safe to call again if interrupted.

### 6.7 `updateDisplayName({ name, initials? })`
Validate `name` (1–60) and optional `initials` (`^[A-Z]{1,3}$`); update `users/{uid}` and the caller's `displayName` (and non-conflicting `initials`) in every move they belong to.

### 6.8 `deleteAccount() → {}` (requires a sign-in within 5 minutes, else `failed-precondition` "reauthenticate")
Implements D14 and the store requirement for account deletion:
1. For each of the user's moves: a `MEMBER` leaves (6.5); an `OWNER` with other members hands ownership to the **earliest-joined** member (update both `members` docs, `moves.ownerUid`, and the `moveRefs`) and then leaves; an `OWNER` who is alone deletes the move (6.6).
2. Delete `users/{uid}` (and subcollections) and `rateLimits/{uid}`.
3. Delete the Auth user **last**.
Data the user created in moves that continue stays, attributed to a uid the app shows as "Former member". Say so in the privacy policy.

## 7. Codes (`codes.ts`, pure, unit-tested against `test/vectors.json`)
Alphabet `0123456789ABCDEFGHJKMNPQRSTVWXYZ`. Generate with Node `crypto` (never `Math.random`); sample uniformly (rejection sampling or masking). `generateJoinCode()` → 10 characters; `formatJoinCode` → `XXXXX-XXXXX`; `normaliseCode(input, length)` → uppercase, remove spaces and hyphens, `O→0`, `I→1`, `L→1`, return `null` unless exactly `length` alphabet characters. The vectors in `test-vectors.json` (`normalise`) must pass.

## 8. Seeding (`seed.ts`, pure)
`buildSeed(template, moveDate?) → documents`. Task document: `id = "tpl-" + key`, `phaseId`, `title`, `description`, `priority`, `status: "TODO"`, `dueOffsetDays`, `dueSource: dueOffsetDays == null ? "NONE" : "TEMPLATE"`, `dueDate` = `computeDueDate(moveDate, dueOffsetDays)` when both exist else `null`, `subtasks` (each `{ id: uuidv5-or-stable-hash(taskKey+index), title, done: false }`; stable ids keep seeding idempotent), `templateKey`, provenance (`createdBy` = the creator). Category documents from `defaultCategories` (id `cat-<systemKey>`) and space documents from `defaultSpaces` (id `spc-<systemKey>`). Do **not** copy the `origin` field into Firestore. Tests: seeding twice yields identical ids; `dueDate` matches the date vectors; counts are 80 tasks, 6 categories and 6 spaces.

## 9. Security hardening checklist
1. Rules per `02_RULES_AND_TESTS.md`: default deny, membership-based, schema-validated, immutable fields.
2. App Check with Play Integrity: monitor first, then enforce for Firestore and Functions (D18) **[verify enforcement options]**.
3. Least privilege: default service account unless narrower is needed; no wildcard IAM.
4. Abuse limits: join throttling (6.2), per-user move cap (6.1), size/array bounds in rules.
5. API keys: restrict the Android API key to the app package and fingerprints in the Google Cloud console (owner action).
6. Logging: no names, codes or free text.
7. Billing: owner sets a budget and alert on each project.

## 10. Account-deletion web page (`hosting/delete-account/`)
Plain HTML + the Firebase Web SDK. The user signs in (email or Google), reads exactly what will be deleted (D14 wording), types `DELETE`, and the page calls `deleteAccount`; it shows success or the "sign in again" message. No tracking, no third-party scripts besides the Firebase SDK. The owner enters its URL in the Play Console's account-deletion field.

## 11. Definition of done
- `firebase emulators:exec --project demo-smoothmoves "npm --prefix functions test && npm --prefix rules-tests test"` passes from a clean checkout and runs in CI.
- Every test in `02_RULES_AND_TESTS.md` exists and passes; test names carry the ids.
- `firebase deploy --project staging` succeeds, and a smoke script (create move → second user joins → both write a box → third user is denied) passes against staging; report its output.
- `backend/README.md` lists setup commands, the owner actions (region, project creation, fingerprints, App Check, billing alert), and rollback steps.
- No change was made to the contract without a note to the owner.
- Report format: see `../README.md` → "Working in parallel", item 6.
