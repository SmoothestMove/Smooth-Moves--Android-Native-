# Smooth Moves for Android

Smooth Moves is a single-module Android application (`:app`) written in Kotlin with Jetpack Compose and Material 3 for coordinating a household move across multiple phones. It pairs printable QR box labels and tolerant 8-character short codes with a date-driven moving checklist and integer-exact budget tracking, backed by Firebase Authentication, Cloud Firestore, Cloud Functions, and App Check.

## Architectural Decisions

Firestore's persistent SQLite cache is the only on-device store. Introducing a second local database (such as Room) alongside Firestore creates dual-source drift during offline moving days; instead, repositories write through Firestore `WriteBatch` calls and `update(map)` field patches that update local snapshot listeners immediately and sync automatically on reconnect. Client transactions are deliberately excluded because Firestore transactions fail while offline.

Business rules live in pure Kotlin packages (`com.smoothmoves.app.core` and `com.smoothmoves.app.domain`) with zero Android or Firebase imports. Money is represented exclusively in integer minor units (`Long` and `BigInteger`) so locale parsing (`1,234.50` vs `1.234,50`) and 80%/100% threshold checks never suffer floating-point drift. Calendar dates use `YYYY-MM-DD` strings and read the current date exclusively through an injected `Clock`, keeping countdowns, planner buckets, and expense defaults deterministic under tests.

Only `com.smoothmoves.app.data.firestore` imports Firestore SDK classes. Feature ViewModels depend strictly on repository interfaces in `data.repo` and `data.session`, wired manually in `AppContainer` without a dependency-injection framework. On sign-out, move removal, or account deletion, `SessionCoordinator` stops all active snapshot listeners, signs out, and terminates and clears the Firestore persistence cache so another user on the same device never sees residual data.

## Build Variants and Environment Isolation

Three build types keep local emulator data, staging tests, and production traffic isolated:

| Variant | Application ID | Firebase Project | App Check Provider |
|---|---|---|---|
| `debug` | `com.smoothmoves.app.debug` | `demo-smoothmoves` (Emulator Suite on `10.0.2.2`) | `DebugAppCheckProviderFactory` |
| `staging` | `com.smoothmoves.app.staging` | `smooth-moves-staging` (or `-PsmoothMovesStagingProjectId=...`) | `PlayIntegrityAppCheckProviderFactory` |
| `release` | `com.smoothmoves.app` | Owner-provisioned production project (`-PsmoothMovesReleaseProjectId=...`) | `PlayIntegrityAppCheckProviderFactory` |

A custom Gradle task (`verifyFirebaseConfig`) runs before every build. It rejects any shared `src/main/google-services.json`, blocks `demo-*` projects from `staging` or `release`, and fails if two variants point at the same Firebase `project_id`.

## Setup and Development Workflow

Each instruction below is labeled `(one-time)` (run once on first setup) or `(every session)` (run each time you start development).

### Prerequisites and Environment Configuration

1. **(one-time)** Install JDK 21 (targeting Java/Kotlin bytecode 17) and the Android SDK with Platform 36 (`android-36`) installed under `ANDROID_HOME` or configured in `android/local.properties`.
2. **(one-time)** Confirm `android/app/src/debug/google-services.json` is present; it targets `demo-smoothmoves` for local Firebase Emulator Suite runs and carries no real credentials.
3. **(one-time)** When provisioning real cloud environments, place the staging client config at `android/app/src/staging/google-services.json` (package `com.smoothmoves.app.staging`) and the production client config at `android/app/src/release/google-services.json` (package `com.smoothmoves.app`). Both paths are gitignored by default until the owner decides to commit them; pass `-PrequireFirebaseConfig=true` in release CI to fail builds if either file is missing.
4. **(one-time)** Configure Google Sign-In per variant by registering each variant's SHA-1 and SHA-256 signing fingerprints in its respective Firebase project and setting `default_web_client_id` (supplied automatically by each variant's `google-services.json`).
5. **(one-time)** Set the production privacy policy URL in `android/app/src/main/res/values/strings.xml` (`privacy_policy_url`) before publishing.
6. **(one-time)** For signed `release` builds, export `SMOOTH_MOVES_KEYSTORE_PATH`, `SMOOTH_MOVES_KEYSTORE_PASSWORD`, `SMOOTH_MOVES_KEY_ALIAS`, and `SMOOTH_MOVES_KEY_PASSWORD` in your shell or CI secret store; never commit keystores or `.env` files to the repository.

### Running Locally Against the Firebase Emulator Suite

1. **(every session)** From `backend/`, start the Firebase Emulator Suite (`Auth` on port `9099`, `Functions` on port `5001`, `Firestore` on port `8080`):
   ```powershell
   cd ..\backend
   firebase emulators:start --project demo-smoothmoves
   ```
2. **(every session)** Start an Android emulator or connect a development device over `adb` (note that `10.0.2.2` routes to the host machine automatically from an Android Virtual Device).
3. **(every session)** Install and launch the `debug` build from `android/`:
   ```powershell
   cd ..\android
   .\gradlew.bat :app:installDebug
   ```

### Verification and Build Commands

1. **(every session)** Run the full JVM unit test, Robolectric Compose UI test, source-audit guardrail test, and Android Lint suite from `android/`:
   ```powershell
   .\gradlew.bat :app:testDebugUnitTest :app:lintDebug
   ```
2. **(every session)** Assemble all three variants (including R8 minification, resource shrinking, and release vital lint on `release`):
   ```powershell
   .\gradlew.bat :app:assembleDebug :app:assembleStaging :app:assembleRelease
   ```
3. **(every session)** With an Android emulator running and the Firebase Emulator Suite active on ports `9099`, `8080`, and `5001`, run the emulator-backed collaboration instrumented tests (`E-E2E-01` through `E-E2E-08`):
   ```powershell
   .\gradlew.bat :app:connectedDebugAndroidTest
   ```

## Manual Device Verification Checklist

Automated Robolectric checks validate contrast ratios (`>= 7:1` primary text/actions, `>= 4.5:1` secondary text), 48 dp / 56 dp / 64 dp touch target tiers, spoken labels, and 200% font scaling at 320 dp width, but physical hardware checks remain essential before store release (`docs/frontend/05_TEST_PLAN.md` section 2.5):

- Export and print a 12-up label PDF on minimum (`API 26`) and current (`API 36`) devices, share via the system share sheet, and scan printed QR codes with the live CameraX scanner (`D-DEV-01`).
- Complete a full TalkBack screen-reader pass across scanning, box status changes, task completion, and expense entry (`D-DEV-02`).
- Run the airplane-mode moving-day script (generate labels, scan and advance boxes, log an expense offline, kill and relaunch the app, then reconnect and verify single-entry sync) (`D-DEV-03`, `D-DEV-04`).
- Smoke-test the R8-minified `release` build, verify side-by-side installation of `debug`, `staging`, and `release`, inspect outdoor readability in bright sunlight, and review screens under protan/deutan/tritan colour-blindness simulation (`D-DEV-05` through `D-DEV-08`).
