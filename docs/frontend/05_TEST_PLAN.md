# 05 — Front-end test plan

Tests are how every rule in these documents is proven (G30). **Write the test before or with the code it covers.** Do not leave template or example tests, and never skip or delete a test to get a green build. Shared test data: `../shared/test-vectors.json` (codes, QR payloads, due dates, money, progress, budget thresholds). Libraries are limited to the budget in `01_ARCHITECTURE.md` §6.

## 1. Levels
| Level | Where | What belongs here |
|---|---|---|
| **Unit (pure JVM)** | `src/test` | `core/` and `domain/`: codes, QR payload, money, date maths, status rules, progress, planner dates and views, budget state, label-sheet layout maths. No Android classes. |
| **ViewModel** | `src/test` | ViewModels built with fake repositories and a fake clock; asserts `UiState` sequences. |
| **Robolectric / Compose UI** | `src/test` | Screen states, semantics, back handling, restoration, string resources, accessibility semantics. |
| **Emulator-backed instrumented** | `src/androidTest` + Firebase Emulator Suite | Auth, move creation/joining, listeners, offline queue, access loss, cache clearing. The backend agent's `firebase.json` provides the emulators. |
| **Device / manual** | A real phone | Camera scanning, TalkBack, share sheet and PDF open, rotation, airplane mode, low-end performance. |

## 2. Required test cases

### 2.1 Unit: core and domain
| Id | Behaviour |
|---|---|
| U-CODE-01 | `Codes.newShortCode` uses only the 32-character alphabet, length 8, never returns an id in the injected `existing` set, distinct over 10,000 draws with a seeded source. |
| U-CODE-02 | `normalise` passes every `test-vectors.json → normalise` case. |
| U-QR-01 | `QrPayload.format/parse` pass every `qrPayload` vector; parse never throws. |
| U-ID-01 | `Ids.newId()` returns lowercase UUID v4 strings, distinct over 10,000 draws. |
| U-ST-01 | `StatusRules`: next step for each state; `UNPACKED` has none; confirmation is required for back or skip, not for forward-by-one. |
| U-ST-02 | An unknown stored status maps to the fallback and is never emitted by `toStorage()`. |
| U-PRG-01 | `milestoneProgress` equals `test-vectors.json → progress.expected`; numerators are monotonic; subsets (per person/space) work. |
| U-PRG-02 | Empty input yields the "no boxes" result (no division by zero). |
| U-DATE-01 | `computeDueDate` passes every `dueDates` vector (including leap day and year boundary). |
| U-DATE-02 | `PlannerDates.recompute` changes only `TEMPLATE`, not-done tasks with an offset; `MANUAL`, `NONE` and done tasks are untouched; applying twice is a no-op; clearing the date nulls dates. |
| U-DATE-03 | `PlannerViews` bucket boundaries with an injected `today`. |
| U-DATE-04 | The countdown uses the injected clock; a grep test fails if production code reads the system date outside `Clock`. |
| U-DATE-05 | `catchUp` moves only overdue `TEMPLATE` tasks to today and returns the previous dates for Undo. |
| U-MON-01 | `Money.parse` passes every `money.parse` and `money.reject` vector; formatting round-trips. |
| U-MON-02 | `BudgetState` passes every `budgetThresholds` case; integer maths only. |
| U-SCAN-01 | `ScanDebouncer` ignores the same payload for 1.5 s and accepts a different one immediately (fake clock). |
| U-LBL-01 | Label sheet layout: 12 per page; 120 labels → 10 pages; cell positions stay inside margins. |
| U-THM-01 | Every colour-token pair in `04_DESIGN_SYSTEM.md` §2 meets its target (≥ 7 for primary text and key actions, ≥ 4.5 elsewhere, ≥ 3 non-text) in both themes, computed from the theme. |
| U-THM-02 | The status ramp in §3 meets its text contrast in both themes and its container lightness (L\*) increases from `PREPARED` to `UNPACKED` in both themes. |
| U-THM-03 | Every person/space colour in §4 has ≥ 4.5:1 with white; the default assignment order equals the documented order (ORANGE, BLUE, PURPLE, SLATE, GREEN, RED, TEAL, PINK). |

### 2.2 ViewModel (fakes)
| Id | Behaviour |
|---|---|
| V-BOX-01 | Changing status forward-by-one calls the repository once with box update + activity entry; skip/back requires confirmation state first. |
| V-BOX-02 | Undo applies the reverse change with `source = UNDO`. |
| V-BOX-03 | Quick scan of an unnamed `PREPARED` box asks for a name and saves it with the status change. |
| V-PPL-01 | Archiving a person keeps referencing boxes resolvable ("(archived)"). |
| V-TSK-01 | Setting a date by hand sets `dueSource = MANUAL`; "use schedule" restores `TEMPLATE`. |
| V-TSK-02 | Subtasks with `,`, `||`, `##`, emoji round-trip. |
| V-BDG-01 | Deleting a category with expenses requires the "move to Miscellaneous" choice; the batch moves them. |
| V-SES-01 | Cold start restores the active move with no network (fake session store); no default move id is ever produced. |
| V-SYN-01 | `SyncState` transitions: InitialLoad → UpToDate; Offline when disconnected; Syncing while pending writes exist; AccessLost on permission-denied. |
| V-CON-01 | All ViewModels can be constructed with fakes and no Firebase classes (G30). |

### 2.3 Compose / Robolectric
| Id | Behaviour |
|---|---|
| C-NAV-01 | Back from Box Details returns to the previous screen; from a top-level tab returns to Home first, then exits. |
| C-NAV-02 | Rotation keeps the selected tab, open box id, filters and a half-typed task form. |
| C-SCN-01 | Camera permission states (not asked, denied, permanently denied, unavailable) each show the expected UI and **Type a code**. |
| C-SCN-02 | Manual entry formats input, shows the inline error for invalid/unknown codes, opens the box for valid ones. |
| C-HOM-01 | Progress card shows `6 / 10 (60%)` for the vector and "No boxes yet" for none. |
| C-STA-01 | Loading, empty, error and offline states render for Home, Boxes, Plan and Budget. |
| C-A11Y-01 | Merged semantics for list rows; icon-only buttons labelled; bottom bar items report `selected`; no clickable node is below 48 dp and every tier-1 action (`04_DESIGN_SYSTEM.md` §6) is 64 dp. |
| C-STR-01 | A lint/grep test fails on string literals in composables and on `Color(0x` outside `ui/theme`. |
| C-DEF-01 | No control exists for a deferred feature (photos, truck, reminders, receipts, export/import, guest mode). |
| C-FRM-01 | Add and edit use the same form implementation for people, spaces, tasks, categories, expenses (single composable per concept). |
| C-FNT-01 | Key screens render without clipping at 200% font scale (screenshot assertion or layout bounds). |

### 2.4 Emulator-backed instrumented
| Id | Behaviour |
|---|---|
| E-E2E-01 | User A creates a move; user B joins by code and reads A's box; user C (non-member) is denied. |
| E-E2E-02 | A box edited offline on A reaches B with exactly one activity entry per change (no duplicates). |
| E-E2E-03 | Rotating the join code makes the old code fail. |
| E-E2E-04 | Removing a member triggers the access-lost flow on that phone and leaves no data of that move. |
| E-E2E-05 | Sign out then sign in as another user: the second user sees none of the first's data (cache cleared). |
| E-E2E-06 | Kill the process after an offline write; relaunch; the write is still queued and uploads on reconnect. |
| E-E2E-07 | A fresh sign-in with no network shows "Connect to…", and a joined move opens offline from cache. |
| E-E2E-08 | Delete account in each role (sole owner, owner with others, member). |

### 2.5 Device / manual (record the result in the PR)
D-DEV-01 scan a printed label from a real PDF on the minimum and current Android versions; D-DEV-02 TalkBack walk-through (scan a box, change status, add an expense, complete a task); D-DEV-03 airplane-mode move-day script (create labels, scan, change statuses, add an expense, then reconnect); D-DEV-04 rotation and "don't keep activities"; D-DEV-05 release build with R8 smoke test; D-DEV-06 installing debug, staging and release side by side; D-DEV-07 read the key screens **outdoors in bright light** on a real phone and record whether primary text, the status chips and the primary buttons stay readable (the 7:1 margin is a judgment that this check confirms or changes); D-DEV-08 review the Home, Boxes and Budget screens in a **colour-blindness simulator** (protan, deutan, tritan) and confirm that nothing depends on colour alone.

## 3. Quality gates
- CI runs build, lint, unit and Robolectric tests on every change; instrumented tests run against the emulators when available.
- Each guardrail (`../shared/03_GUARDRAILS.md`) your change touches is listed in your report with the test that proves it.
- Coverage is not a goal; **every row above is.** Verify Gradle task names with `./gradlew tasks` instead of assuming.
