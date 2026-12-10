# 03 — Screens and their required functions

**How to read this.** The owner's rule: *page layout is malleable, provided every necessary function is designed, available, and usable.* Each screen below lists **required functions** (`F-…` ids, which tests reference) and the **states** it must handle. The "suggested layout" is a starting point you may change freely (merge screens, use sheets instead of pages, reorder) as long as every function remains reachable in **at most 3 taps from Home**, frequent functions in 1–2, and the accessibility rules in `04_DESIGN_SYSTEM.md` hold. Behaviour is defined in `02_FEATURE_SPECS.md`.

**Global elements.** Bottom navigation (5 destinations: Home, Boxes, Scan, Plan, Budget) on top-level screens; a top bar with the move name, the **sync chip** (F-GLB-1) and an account/menu entry (F-GLB-2); an Undo snackbar host (F-GLB-3); a write-failure snackbar (F-GLB-4). A move switcher appears only with more than one move (F-GLB-5).

## 1. Startup and session
| Screen | Required functions | States |
|---|---|---|
| **Session restore** | F-SES-1 restore signed-in user and active move with no network; F-SES-2 route to Sign-in, Choose a move, or Home | Loading only (brief) |

## 2. Sign in and account creation
| Functions | Notes |
|---|---|
| F-AUTH-1 email + password sign-in · F-AUTH-2 Google sign-in (with Google G logo) · F-AUTH-3 create account (display name, unique initials 1–3 chars, email, password ≥ 8 chars with show/hide toggle & strength hint, optional move code that confirms Member identity and enters the move directly without showing Create/Join Move again) · F-AUTH-4 forgot password (neutral message) · F-AUTH-5 link to privacy policy · F-AUTH-6 inline validation | States: idle, submitting (button disabled, progress), confirming member identity, error (specific, plain words), offline ("You need a connection to sign in"). |

## 3. Choose a move
| Functions | Notes |
|---|---|
| F-MOV-1 list my moves (name, role, move date) · F-MOV-2 create a move (name, optional date) · F-MOV-3 join with a code (formatting, tolerant) · F-MOV-4 sign out · F-MOV-5 open an existing move | States: empty (only Create/Join), offline (create/join disabled with explanation, list still works from cache), submitting, error (generic wording for bad code). |

## 4. Home (dashboard)
| Functions | Notes |
|---|---|
| F-HOME-1 move name + countdown ("N days to go" / "Set your move date") · F-HOME-2 milestone progress (Packed/Loaded/Unloaded/Delivered/Unpacked: `n/planned`, %, bar) · F-HOME-3 **Labels ready** chip + "Remove unused labels" · F-HOME-4 breakdown by person and by space (expandable, with unique room icons) · F-HOME-5 concise recent activity (last 5 items + pinned Critical Events for move date changes & overdue tasks) · F-HOME-6 budget summary card (Owner/Member only) · F-HOME-7 next tasks (overdue and next 3 due) with quick-complete · F-HOME-8 quick actions: Scan, Add box, Make labels | States: empty ("No boxes yet" with Make labels / Add box), loading ("Downloading your move…"), offline chip, Helper restricted view (assigned tasks/boxes + Scan only). |

## 5. Boxes
| Screen | Required functions | States |
|---|---|---|
| **Boxes list** | F-BOX-1 list with exterior icon thumbnail, name, short code, status chip (text+icon), person, space, staging/destination location · F-BOX-2 search (name/code) · F-BOX-3 filter by status/person/space · F-BOX-4 sort (newest, name) · F-BOX-5 add a box · F-BOX-6 find by code (manual entry) · F-BOX-7 make labels (S1) · F-BOX-8 row actions: advance status, delete (Undo) | empty ("No boxes yet…"), no results, loading |
| **Box details** | F-BXD-1 name, notes, free-text staging location & destination location · F-BXD-2 QR (large) + formatted code + Copy · F-BXD-3 6-step status control (`PREPARED → PACKED → LOADED → UNLOADED → DELIVERED → UNPACKED`; advance; change with confirmation when skipping/going back) · F-BXD-4 person and space pickers (with Add new) · F-BXD-5 items list (add/edit/remove) · F-BXD-6 history (activity entries) · F-BXD-7 delete (Undo) · F-BXD-8 duplicate-code warning when applicable · F-BXD-9 capture/pick exterior box icon photo & contents photo (first-scan setup & edit) | not found (box deleted elsewhere → message + back), saving offline note |
| **Add box / Make labels** | F-LAB-1 quick add (name, person, space) · F-LAB-2 choose label count in sets of 9 (9/18/27/custom 1–120) and Member/space · F-LAB-3 generate 3×3 Member-coloured PDF with progress · F-LAB-4 Open and Share the PDF · F-LAB-5 preview of how many pages | generating, success, error ("Couldn't create the PDF" + retry) |

## 6. Scan
| Functions | Notes |
|---|---|
| F-SCN-1 live camera scan with framing guide · F-SCN-2 torch toggle where available · F-SCN-3 mode switch: **Look up** / **Move forward** · F-SCN-4 result banner + haptic, same-code cooldown 1.5 s · F-SCN-5 "not a Smooth Moves label" and "no box with this code" messages · F-SCN-6 **Type a code** (always visible) · F-SCN-7 name dialog when moving an unnamed `PREPARED` box · F-SCN-8 permission flow (explain → ask → denied → permanently denied: Open settings) · F-SCN-9 undo of the last status change | States: permission not asked / denied / permanently denied / camera unavailable (all offer Type a code), scanning, result. Works offline. |

## 7. People and Spaces
| Functions | Notes |
|---|---|
| F-PPL-1 two tabs (People, Spaces) · F-PPL-2 add/edit via one shared form (name, initials, colour, space kind) · F-PPL-3 archive with Undo, "Show archived", Restore · F-PPL-4 counts of assigned boxes/tasks · F-PPL-5 duplicate-name warning · F-PPL-6 "this is me" link (people) | Empty states explain the purpose and offer Add. |

## 8. Plan (planner)
| Screen | Required functions | States |
|---|---|---|
| **Plan** | F-PLN-1 move-date banner/card (set/change) · F-PLN-2 countdown · F-PLN-3 view toggle **By phase / By date** · F-PLN-4 search across all tasks · F-PLN-5 filter by person and open/done · F-PLN-6 quick complete checkbox (48 dp) · F-PLN-7 **Update N task dates?** prompt after a date change, with Undo · F-PLN-8 **Catch up** banner and action · F-PLN-9 add task | no date, no tasks match, loading |
| **Task form** (one form for add and edit) | F-TSK-1 title, description · F-TSK-2 phase, priority, status · F-TSK-3 due date with "Auto-dated from your move date" / Set my own date / Use move-date schedule · F-TSK-4 assigned person · F-TSK-5 subtasks list · F-TSK-6 delete with Undo · F-TSK-7 draft survives rotation/process death | validation errors inline |

## 9. Budget
| Screen | Required functions | States |
|---|---|---|
| **Budget** | F-BDG-1 total, spent, remaining · F-BDG-2 state banner (OK/WARNING/OVER) · F-BDG-3 set/change total with Blank or Calculated (Short / Long Distance) presets (dismissible card) · F-BDG-4 category list with spent vs planned (bar + text) · F-BDG-5 add/edit category (shared form), delete with the "move expenses" option, Undo · F-BDG-6 expenses list grouped by date, search, category filter · F-BDG-7 add/edit expense (shared form; default date today; last-used category) · F-BDG-8 delete expense (Undo) · F-BDG-9 optional spending-by-category chart with a text alternative | no total set, no expenses, over budget |

## 10. Move settings
| Functions | Notes |
|---|---|
| F-SET-1 rename move · F-SET-2 set/clear move date · F-SET-3 currency (read-only once an expense exists) · F-SET-4 **Join code** (owner): show, Copy, Share (text), expiry, Generate new (confirm) · F-SET-5 members list with roles and "(you)" · F-SET-6 owner: Remove member (confirm) · F-SET-7 member: Leave move (confirm) · F-SET-8 owner: Delete move (type the move's name) · F-SET-9 switch move | Offline: actions needing the server explain themselves. |

## 11. Account
| Functions | Notes |
|---|---|
| F-ACC-1 display name (edit) · F-ACC-2 sign out (clears the device cache) · F-ACC-3 **Delete account** (explains D14 behaviour, requires recent sign-in, confirms, clears cache) · F-ACC-4 privacy policy link · F-ACC-5 app version and build variant (debug/staging only) | |

## 12. Traceability
`../frontend/05_TEST_PLAN.md` references these ids. Every function above must be reachable in the shipped app and covered by at least one test or a device-test note; a function missing from the app, or a control in the app with no function here, is a defect (G19, G21).
