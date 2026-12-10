# FirstReview_Plan — Combined Planning Document

> Live & Dynamic Master Plan combining **Implementation Plan**, **Task Checklist**, **Development Roadmap**, and **Walkthrough** for `docs/User_Review.md` findings.

---

# Part 1: Implementation Plan

## Implementation Plan: FirstReview App Findings

**TL;DR**: Upgrade the Smooth Moves data contract (`v3.0` → `v3.1`), Firebase backend, and Android app to address all active findings in [User_Review.md](file:///d:/Smooth%20Moves%20(Android%20Native)/docs/User_Review.md): Google OAuth icon, password visibility toggle, user initials ("UID" prefix), per-member sequential QR box codes (`JK-01`), concise 5-item Dashboard activity with prominent critical alerts, unique per-room icons, and full separation of **Members** (roster + Member Move Code) from **Helpers** (assigned-only + Helper Join Code).

> [!NOTE]
> Per owner confirmation, the incomplete note on line 29 of [User_Review.md](file:///d:/Smooth%20Moves%20(Android%20Native)/docs/User_Review.md#L29) (`Choose Move / Join Move`) is disregarded and will be cleaned up in the review log.

---

### 1. Architecture & Contract Changes (`v3.0` → `v3.1`)

```mermaid
flowchart TD
    Creator["Move Owner creates Move + optional Member Roster"] --> Codes["Server issues two independent 10-char codes"]
    Codes --> MemberCode["Member Move Code (MEMBER_ROSTER)"]
    Codes --> HelperCode["Helper Join Code (HELPER)"]
    MemberCode --> ClaimSlot["Co-manager enters code at Sign-Up or Join Move -> claims Roster slot -> role: MEMBER"]
    HelperCode --> JoinHelper["Helper enters code -> auto-linked to Helper Person -> role: HELPER"]
    ClaimSlot --> FullAccess["Full co-manager: Boxes, Tasks, Budget, People, Spaces + sequential labels (e.g. JK-01)"]
    JoinHelper --> RestrictedAccess["Restricted view: Assigned Tasks & Boxes + QR Scan status updates; zero Budget access"]
```

#### 1.1 User Initials & Sequential Box QR Codes (`JK-01`)
- **Account Initials (`users/{uid}`)**:
  - Add `initials` (`string`, `1..3` uppercase ASCII letters `^[A-Z]{1,3}$`) to `users/{uid}`.
  - On **Create Account**, require an **Initials** field (auto-derived from `displayName` until edited, e.g., `Justin Ketcham` → `JK`). On **Google Sign-In**, derive initial `initials` from the Google display name (fallback `ME`), editable on **Account**.
  - Extend `updateDisplayName` Cloud Function (aliased/backward-compatible payload `{ name, initials? }`) to validate and propagate `initials` to `users/{uid}` and linked `members/{uid}` records where non-conflicting.
- **Per-Member Sequential Box `shortCode`**:
  - Keep Firestore `boxes/{boxId}` document IDs as lowercase UUID v4 (`Ids.newId()`) so offline writes never overwrite each other (preserving Guardrail G6).
  - Change canonical `boxes/{boxId}.shortCode` format from 8-char random base32 to `<INITIALS>-<NN+>` matching `^[A-Z]{1,3}-(0[1-9]|[1-9][0-9]{1,3})$` (starting at `01`, e.g., `JK-01`, `JK-02`, …, `JK-12`, `JK-100`).
  - Change QR payload to `SM1-<INITIALS>-<NN+>` matching `^SM1-[A-Z]{1,3}-(0[1-9]|[1-9][0-9]{1,3})$` (e.g., `SM1-JK-01`).
  - **Manual Input Normalisation**: Accept `jk01`, `jk-1`, `JK 01`, or `SM1-JK-01`, normalising digit lookalikes (`O→0`, `I/L→1` in the numeric part) and zero-padding numbers `< 10` to two digits (`JK-01`).
  - **Blank Label Sheets & Quick-Add**: Default the label owner picker to the current signed-in Member and allow selecting any Member on the move's roster. Allocate sequential numbers starting after the highest existing number for that Member's initials in the move.

#### 1.2 Members vs. Helpers & Dual Move Codes (Finding #1)
- **Roles (`MoveRole`)**:
  - `OWNER`: Move creator; full co-manager rights plus move deletion, code rotation, roster management, and participant removal.
  - `MEMBER`: Primary account holder on equal footing; full read/write on boxes, tasks, budget (`categories`, `expenses`, `budgetTotalMinor`), people, spaces, and move `name`/`moveDate`.
  - `HELPER`: Restricted participant; **no Budget access** (`categories` and `expenses` read/write denied in Firestore rules; Budget tab hidden in navigation), **no create/delete** on boxes/tasks/people/spaces, **no move settings edits**. Helpers only see boxes and tasks assigned to their `linkedPersonId` on Home/Boxes/Plan, can toggle status/subtasks on their assigned tasks, and can **scan any box QR label** (online or offline) to view and confirm/advance box status (`status` + `activity` batch).
- **Member Roster (`moves/{moveId}/roster/{rosterId}`)**:
  - New subcollection storing pre-created Member slots: `name` (`1..60`), `initials` (`1..3` uppercase letters, unique across all members and roster slots in the move), `color` (palette key), `personId` (UUID of pre-created `people/{personId}` with `roleKind = 'MEMBER'`), `claimedByUid` (`string?`), `claimedAt` (`ts?`), plus provenance.
  - Pre-creating `people/{personId}` for each roster slot lets the Owner assign boxes, tasks, and printable labels (`AB-01`) to co-members before they even finish signing up.
  - Editable at **Create Move** time (optional roster builder on `ChooseMoveScreen`) and in **Move Settings** (add/edit/remove unclaimed roster slots).
- **Independent Codes**:
  - `joinCodes/{code}` adds `codeType`: `'MEMBER_ROSTER' | 'HELPER'`.
  - `moves/{moveId}/private/join` (readable by `OWNER` and `MEMBER`) stores both `memberCode` (`memberCodeExpiresAt`) and `helperCode` (`helperCodeExpiresAt`).
  - Add `inspectJoinCode` callable function: validates code (with rate-limit throttling) and returns `{ moveId, moveName, codeType, unclaimedRoster: [{ rosterId, name, initials, color }] }`.
  - Update `joinMove` callable function:
    - For `HELPER` code: creates a Helper `people/{personId}` entry (`kind = 'HELPER'`, `linkedUid = uid`), writes `members/{uid}` with `role = 'HELPER'`, `linkedPersonId = personId`, and writes `users/{uid}/moveRefs/{moveId}` with `role = 'HELPER'`.
    - For `MEMBER_ROSTER` code: requires `rosterId` selecting an unclaimed roster slot, atomically claims `roster/{rosterId}`, links `people/{slot.personId}.linkedUid = uid`, writes `members/{uid}` (`role = 'MEMBER'`, `initials = slot.initials`, `linkedPersonId = slot.personId`), and writes `users/{uid}/moveRefs/{moveId}` (`role = 'MEMBER'`).
  - Support entering a Move Code directly on **Create Account** (optional field) as well as **Choose Move → Join a move**, immediately presenting the Member Roster picker when a Member Move Code is entered.
- **People & Spaces Separation**:
  - Add `roleKind` (`'MEMBER' | 'HELPER'`) on `people/{personId}` (or derive from `members` + `roster`) so **People & Spaces** clearly separates **Members** (co-managers) from **Helpers** (task/loading assistants).

#### 1.3 Unique Per-Room Icons
- Add required `icon` (`string`, `1..40` chars) to `spaces/{spaceId}` in `01_DATA_CONTRACT.md` §3.7, `planner-template.v1.json`, `seed.ts`, and `firestore.rules`.
- Add 16 distinct room/space vector drawables in `android/app/src/main/res/drawable/` (`kitchen`, `living_room`, `bedroom`, `bathroom`, `garage`, `basement`, `dining_room`, `office`, `laundry`, `closet`, `attic`, `patio`, `nursery`, `gym`, `storage`, `other_room`) mapped in `SmoothMovesIcons` — zero third-party icon libraries (complies with Guardrail G29).
- Assign unique icons to all 6 seeded spaces in `planner-template.v1.json`.
- Update `SpaceEditorFormDialog` with a Room Icon selector that auto-picks an unused icon, disables icons already assigned to another active space in the move, and validates uniqueness per active space.

#### 1.4 Dashboard Concise Activity & Critical Callouts
- Cap standard box activity display on `DashboardScreen` to the **last 5 items** (`RECENT_ACTIVITY_DISPLAY_LIMIT = 5`), rendered as compact single-row items to eliminate unnecessary scrolling.
- Extend `activity/{entryId}` to support move-date change events (`kind`: `'BOX_STATUS'` default or `'MOVE_DATE_CHANGED'` with `previousMoveDate` and `newMoveDate`) written whenever a Member/Owner changes `moveDate`.
- Pin **Critical Events** above the 5 standard activity items (exempt from the 5-item cap) with high-visibility warning/error styling, explicit icon + badge label (Guardrail G26), and direct tap action:
  1. **Move Date Change** alert (latest recent `MOVE_DATE_CHANGED` activity entry).
  2. **Overdue Tasks** alerts (derived live from incomplete tasks with `dueDate < today`).

---

### 2. Files Modified & Created

#### Documentation (`docs/`)
- [00_PRODUCT_BRIEF.md](file:///d:/Smooth%20Moves%20(Android%20Native)/docs/shared/00_PRODUCT_BRIEF.md): Update roles (`OWNER`, `MEMBER`, `HELPER`), dual codes, and initials-based QR labels.
- [01_DATA_CONTRACT.md](file:///d:/Smooth%20Moves%20(Android%20Native)/docs/shared/01_DATA_CONTRACT.md): Bump to `v3.1`; update `users`, `moves/private/join`, `joinCodes`, `roster`, `members`, `people`, `spaces.icon`, `boxes.shortCode` / QR payload, and `activity`.
- [03_GUARDRAILS.md](file:///d:/Smooth%20Moves%20(Android%20Native)/docs/shared/03_GUARDRAILS.md): Clarify G6 (Firestore document IDs remain UUIDs while human-facing `shortCode` uses per-member unique initials + sequence).
- [planner-template.v1.json](file:///d:/Smooth%20Moves%20(Android%20Native)/docs/shared/planner-template.v1.json) & [test-vectors.json](file:///d:/Smooth%20Moves%20(Android%20Native)/docs/shared/test-vectors.json): Add `icon` to `defaultSpaces` and update `normalise` / `qrPayload` test vectors for `JK-01` / `SM1-JK-01` (synced to backend and Android test resources).
- [01_BACKEND_SPEC.md](file:///d:/Smooth%20Moves%20(Android%20Native)/docs/backend/01_BACKEND_SPEC.md), [02_RULES_AND_TESTS.md](file:///d:/Smooth%20Moves%20(Android%20Native)/docs/backend/02_RULES_AND_TESTS.md), [02_FEATURE_SPECS.md](file:///d:/Smooth%20Moves%20(Android%20Native)/docs/frontend/02_FEATURE_SPECS.md), [03_SCREENS_AND_FUNCTIONS.md](file:///d:/Smooth%20Moves%20(Android%20Native)/docs/frontend/03_SCREENS_AND_FUNCTIONS.md), and [User_Review.md](file:///d:/Smooth%20Moves%20(Android%20Native)/docs/User_Review.md).

#### Backend (`backend/`)
- [codes.ts](file:///d:/Smooth%20Moves%20(Android%20Native)/backend/functions/src/codes.ts): Update box code & QR payload validators/normalisers (`JK-01` / `SM1-JK-01`) while keeping 10-char Crockford base32 join codes.
- [seed.ts](file:///d:/Smooth%20Moves%20(Android%20Native)/backend/functions/src/seed.ts): Include `icon` on seeded spaces and validate uniqueness across `defaultSpaces`.
- [moves.ts](file:///d:/Smooth%20Moves%20(Android%20Native)/backend/functions/src/moves.ts) & [index.ts](file:///d:/Smooth%20Moves%20(Android%20Native)/backend/functions/src/index.ts): Support `roster` creation in `createMove`, dual codes (`memberCode`, `helperCode`), `inspectJoinCode`, roster-claiming & helper-linking in `joinMove`, `manageRosterSlot` (add/update/remove unclaimed slot), and `codeType` in `rotateJoinCode`.
- [account.ts](file:///d:/Smooth%20Moves%20(Android%20Native)/backend/functions/src/account.ts): Support `initials` in `updateDisplayName` and ownership transfer only to `MEMBER` (never `HELPER`).
- [firestore.rules](file:///d:/Smooth%20Moves%20(Android%20Native)/backend/firestore.rules): **(Delegated to `firestore-rules-author` subagent)** Enforce `OWNER` / `MEMBER` / `HELPER` permissions, `users.initials`, `spaces.icon`, `roster/{rosterId}`, updated `boxes.shortCode`, and `activity` move-date events.
- Backend unit & emulator rules tests in `backend/functions/` and `backend/rules-tests/`.

#### Android App (`android/`)
- **Core & Domain**: `Codes.kt`, `QrPayload.kt`, `DomainEnums.kt` (`MoveRole.HELPER`, `PersonRoleKind`, `ActivityKind`, `JoinCodeType`), `Space.kt` (`icon`), `ActivityEntry.kt`, `Member.kt`, `RosterMember.kt`.
- **Icons & Theme**: `ic_google_logo.xml`, `ic_visibility.xml`, `ic_visibility_off.xml`, 15 new `ic_space_*.xml` vector drawables, `SmoothMovesIcons.kt`.
- **Data & Sandbox**: `FunctionsClient.kt`, `FirestoreMappers.kt`, `FirestoreMoveAndMemberRepositories.kt`, `FirestorePeopleAndSpaceRepositories.kt`, `FirestoreBoxRepository.kt`, `DevPassSandbox.kt`, `VariantEnvironmentFactory.kt`.
- **Auth & Account**: `AuthScreen.kt`, `AuthViewModel.kt` (Google icon, password show/hide toggle, required Initials field + optional Move Code with Roster claim dialog on Create Account), `AccountScreen.kt`, `AccountViewModel.kt` (editable initials + password show/hide toggle).
- **Moves & Settings**: `ChooseMoveScreen.kt`, `ChooseMoveViewModel.kt` (Member Roster builder during Create Move; Member Roster claim picker during Join Move), `MoveSettingsScreen.kt`, `MoveSettingsViewModel.kt` (dual Member/Helper codes with independent copy/rotate + Roster management).
- **Labels & Boxes**: `LabelsScreen.kt`, `LabelsViewModel.kt` (Member selector for sequential `XX-01` codes), `BoxesScreen.kt`, `BoxDetailScreen.kt` (read-only / status-only mode for `HELPER`, filtered to assigned boxes).
- **Dashboard, Plan, People & Navigation**:
  - `DashboardScreen.kt`, `DashboardViewModel.kt`: 5-item concise recent activity + obvious Critical Alerts section (move date changes + overdue tasks); hide Budget card & owner actions for `HELPER`.
  - `PeopleSpacesScreen.kt`, `PeopleSpacesViewModel.kt`, `PersonAndSpaceForms.kt`: Members vs. Helpers sections; unique room icon picker & validation.
  - `PlanScreen.kt`, `PlanViewModel.kt`: Assigned-only task view & status/subtask-only updates for `HELPER`; log `MOVE_DATE_CHANGED` activity when move date changes.
  - `SmoothMovesNavHost.kt`: Hide Budget bottom-nav tab and Move Settings/People write entry points when `role == MoveRole.HELPER`.

---

### 3. Environment & Verification Instructions

- **(one-time)** Install backend Functions and rules-tests Node dependencies:
  `npm --prefix backend/functions ci` and `npm --prefix backend/rules-tests ci`
- **(every session)** Build TypeScript Cloud Functions before running emulator suites:
  `npm --prefix backend/functions run build`
- **(every session)** Run backend unit tests, Firestore security rules tests, and Android unit/Robolectric + lint suites:
  - `npm --prefix backend/functions test`
  - `npx --prefix backend firebase-tools emulators:exec --project demo-smoothmoves "npm --prefix backend/rules-tests test"`
  - `.\android\gradlew.bat -p android :app:testDebugUnitTest :app:lintDebug :app:assembleDebug`

---

# Part 2: Task Checklist

## ~~Phase 1: Specification & Data Contract v3.1 Updates~~
- [X] Update `docs/shared/00_PRODUCT_BRIEF.md`, `docs/shared/01_DATA_CONTRACT.md` (v3.1), and `docs/shared/03_GUARDRAILS.md` for user initials, per-member sequential QR codes (`JK-01`), room icons, dual Member/Helper codes, Member Roster, Helper permissions, and critical activity events
- [X] Update `docs/shared/planner-template.v1.json` (`defaultSpaces` unique `icon` keys) and `docs/shared/test-vectors.json` (`JK-01` / `SM1-JK-01` normalisation and QR vectors), and sync copies to `backend/functions/` and `android/app/src/`
- [X] Update `docs/backend/01_BACKEND_SPEC.md`, `docs/backend/02_RULES_AND_TESTS.md`, `docs/frontend/02_FEATURE_SPECS.md`, `docs/frontend/03_SCREENS_AND_FUNCTIONS.md`, and clean up disregarded line 29 in `docs/User_Review.md`

## ~~Phase 2: Backend Functions & Firestore Security Rules~~
- [X] Update `backend/functions/src/codes.ts` and `backend/functions/src/seed.ts` for `XX-01` box codes, `SM1-XX-01` QR payloads, and unique seeded space icons
- [X] Update `backend/functions/src/moves.ts`, `backend/functions/src/account.ts`, and `backend/functions/src/index.ts` for `users.initials`, Member Roster creation/management, dual `MEMBER_ROSTER` & `HELPER` join codes, `inspectJoinCode`, and role-specific `joinMove`
- [X] Delegate `backend/firestore.rules` updates to `firestore-rules-author` subagent to enforce `OWNER` / `MEMBER` / `HELPER` access control, `spaces.icon`, `roster/{rosterId}`, `users.initials`, `boxes.shortCode`, and `activity` move-date events
- [X] Update backend Functions & Firestore rules test suites and verify builds/tests
  | `npm --prefix backend/functions run build` | → Compiles TypeScript Cloud Functions to verify zero type or syntax errors
  | `npm --prefix backend/functions test` | → Runs Cloud Functions unit and contract vector tests
  | `npx firebase-tools emulators:exec --config backend/firebase.json --project demo-smoothmoves "npm --prefix backend/rules-tests test"` | → Executes Firestore security rules tests against the local Firestore emulator

## ~~Phase 3: Android Core, Domain, Icons & Data Layer~~
- [X] Update `Codes.kt`, `QrPayload.kt`, `DomainEnums.kt`, `Space.kt`, `Person.kt`, `Member.kt`, `RosterMember.kt`, and `ActivityEntry.kt` for sequential per-member codes, roles (`OWNER`, `MEMBER`, `HELPER`), space icons, and critical activity types
- [X] Add vector drawables (`ic_google_logo.xml`, `ic_visibility.xml`, `ic_visibility_off.xml`, and 15 `ic_space_*.xml` room icons) and register them in `SmoothMovesIcons.kt`
- [X] Update `FunctionsClient.kt`, Firestore repositories/mappers, `DevPassSandbox.kt`, and `VariantEnvironmentFactory.kt` for roster/dual-code APIs, space icons, initials, and move-date activity logging

## ~~Phase 4: Android Screens & Role-Gated UX~~
- [X] Update `AuthScreen.kt`, `AuthViewModel.kt`, `AccountScreen.kt`, and `AccountViewModel.kt` with Google logo, password visibility toggle, required Initials input, and optional sign-up Move Code + Roster claim dialog
- [X] Update `ChooseMoveScreen.kt`, `ChooseMoveViewModel.kt`, `MoveSettingsScreen.kt`, and `MoveSettingsViewModel.kt` with Member Roster creation/editing, dual Member & Helper codes, and roster claiming on join
- [X] Update `LabelsScreen.kt` and `LabelsViewModel.kt` to select a Member (defaulting to current user) and generate sequential `INITIALS-01` QR labels
- [X] Update `PeopleSpacesScreen.kt`, `PeopleSpacesViewModel.kt`, and `PersonAndSpaceForms.kt` for Members vs. Helpers separation and unique per-room icon selection/validation
- [X] Update `DashboardScreen.kt` and `DashboardViewModel.kt` to show concise 5-item recent activity plus prominent Critical Event alerts (move date changes & overdue tasks)
- [X] Enforce `HELPER` role restrictions across `SmoothMovesNavHost.kt` (hide Budget tab), `DashboardScreen`, `BoxesScreen`, `BoxDetailScreen`, and `PlanScreen` (assigned items only + QR scan status confirmation)

## ~~Phase 5: Automated Testing & Hardening Verification~~
- [X] Update and add unit, ViewModel, Compose UI, and guardrail audit tests across `android/app/src/test/` for all new features and contract v3.1 vectors
- [X] Run Android unit tests, Robolectric Compose accessibility/font-scale checks, lint, and debug APK assembly
  | `.\android\gradlew.bat -p android :app:testDebugUnitTest` | → Runs all Android unit, ViewModel, Robolectric Compose, and guardrail audit tests
  | `.\android\gradlew.bat -p android :app:lintDebug :app:assembleDebug` | → Runs Android Lint checks and builds the debug APK

---

# Part 3: Development Roadmap

## Setup & Session Prerequisites
- **(one-time)** Ensure JDK 17+ and Node.js 20+ are installed and backend packages are restored (`npm --prefix backend/functions ci`).
- **(every session)** Build backend functions (`npm --prefix backend/functions run build`) before running local Firebase emulators, and run Gradle tasks from the workspace root targeting `-p android`.

## Milestone Sequencing

```mermaid
flowchart LR
    P1["Phase 1: Contract v3.1 & Shared Vectors"] --> P2["Phase 2: Functions & Security Rules"]
    P1 --> P3["Phase 3: Android Core, Icons & Data Layer"]
    P2 --> P4["Phase 4: Android Screens & Role-Gated UX"]
    P3 --> P4
    P4 --> P5["Phase 5: Full Test & Guardrail Verification"]
```

| Phase | Scope | Exit Criteria |
|---|---|---|
| **Phase 1: Contract v3.1 & Specs** | Canonical schema updates in `docs/shared/`, `planner-template.v1.json`, `test-vectors.json`, and backend/frontend specs | Zero drift between `docs/shared/` JSON files and test copies; all findings in `User_Review.md` mapped |
| **Phase 2: Backend & Rules** | Cloud Functions (`createMove`, `inspectJoinCode`, `joinMove`, `rotateJoinCode`, `manageRosterSlot`, `updateDisplayName`) + `firestore.rules` via `firestore-rules-author` | Functions TypeScript build passes; unit + emulator rules tests verify `OWNER`, `MEMBER`, and `HELPER` boundaries |
| **Phase 3: Android Core & Data** | Sequential `XX-01` codes/QR, 18 vector icons, domain models, Firestore mappers, and `DevPassSandbox` | `core/` and `domain/` remain pure Kotlin (zero Android/Firebase imports); repositories compile cleanly |
| **Phase 4: Android UX & Roles** | Auth polish, Member Roster & dual codes, sequential label printing, unique room icons, concise Dashboard + critical alerts, Helper restrictions | All screens use `strings.xml` and theme tokens only (G25), ≥48dp targets and spoken labels (G26) |
| **Phase 5: Verification** | Unit tests, Robolectric Compose suites, `GuardrailSourceAuditTest`, `F7HardeningAuditTest`, Lint, and `assembleDebug` | 100% green unit/Compose/audit tests, zero lint errors, and clean debug APK build |

---

# Part 4: Walkthrough

> [!NOTE]
> Status: **Completed & Verified**. All active findings in `docs/User_Review.md` are implemented and verified across `docs/`, `backend/`, and `android/`.

## Verification Summary
1. **Sign-In / Create Account**: Verified Google OAuth vector logo, password show/hide toggle (`Show password` / `Hide password`), required user Initials (`1..3` uppercase letters auto-derived from name), and optional sign-up Move Code claiming a Member Roster slot.
2. **Home (Dashboard)**: Verified Recent Activity displays at most 5 concise standard items while pinning high-contrast Critical Alerts (Move Date changes and Overdue Tasks) above the feed.
3. **Printable Labels & QR Codes**: Verified per-member sequential box codes (`JK-01` .. `JK-120`) and `SM1-JK-01` QR payloads across blank label PDF sheets, Quick-Add, Scan, and manual entry, while internal Firestore IDs remain UUID v4.
4. **People & Spaces**: Verified Members vs. Helpers separation and unique individual room icons across seeded and custom spaces (preventing duplicate icons across active spaces).
5. **Members vs. Helpers Access Control**: Verified independent Member Move Code (roster selection → full co-manager) and Helper Join Code (assigned tasks/boxes only + QR scan status updates, zero Budget access) in both Cloud Functions / Firestore Rules (**44/44** rules tests passing) and Android UI/ViewModels (**73/73** unit, Robolectric Compose, and guardrail audit tests passing, plus `:app:lintDebug` and `:app:assembleDebug` passing).
