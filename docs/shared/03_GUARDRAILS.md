# 03 — Guardrails: failure modes to design out

A previous prototype of this product was reviewed and had the problems below. You do not need to know anything about it. Each rule says **what to do**, **why**, and **how it is checked**. These rules apply to both the backend and the front end unless marked. Breaking one needs the owner's written approval.

## A. Identity, access and sessions
| # | Rule | Why | Checked by |
|---|---|---|---|
| G1 | The active move is a **persisted** setting (DataStore) restored on every start. **No code path may fall back to a shared default move id.** | If the active move is lost on restart and a default is used, different users' data ends up in the same bucket. | Test: kill and restart → same move; grep: no constant move id. |
| G2 | Access is **membership-based and enforced on the server** (security rules + functions). `request.auth != null` is never enough. A move code is a way to *request* membership, never the key to the data. | Anyone signed in could otherwise read any move whose id they guess. | Rules tests R-AUTH-* (`backend/02_RULES_AND_TESTS.md`). |
| G3 | On sign-out, leaving a move, or losing access, **the device's cached data for that account is cleared** (terminate and clear the Firestore persistence) before another account can sign in. | The next person on a shared phone must not see the previous person's move. | Instrumented test: sign out/in as another user → empty. |
| G4 | Join codes come from a cryptographic random source on the server, are ≥ 50 bits, expire, can be rotated, and failed attempts are throttled. | Short or guessable codes can be brute-forced. | Function tests F-JOIN-*. |
| G5 | Never trust the client for roles, membership, or protected fields; the server owns them. | A modified client could grant itself access. | Rules tests R-MOVE-*, R-AUTH-11. |

## B. Data correctness
| # | Rule | Why | Checked by |
|---|---|---|---|
| G6 | **Firestore document IDs are random UUIDs** (or the fixed seeded ids in the contract). Never derive a Firestore document ID from names, initials, counters, or "next number". Human-facing box codes (`JK-01`) live in `boxes/{boxId}.shortCode` using per-member unique initials. | Two offline phones generated the same document ID and one silently overwrote the other. | Unit: id generator; contract invariant 10. |
| G7 | **Money is integer minor units.** Parse and format with the device locale. Reject ≤ 0 expenses and too many decimals. | Floating-point money drifts and locale-specific input (`1.234,50`) was misread. | `test-vectors.json → money`. |
| G8 | **Calendar dates are `YYYY-MM-DD` strings**, one representation everywhere. **"Today" always comes from an injectable clock**, never a constant. | A hard-coded "today" froze a countdown; three date formats caused drift. | Unit tests with a fake clock. |
| G9 | **One canonical spelling for every enum** (UPPER_SNAKE_CASE). Parsing is tolerant; writing is canonical. | `PACKED` and `Packed` coexisted, so counts read 0 and badges showed "Unknown". | Contract invariant 8; unit tests. |
| G10 | A change to several documents is **one batch** (status change + activity entry). No partial states. | A box could say LOADED while the log said otherwise. | Contract invariant 2. |
| G11 | Lists, checklists and nested data are **structured fields** (arrays of objects), never strings joined by a delimiter. | Commas or `##` typed by a user corrupted the data. | Round-trip tests with hostile text. |
| G12 | Things other documents refer to (people, spaces) are **archived, never deleted**; the UI shows "(archived)". References never dangle. | Deleting a person left boxes pointing at nothing. | Test: archive then render. |
| G13 | Seeded data uses **fixed ids** so seeding twice is a no-op; **no personal names or real people are ever seeded.** | Duplicated starter tasks and a developer's name appearing in users' data. | Contract invariant 4. |
| G14 | Update only changed fields (`update(map)`), not whole documents. | Whole-document writes let one phone erase another's edit. | Sync tests. |

## C. Offline and sync
| # | Rule | Why | Checked by |
|---|---|---|---|
| G15 | **Never block the UI waiting for the server.** Writes return immediately; Firestore queues them offline. Show a small sync state (offline / syncing / up to date). | Frictionless use on moving day. | Instrumented test in airplane mode. |
| G16 | No client transactions (they fail offline); use batches. | Same. | Code review rule. |
| G17 | Treat the cache as a **cache**: first load of a move needs a network; show "Downloading your move…" until the first server snapshot arrives. | Otherwise a freshly joined phone looks empty. | UI test of the loading state. |
| G18 | A permission-denied error from the server means access was lost: stop listening, tell the user once, clear the cache, return to the move list. Do not retry forever. | Silent failure and battery drain. | Emulator test: remove member. |

## D. Honesty and scope
| # | Rule | Why | Checked by |
|---|---|---|---|
| G19 | **No simulated or placeholder features.** If it is not built, it is not in the UI: no "coming soon", no fake success, no dummy data labelled as real. | Users trusted a "backup" and a "receipt scan" that did nothing. | Review checklist; UI test: no deferred-feature controls. |
| G20 | A success message appears only after the data is durable (locally). While offline say "Saved. Will sync when online." | False confirmations. | UI tests. |
| G21 | Do not add settings, options or fields "just in case". Everything in the UI maps to a requirement in these documents. | Unused options accumulated. | Review. |

## E. Usability and accessibility
| # | Rule | Why | Checked by |
|---|---|---|---|
| G22 | **Destructive actions are undoable** (Undo for ≥ 8 s) or confirmed by name when irreversible (leave/remove/delete move, delete account). | One-tap deletes with a tiny target next to an edit button. | UI tests. |
| G23 | System **Back** always goes up one level and never exits from a detail screen. Selected tab, open item and half-typed forms survive rotation, process death and interruptions. | Back closed the app and rotation lost work. | UI tests C-NAV-*. |
| G24 | Camera permission is requested **at the moment of use** with a plain explanation, and **every camera feature has a non-camera path** (manual code entry). | A denied camera was a dead end. | UI tests. |
| G25 | No hard-coded colours, sizes, or text in screens. Only theme tokens and `strings.xml`. | Hundreds of literals made consistency and translation impossible. | Lint/grep test. |
| G26 | Meaning is never conveyed by colour alone; text sizes ≥ 12 sp; contrast ≥ 4.5:1 (≥ 7:1 for primary text and key actions); targets ≥ 48 dp, 64 dp for frequently repeated actions; large-font and screen-reader support. | Contrast failures, tiny text and unlabeled icons. | Accessibility checks; manual TalkBack pass. |

## F. Code health
| # | Rule | Why | Checked by |
|---|---|---|---|
| G27 | **One composable per concept.** The same form is used for "add" and "edit". No copy-pasted dialogs. | Two ~1,000-line copies of one form drifted apart. | Review. |
| G28 | Size limits as a review rule: functions ≲ 60 lines, composables ≲ 150 lines, files ≲ 400 lines. Split by responsibility, not to satisfy a number. | A single 3,000-line screen was unmaintainable. | Review. |
| G29 | **Dependency budget.** Only the libraries named in `frontend/01_ARCHITECTURE.md` §6 and `backend/01_BACKEND_SPEC.md` §2. Adding one needs a one-sentence justification. Remove anything that is not imported. | Eight libraries were declared and never used; large icon packs inflate the app. | Dependency report in CI. |
| G30 | Logic lives in plain Kotlin/TypeScript functions with unit tests; UI code calls them. View-models are built with fakes in tests (no Firebase needed). | The core logic could not be tested. | Test plan. |
| G31 | No dead code, TODO-without-ticket, commented-out code, template/example tests or sample resources. | Stale code and a failing template test shipped. | Review. |
| G32 | Docs in the repository describe only what exists. A README is kept accurate. | Old documents contradicted the code. | Review. |

## G. Privacy, security and release
| # | Rule | Why | Checked by |
|---|---|---|---|
| G33 | No analytics, ads, or third-party SDKs besides Firebase. No home addresses or contact details in the data model. QR images are generated **on the device** (no web QR services). | Privacy and offline operation. | Dependency budget. |
| G34 | No secrets, keystores, service-account keys or `.env` files in the repository. Use environment variables or CI secrets. | Exposure. | CI secret scan. |
| G35 | Logs never contain codes, names, free text or ids of other users. | Privacy. | Review; release build strips debug logging. |
| G36 | Release builds use **code shrinking (R8)**, and the release variant is tested. Backups: `allowBackup="false"` (or explicit exclude rules). | Debug-grade release builds and unintended backups of data. | Release smoke test. |
| G37 | Each environment is a **separate Firebase project**; the app verifies at build time that a variant's config matches its environment. Account deletion exists **inside the app and on a web page**, and the privacy policy matches what is collected. | Production pointing at test data; store requirement. | Gradle check; checklist. |
| G38 | Any export or share feature (label PDF) writes only the user's own data, escapes text it embeds, opens via the system share sheet, and works on every supported Android version. | Crashes on older versions and injection through exported text. | Device tests on min and current SDK. |

## How to use this list
Treat it as a pre-merge checklist. In your report for each milestone, list the rules that your change touches and the test that proves each.
