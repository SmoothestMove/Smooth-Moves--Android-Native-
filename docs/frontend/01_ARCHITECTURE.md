# 01 — Front-end architecture (Android, built from scratch)

Audience: an AI coding agent that builds the Android app **from nothing**, without touching `backend/`. Read first: `../GLOSSARY.md`, `../shared/00_PRODUCT_BRIEF.md`, `../shared/01_DATA_CONTRACT.md` (the contract; it wins), `../shared/02_DECISIONS.md`, `../shared/03_GUARDRAILS.md`. Details marked **[verify]** depend on current library behaviour: check the current documentation, and write a small test that proves it. Nothing here was built or run when written.

## 1. Principles
1. **Firestore is the data layer.** Its persistent offline cache is the on-device store; the app has no database of its own and no sync engine (D02). The UI observes Firestore listeners through repositories and writes through repositories. Firestore applies writes to its local view immediately (the listeners fire at once), queues them offline, and uploads them when the connection returns.
2. **Pure logic is pure.** Codes, QR payloads, money, dates, status rules, progress, planner views and budget state are plain Kotlin functions with unit tests and no Android types.
3. **One way of doing each thing** and no dead code (guardrails G21, G27–G31).
4. **Small.** Follow the dependency budget (§6). No dependency-injection framework, no image loader, no networking library, no database, no serialization library.
5. **Never block on the network** (G15). The UI never awaits a server acknowledgement for an everyday write.

## 2. Project setup
- Create a new Android project in a new directory `android/` (Gradle Kotlin DSL, version catalog, single module `:app`, package `com.smoothmoves.app` unless D23 says otherwise). Use the current stable Android Gradle Plugin, Kotlin and Compose BOM at the start; pin them and keep them current (Play requires a current target SDK).
- `minSdk 26`, `targetSdk` current (D06). Java/Kotlin 17 toolchain **[verify]**.
- Variants: `debug` (suffix `.debug`), `staging` (`.staging`), `release`. Each has its own `src/<variant>/google-services.json` from its own Firebase project. A Gradle task `verifyFirebaseConfig` fails the build if a variant's `project_id` or package name does not match the variant (contract §9).
- Manifest: permissions `INTERNET`, `ACCESS_NETWORK_STATE`, `CAMERA` (with `<uses-feature android:name="android.hardware.camera" android:required="false"/>`); `allowBackup="false"`; no exported components except the launcher activity; a `FileProvider` for sharing the label PDF.
- `release`: R8 minification and resource shrinking on, with only the keep rules that tests show are needed. Test the release build.
- Lint and a unit-test task run in CI.

## 3. Package structure (single module)

```
com.smoothmoves.app
  SmoothMovesApp.kt, AppContainer.kt, MainActivity.kt
  core/       Codes.kt  QrPayload.kt  Money.kt  DateMath.kt  Ids.kt  Clock.kt  Result.kt          (pure Kotlin)
  domain/     models: Move, Member, Person, Space, Box, ActivityEntry, Task, Subtask, Category, Expense
              rules:  BoxStatus (+ StatusRules), MilestoneProgress, PlannerDates, PlannerViews, BudgetState
              (pure Kotlin; imports no Android or Firebase)
  data/       firestore/  DTOs, mappers (document <-> domain), FirestoreProvider, listener helpers
              repo/       MoveRepository, MemberRepository, PersonRepository, SpaceRepository, BoxRepository,
                          TaskRepository, BudgetRepository   (interfaces + Firestore implementations)
              session/    SessionStore (DataStore), AuthRepository, FunctionsClient, SyncStatusMonitor
  feature/    auth, moves, dashboard, boxes, scan, labels, people, planner, budget, account
              (each: UiState + ViewModel + screen composables)
  ui/         theme/ (tokens), components/ (shared composables), navigation/
```

**Dependency direction:** `feature → data/repo (interfaces) → domain/core`. Only `data/firestore` imports Firestore classes. `domain` and `core` import nothing from Android or Firebase. Screens never see Firebase types.

### Wiring
`AppContainer` (created in `SmoothMovesApp.onCreate`) builds the providers and repositories by hand and exposes them. Each ViewModel gets a `ViewModelProvider.Factory` taking only the repository **interfaces** it needs, so ViewModels are constructed with fakes in unit tests and need no Firebase. The application scope is `CoroutineScope(SupervisorJob() + Dispatchers.Default)`.

## 4. Data layer

### 4.1 Firestore configuration
Initialise once in `FirestoreProvider`: enable persistent local cache with a **large/unlimited size** so the cache does not evict a move's data **[verify the current API: `FirebaseFirestoreSettings` / `PersistentCacheSettings` with `CACHE_SIZE_UNLIMITED`]**. Add App Check (Play Integrity; the debug provider in `debug`). Use the emulator in local builds via a debug-only setting (host `10.0.2.2`).

### 4.2 Reading
- One snapshot listener per collection of the **active move** (`people`, `spaces`, `boxes`, `activity` (latest 50, newest first), `tasks`, `categories`, `expenses`) plus the move document, started when a move opens and removed when it closes. Listen with metadata changes included so the app can see `isFromCache` and `hasPendingWrites`.
- Wrap listeners as `callbackFlow<List<Domain>>`, share with `shareIn(appScope, SharingStarted.WhileSubscribed(5_000), replay = 1)`, and collect in the UI with `collectAsStateWithLifecycle()` at the screen root (one collector per flow per screen).
- A document that fails to map (missing/invalid fields, unknown enum) is skipped for display and logged by id only; it never crashes the screen (G9).
- Archived people/spaces stay in the data, hidden by the UI unless selected (G12).
- All filtering, sorting and progress maths happen in memory (the data sets are small), on `Dispatchers.Default` or in the ViewModel, never during composition.

### 4.3 Writing
- Repository write functions **return immediately** (non-`suspend`, or `suspend` only for local preparation). They create the `WriteBatch` or `update(map)`, call `commit()`, and attach a failure listener that publishes to a `WriteFailures` shared flow. They do **not** await the server (G15). Firestore updates the local view at once.
- Create: new UUID, provenance (`createdAt`/`updatedAt` = `FieldValue.serverTimestamp()`, `createdBy`/`updatedBy` = uid). Update: **only changed fields** plus `updatedAt`/`updatedBy` (G14). Multi-document changes: one batch (G10).
- If the server later rejects a write (rules, validation), the local view reverts automatically **[verify]**; the UI shows a snackbar from `WriteFailures` ("Couldn't save: …") so the user knows.
- **Undo** for deletes: before deleting, keep the full domain object in memory; Undo re-creates the same id (`set`). The Undo window is 8 seconds (G22).
- Never use client transactions (G16).

### 4.4 Sync status (`SyncStatusMonitor`)
A `StateFlow<SyncState>` combining: network availability (`ConnectivityManager` callback), listener metadata (any snapshot `hasPendingWrites`, or `isFromCache`), and the first-load flag per move. States: `InitialLoad` (no server snapshot yet for this move on this device: show "Downloading your move…"), `Offline`, `Syncing(pending)`, `UpToDate`, `AccessLost`. Shown as one small chip. A permission-denied listener error ⇒ `AccessLost` (G18).

### 4.5 Session and sign-out
- `SessionStore` (Preferences DataStore **[verify dependency]**) keeps `activeMoveId` per signed-in uid. `AuthRepository` exposes Firebase Auth state as a `Flow<AuthUser?>`. `SessionManager` combines them into `AppSession`: `SignedOut` | `ChoosingMove(moves)` | `InMove(moveId, role)`. Restored on cold start with no network (G1).
- **Sign-out / leaving / lost access / account deletion:** stop all listeners, sign out, then **clear the Firestore on-device cache** (terminate the Firestore instance and clear persistence **[verify the supported sequence and whether the instance can be re-created in-process; if not, relaunch the process after clearing]**) and clear the session keys (G3). Test this on a device.
- The moves list comes from `users/{uid}/moveRefs`; the move switcher appears only with more than one move (D07).

### 4.6 Callable functions (`FunctionsClient`)
Thin typed wrappers for `createMove`, `joinMove`, `rotateJoinCode`, `removeMember`, `leaveMove`, `deleteMove`, `updateDisplayName`, `deleteAccount` (`../backend/01_BACKEND_SPEC.md` §6). Map `FirebaseFunctionsException` codes to messages from `strings.xml`. These need a network: when offline, return a typed "offline" result and let the UI explain; never queue them.

## 5. Other components

| Component | Specification |
|---|---|
| **Scanner** | CameraX `Preview` + `ImageAnalysis` (keep-only-latest) bound to the lifecycle; ML Kit barcode scanner restricted to QR codes **[verify option name]**; always close the `ImageProxy`; release the analyzer and executor on dispose. A pure `ScanDebouncer(clock)` ignores the same payload for 1.5 s. Results go through `QrPayload.parse` then a local lookup (§ contract 5). |
| **QR rendering** | `QrCode(payload)` composable: ZXing `QRCodeWriter`, level M, quiet zone ≥ 4 modules, black on white, cached bitmap per payload, content description "QR code for box K7M2-QD4X". |
| **Label sheet (PDF)** | `LabelSheetGenerator` on `Dispatchers.Default`: `PdfDocument`, page size Letter (US locales) or A4, a 3 columns × 3 rows grid (sets of 9 labels per page) of 2.5 in × 3.0 in cells (`0.46 in` left / `0.54 in` right / `0.92 in` top / `1.08 in` bottom margins on Letter per `shared/labelDesign`), outer border and bottom identifier band filled with the owner Member's prominent palette colour, crisp white `2.32 in × 2.32 in` inner QR square (black modules on white), and `0.29 in` bold white code text (`JK01`) beneath. Save with `MediaStore` on API 29+; on API 26–28 write to the app's cache and share through `FileProvider` **[verify]**; after saving offer Open and Share. Set each box's `printedAt`. The generator is a pure function from a list of labels to PDF bytes plus layout maths that is unit-tested. |
| **Clock** | `Clock` interface; the production implementation uses `LocalDate.now()` and `Instant.now()`; tests inject a fake. No code reads the system clock directly. |
| **Ids** | `Ids.newId()` returns a lowercase UUID v4; `Codes.newShortCode(existing)` uses `SecureRandom`. |
| **Strings and tokens** | All text in `strings.xml` (plurals via `pluralStringResource`); all colours/sizes via the theme (`04_DESIGN_SYSTEM.md`). |
| **Icons** | A fixed set of ~30 icons added as vector drawables (Material Symbols, Apache-2.0) — not the full icon library (G29). |

## 6. Dependency budget (add nothing else without a one-sentence justification)

| Group | Libraries |
|---|---|
| UI | Compose BOM, `material3`, `ui`, `ui-tooling-preview` (debug tooling `ui-tooling`), `activity-compose`, `navigation-compose`, `lifecycle-runtime-compose`, `lifecycle-viewmodel-compose` |
| Android | `core-ktx`, `datastore-preferences`, `androidx.credentials` + Google ID library for Google sign-in **[verify the current recommended sign-in library]** |
| Firebase (via BoM) | `firebase-auth`, `firebase-firestore`, `firebase-functions`, `firebase-appcheck-playintegrity`, `firebase-appcheck-debug` (debug only) |
| Scanning | `camera-core`, `camera-camera2`, `camera-lifecycle`, `camera-view`, ML Kit `barcode-scanning`; `com.google.zxing:core` |
| Concurrency | `kotlinx-coroutines-android`, `kotlinx-coroutines-play-services` |
| Test | `junit`, `kotlinx-coroutines-test`, `robolectric`, Compose `ui-test-junit4`, `ui-test-manifest`; optionally `turbine` |

Explicitly **not** used: a database library (Room), HTTP clients (Retrofit/OkHttp), JSON libraries, image loaders, dependency-injection frameworks, the extended icon library, analytics/ads/crash SDKs (D21).

## 7. Navigation and state restoration
- Navigation Compose with string routes (no extra plugin). Top-level destinations in a bottom bar: **Home** (dashboard), **Boxes**, **Scan**, **Plan**, **Budget**. Other destinations: `box/{boxId}`, `people`, `labels`, `moves` (list/switcher), `move/settings`, `move/members`, `account`, and the auth flow.
- System Back goes up one level; from a top-level tab it returns to Home first and then exits (G23). Each tab keeps its own state (`saveState/restoreState`).
- Selected tab, open box id, filters, scroll position and half-typed forms survive rotation and process death (`rememberSaveable` / `SavedStateHandle`). Dialog "draft" state is saved.
- Material 3 `NavigationBar` for the bottom bar (items expose `selected` semantics).

## 8. Error handling and logging
- Domain functions return typed results (no exceptions for expected cases). ViewModels expose `UiState` with explicit `Loading`, `Empty`, `Content`, `Error(messageRes)`.
- No stack traces or raw exception text in the UI. Network-dependent actions explain themselves.
- Debug logging only; stripped in `release`. Never log codes, names, free text or other users' ids (G35).

## 9. Milestones (build in this order; each ends buildable with its tests green; report after each)

| M | Work | Done when |
|---|---|---|
| **F0 Scaffold** | Project, variants, `verifyFirebaseConfig`, theme tokens, `strings.xml` skeleton, navigation skeleton, CI (build + unit tests + lint). | Debug, staging and release assemble; debug and staging install side by side. |
| **F1 Pure core** | `core/` and `domain/` rules with all tests from `05_TEST_PLAN.md` §2.1, using `shared/test-vectors.json`. | All vector-driven tests pass. |
| **F2 Data, session, auth, moves** | `FirestoreProvider`, repositories, `SessionStore`, auth screens, create/join/list moves, sync chip, sign-out with cache clearing. | Against the backend emulators: sign up, create a move, second account joins; sign-out clears data. |
| **F3 People and Spaces (S2)** | Lists, add/edit/archive/undo, pickers. | S2 acceptance passes. |
| **F4 Boxes, QR, scanning, labels, progress (S1, S4)** | Box list/detail, status changes with activity log, QR display, scanner, manual entry, label PDF, dashboard progress. | S1 and S4 acceptance pass. |
| **F5 Move date and planner (S5)** | Move date, countdown, date-driven tasks, views, task form. | S5 acceptance passes. |
| **F6 Budget (S6)** | Money handling, categories, expenses, thresholds. | S6 acceptance passes. |
| **F7 Hardening** | Accessibility pass, large-font and rotation checks, release build with R8, App Check enforcement test, account deletion, full test run, README. | The review checklists in `04_DESIGN_SYSTEM.md` §9 and the guardrails pass. |

## 10. Things to verify early (write a tiny proof for each)
Firestore persistent-cache settings and unlimited size; that a write made offline is visible to a snapshot listener immediately and is uploaded on reconnect after a process restart; behaviour when the server rejects a queued write; clearing persistence and re-initialising Firestore in-process; ML Kit QR-only option; `WriteBatch` limits and the rules access-call limit with a 500-write batch; Credential Manager Google sign-in setup per variant; `MediaStore` Downloads vs `FileProvider` on API 26–28; Compose BOM component APIs (`NavigationBar`, `DatePicker`).
