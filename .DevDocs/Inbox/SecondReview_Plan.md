# SecondReview_Plan — Combined Planning Document

> Live & Dynamic Master Plan combining **Implementation Plan**, **Task Checklist**, **Development Roadmap**, and **Walkthrough** for [docs/User_Review.md](file:///d:/Smooth%20Moves%20(Android%20Native)/docs/User_Review.md) findings.

---

# Part 1: Implementation Plan

## Implementation Plan: SecondReview App Findings (`v3.1` → `v3.2`)

**TL;DR**: Upgrade the Smooth Moves data contract (`v3.1` → `v3.2`), Firebase backend, and Android app to address all findings in [User_Review.md](file:///d:/Smooth%20Moves%20(Android%20Native)/docs/User_Review.md):
1. **Finding #1 (Sign-Up Move Code & Member Confirmation)**: Hold session routing during sign-up with a move code so users never land on the Create/Join Move screen again; present Member identity confirmation (claim an unclaimed Roster slot or confirm joining as a new Member with sign-up Name/Initials) and route directly into the move.
2. **Boxes & Box Detail (`UNLOADED` + Photos + Locations)**: Expand the box status pipeline to 6 steps (`PREPARED → PACKED → LOADED → UNLOADED → DELIVERED → UNPACKED`), add free-text `stagingLocation` and `destinationLocation`, and support synced compressed photos in Firestore (`boxIconBase64` exterior thumbnail used as the box's icon/logo + `boxes/{boxId}/photos/contents` subcollection document for contents photos).
3. **Printable Labels (Sets of 9, 3×3 Grid, Prominent Member Color)**: Match [Measurements2-MU.png](file:///d:/Smooth%20Moves%20(Android%20Native)/docs/shared/labelDesign/Measurements2-MU.png) and [QR Code Example Markup.png](file:///d:/Smooth%20Moves%20(Android%20Native)/docs/shared/labelDesign/QR%20Code%20Example%20Markup.png) (`3 × 3` grid of `2.5in × 3.0in` labels, `0.46in`/`0.54in` side margins, `0.92in`/`1.08in` top/bottom margins, `2.32in` white QR inner square, prominent Member palette color border + bottom bar with `0.29in` bold white box code).
4. **Budget Presets (Blank vs. Calculated Short/Long Distance)**: Add Blank vs. Calculated preset selection when configuring the total budget, using pure integer math normalized to 100% from the statistical ranges in [BudgetFormulas.png](file:///d:/Smooth%20Moves%20(Android%20Native)/docs/shared/budgetDesign/BudgetFormulas.png).

### 1.1 Sign-Up Move Code & Member Confirmation (Finding #1)
- Add `holdAuthForSignupJoin` gating in `SessionCoordinator` so `AppSession` stays in the sign-up / member-confirmation flow until move joining finishes or is explicitly skipped.
- Extend `inspectJoinCode` (`moves.ts`) to return `takenMemberInitials` alongside `unclaimedRoster`.
- Extend `joinMove` (`moves.ts`, `FunctionsClient.kt`, `DevPassSandbox.kt`) to accept `joinAsNewMember` (`memberName`, `memberInitials`) for `MEMBER_ROSTER` codes when the joining co-manager is not one of the pre-created roster slots.
- Always present the **Confirm Member Identity** dialog when a `MEMBER_ROSTER` code is used at Sign-Up (or Join Move), allowing the user to confirm an unclaimed Roster slot or join as a new Member with their sign-up Name & Initials, then enter the move directly.

### 1.2 Boxes & Box Detail: `UNLOADED`, Photos, and Staging/Destination Locations
- **6-Step Status Pipeline**: `PREPARED → PACKED → LOADED → UNLOADED → DELIVERED → UNPACKED`.
- **Fields on `moves/{moveId}/boxes/{boxId}`**:
  - `stagingLocation`: `string` (`0..80` chars; free-text staging location before loading).
  - `destinationLocation`: `string` (`0..80` chars; free-text destination location off the truck).
  - `boxIconBase64`: `string?` (`≤ 40,000` chars; compressed `160×160` JPEG exterior thumbnail used as the box's icon/logo).
  - `hasContentsPhoto`: `bool?`.
- **Subcollection `moves/{moveId}/boxes/{boxId}/photos/{photoId}` (`photoId == 'contents'`)**:
  - `imageBase64`: `string` (`1..350,000` chars; compressed `≤ 720×720` JPEG contents photo), plus provenance.

### 1.3 Printable Labels (`3 × 3` Sets of 9 with Prominent Member Color)
- `3 columns × 3 rows = 9 labels per page` (presets `9`, `18`, `27`, custom `1..120`).
- US Letter exact placement: `2.50in × 3.00in` cells, `0.46in` left / `0.54in` right / `0.92in` top / `1.08in` bottom margins, `2.32in × 2.32in` white QR square inset `0.09in`, prominent Member palette color outer frame + `0.59in` bottom banner with `0.29in` cap-height white code (`JK01`).

### 1.4 Budget Presets: Blank vs. Calculated (Short vs. Long Distance)
- Pure integer minor-unit math (`BudgetPresetCalculator.kt`) normalizing `BudgetFormulas.png` range midpoints to sum to 100% of `budgetTotalMinor`:
  - **Short-Distance / Local (`within ~50 miles`)**: divisor `215` (`100, 40, 10, 20, 15, remainder 30` across `transportation`, `packing_supplies`, `professional_services`, `new_home_essentials`, `food_refreshments`, `miscellaneous`).
  - **Long-Distance (`cross-state`)**: divisor `210` (`150, 10, 15, 10, 10, remainder 15`).
- Written atomically in one `WriteBatch` updating `moves/{moveId}.budgetTotalMinor` and all 6 default categories.

### 1.5 Environment & Verification Instructions
- **(one-time)** Install backend Functions and rules-tests Node dependencies:
  `npm --prefix backend/functions ci` and `npm --prefix backend/rules-tests ci`
- **(every session)** Build TypeScript Cloud Functions before running emulator suites:
  `npm --prefix backend/functions run build`
- **(every session)** Run backend unit tests, Firestore security rules tests, and Android unit/Robolectric + lint + APK assembly:
  - `npm --prefix backend/functions test`
  - `npx firebase-tools emulators:exec --config backend/firebase.json --project demo-smoothmoves "npm --prefix backend/rules-tests test"`
  - `.\android\gradlew.bat -p android :app:testDebugUnitTest :app:lintDebug :app:assembleDebug`

---

# Part 2: Task Checklist

## ~~Phase 1: Specification & Data Contract v3.2 Updates~~
- [X] Update `docs/shared/00_PRODUCT_BRIEF.md`, `docs/shared/01_DATA_CONTRACT.md` (v3.2), and `docs/shared/test-vectors.json` for `UNLOADED` status, box photos (`boxIconBase64` + `boxes/{boxId}/photos/contents`), `stagingLocation` / `destinationLocation`, 9-up `3×3` colored labels, calculated budget presets, and sign-up Member confirmation
- [X] Sync `docs/shared/test-vectors.json` to `backend/functions/test/vectors.json` and `android/app/src/test/resources/test-vectors.json`, and update `docs/backend/*` and `docs/frontend/*` specs

## ~~Phase 2: Backend Functions & Firestore Security Rules~~
- [X] Update `backend/functions/src/moves.ts` (`inspectJoinCode` returning `takenMemberInitials`; `joinMove` supporting `joinAsNewMember` with `memberName` & `memberInitials` alongside roster slot claiming)
- [X] Delegate `backend/firestore.rules` updates to `firestore-rules-author` subagent for `UNLOADED` status, `stagingLocation`, `destinationLocation`, `boxIconBase64`, `hasContentsPhoto`, and `moves/{moveId}/boxes/{boxId}/photos/{photoId}`
- [X] Update and run backend unit tests and Firestore emulator rules tests
  | `npm --prefix backend/functions run build` | → Compiles TypeScript Cloud Functions
  | `npm --prefix backend/functions run lint` | → Lints TypeScript Cloud Functions and test suites
  | `Set-Location backend; firebase emulators:exec --only "auth,functions,firestore" --project demo-smoothmoves "npm --prefix functions test && npm --prefix rules-tests test"` | → Runs all 20 Cloud Functions unit/emulator tests and all 45 Firestore security rules tests against local Firebase emulators

## ~~Phase 3: Android Core, Domain Rules & Data Layer~~
- [X] Update `BoxStatus.kt`, `MilestoneProgress.kt`, `Box.kt`, `LabelSheetLayout.kt`, and add `BudgetPresetCalculator.kt` (pure integer math, zero Android/Firebase/floating-point imports)
- [X] Update `FunctionsClient.kt`, `SessionCoordinator.kt`, `BoxRepository.kt`, `FirestoreBoxRepository.kt`, `BudgetRepository.kt`, `FirestoreTaskAndBudgetRepos.kt`, `FirestoreMappers.kt`, `DevPassSandbox.kt`, and `VariantEnvironmentFactory.kt`

## ~~Phase 4: Android Screens & UX Flows~~
- [X] Fix Finding #1 in `AuthViewModel.kt`, `AuthScreen.kt`, `ChooseMoveViewModel.kt`, `ChooseMoveScreen.kt`, and `SmoothMovesNavHost.kt` so sign-up with a Move Code holds routing, confirms Member identity, and enters the move directly
- [X] Upgrade `BoxDetailScreen.kt`, `BoxDetailViewModel.kt`, `BoxesScreen.kt`, `DashboardScreen.kt`, `ScanViewModel.kt`, `ScanScreen.kt`, `Palette.kt`, and vector icons for `UNLOADED`, box exterior icon & contents photos, and free-text staging/destination locations
- [X] Upgrade `LabelSheetGenerator.kt`, `LabelsViewModel.kt`, and `LabelsScreen.kt` for sets of 9 (`3×3` grid, `2.5in × 3.0in`, prominent Member color border & `JK01` footer)
- [X] Upgrade `BudgetViewModel.kt`, `BudgetScreen.kt`, and `BudgetForms.kt` with Blank vs. Calculated (Short / Long Distance) budget presets

## ~~Phase 5: Automated Testing & Hardening Verification~~
- [X] Update existing unit/Compose/guardrail tests and add `SecondReviewContractV32Test.kt` covering all four review areas
- [X] Run full Android unit, Robolectric Compose, guardrail audit, lint, and debug APK builds
  | `.\android\gradlew.bat -p android :app:testDebugUnitTest` | → Runs all 77 Android unit, ViewModel, Robolectric Compose, and guardrail audit tests (77/77 passed)
  | `.\android\gradlew.bat -p android :app:lintDebug :app:assembleDebug` | → Runs Android Lint checks (0 errors) and assembles the debug APK

---

# Part 3: Development Roadmap

## Setup & Session Prerequisites
- **(one-time)** Ensure JDK 17+ and Node.js 20+ are installed and backend packages are installed (`npm --prefix backend/functions ci` and `npm --prefix backend/rules-tests ci`).
- **(every session)** Build backend TypeScript functions (`npm --prefix backend/functions run build`) before running local Firebase emulators, and invoke Gradle tasks from the workspace root with `-p android`.

## Milestone Sequencing

```mermaid
flowchart LR
    P1["Phase 1: Contract v3.2 & Vectors"] --> P2["Phase 2: Functions & Security Rules"]
    P1 --> P3["Phase 3: Android Domain & Data Layer"]
    P2 --> P4["Phase 4: Android Auth, Boxes, Labels & Budget UI"]
    P3 --> P4
    P4 --> P5["Phase 5: Full Test & Guardrail Audit"]
```

| Phase | Scope | Exit Criteria |
|---|---|---|
| **Phase 1: Contract v3.2 & Vectors** | Update `docs/shared/`, `test-vectors.json`, and backend/frontend specs | Zero drift across canonical `docs/shared/test-vectors.json` and backend/Android test copies |
| **Phase 2: Backend & Rules** | Upgrade `inspectJoinCode` & `joinMove` in `moves.ts`; delegate `firestore.rules` to `firestore-rules-author` | Functions build + unit tests + Firestore emulator rules tests pass 100% |
| **Phase 3: Android Domain & Data** | `UNLOADED` pipeline, 9-up `LabelSheetLayout`, integer `BudgetPresetCalculator`, photo/location repos & `SessionCoordinator` | `core/` and `domain/` remain pure Kotlin; zero floating-point money types (G7) |
| **Phase 4: Android UX Flows** | Direct Sign-Up Move Code → Member Confirmation → Move; Box icon/contents photos & locations; colored 3×3 PDF labels; Blank/Calculated budget setup | All strings in `strings.xml`, theme tokens only (G25), ≥48dp targets & spoken labels (G26) |
| **Phase 5: Verification** | Unit, ViewModel, Robolectric Compose, `GuardrailSourceAuditTest`, `F7HardeningAuditTest`, Lint, `assembleDebug` | All backend & Android tests pass with zero lint errors |

---

# Part 4: Walkthrough

> [!IMPORTANT]
> Status: **Completed & Verified** — All specifications, Firebase Cloud Functions, Firestore Security Rules, and Android Jetpack Compose screens have been upgraded to Data Contract `v3.2` and verified end-to-end.

## Key Changes Implemented
1. **Finding #1 — Sign-Up Move Code & Member Confirmation**: Fixed the `AuthStateListener` race via `SessionCoordinator.setSignupJoinHold`, added `takenMemberInitials` / `joinAsNewMember` support in `moves.ts` and `FunctionsClient.kt`, and added `MemberIdentityConfirmDialog` on `AuthScreen` so users signing up with a valid Move Code confirm their Member identity (claim an unclaimed Roster slot or join with their sign-up Name & Initials) and route straight into `AppSession.InMove` without bouncing onto `ChooseMoveScreen`.
2. **Boxes & Box Detail (`UNLOADED` + Exterior Icon & Contents Pictures + Locations)**: Added `UNLOADED` (`PREPARED → PACKED → LOADED → UNLOADED → DELIVERED → UNPACKED`), synced compressed images (`boxIconBase64` exterior thumbnail + `boxes/{boxId}/photos/contents` subcollection doc), and free-text `stagingLocation` and `destinationLocation` across first-scan setup, `BoxDetailScreen`, `BoxesScreen`, `DashboardScreen`, and `firestore.rules`.
3. **Printable Labels (Sets of 9, `3 × 3` Grid, Member Palette Color)**: Updated `LabelSheetLayout` (`2.50in × 3.00in` cells, `0.46in`/`0.54in` side margins, `0.92in`/`1.08in` top/bottom margins, `2.32in` white QR square, `0.29in` cap-height `JK01` text) and `LabelSheetGenerator` to frame each label in the Member's palette color with presets `9`, `18`, and `27`.
4. **Budget Setup Presets (Blank vs. Calculated Short/Long Distance)**: Added `BudgetPresetCalculator` (pure integer `BigInteger`/`Long` minor-unit math normalized to 100% of `budgetTotalMinor` within published `BudgetFormulas.png` `%` ranges) and integrated **Blank** vs. **Calculated** (`Short distance` / `Long distance`) selection into `SetBudgetTotalDialog` and `BudgetViewModel`.

## Verification Results
- **Backend Functions Build & Lint**: `0` errors.
- **Backend Functions Unit & Emulator Tests**: **20 / 20 passed** (`0` failures).
- **Firestore Security Rules Emulator Tests**: **45 / 45 passed** (`0` failures).
- **Android Unit, Robolectric Compose & Guardrail Audit Tests**: **78 / 78 passed** (`0` failures), including Google OAuth fallback + Sign-Up Move Code coverage.
- **Android Lint & Release/Debug APK Builds**: `0` Lint errors; `:app:assembleDebug` and R8-minified `:app:assembleRelease` succeeded.
- **Live Backend & Device Deployment**: Deployed updated Cloud Functions, Firestore Security Rules, and Indexes to `smoothmoves-native`, and installed [app-release.apk](file:///d:/Smooth%20Moves%20(Android%20Native)/android/app/build/outputs/apk/release/app-release.apk) (`com.smoothmoves.app`) onto both `ZT422BRM9N` and `emulator-5554`.
