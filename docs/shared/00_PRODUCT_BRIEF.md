# 00 — Product brief

Read this first. It assumes you know nothing about Smooth Moves.

## 1. What the product is

**Smooth Moves** is an Android app for people who move house **without hiring a moving company**. A household uses it to:

1. **Label and track boxes.** Each box gets a printed QR label (sets of 9 in a 3×3 grid with the owner member's prominent palette colour) using its owner member's unique initials and sequential box number (e.g. `JK-01`, `JK-02`), optional exterior box icon photo, contents photo, and free-text staging and destination locations. Scanning a label (or typing its code) records that the box was packed, loaded onto the truck, unloaded off the truck, delivered to its room, or unpacked.
2. **Share the work with role separation.** Co-managing household **Members** join via a dedicated Member Move Code (confirming their Member identity on the Roster or joining as a new Member), while day-of **Helpers** join via an independent Helper Join Code with access restricted to their assigned tasks/boxes and QR status scanning.
3. **Follow a dated plan.** The user enters their move date once; a checklist of common moving tasks is scheduled relative to that date.
4. **Watch spending.** A total budget, categories, and expenses, with a warning as spending approaches the budget.

The product exists to **reduce stress and mental load** during a stressful, physical, time-pressured activity.

## 2. Who uses it, and in what conditions

| Situation | What it means for the design |
|---|---|
| Hands full (carrying boxes, holding tape) | One-handed use, big tap targets, very few taps for the frequent action (scan → status change). |
| Poor or no signal (basements, trucks, empty houses) | **Every everyday action must work offline** and sync later without the user doing anything. |
| Several helpers at once | Live shared data; no one overwrites another person's work. |
| Stressed, hurried, interrupted | Never lose data; never show a false success; confirm or offer **Undo** for destructive actions; remember where the user was after interruptions (rotation, phone call, app killed). |
| Not technical | Plain words, no jargon, helpful empty states. |
| Mixed ages and abilities | Large text support, strong contrast, labelled controls, screen-reader support. |

## 3. The idea in one picture

```
Account (signed-in person, with displayName + initials)
  └─ belongs to one or more MOVES (one OWNER, co-managing MEMBERS via Roster, and HELPERS)
       ├─ Roster       (Member slots pre-created by the Owner, claimed via Member Move Code)
       ├─ People       (Members and Helpers boxes and tasks can be assigned to)
       ├─ Spaces       (rooms/areas, each with its own unique room icon: kitchen, garage, ...)
       ├─ Boxes        (each has a QR label + initials-sequence code like JK-01, status, items, person, space)
       │    └─ Activity (an unchangeable log of box status changes and critical move-date changes)
       ├─ Tasks        (the planner checklist, dated from the move date)
       └─ Budget       (a total, categories, expenses; visible only to Owner and Members)
```

## 4. Version 1 scope

Everything below is **in**. Section and screen detail is in `frontend/02_FEATURE_SPECS.md` and `frontend/03_SCREENS_AND_FUNCTIONS.md`; stored data in `01_DATA_CONTRACT.md`.

| Id | Capability | Outcome in one line |
|---|---|---|
| **S1** | **Real QR codes, scanning and manual entry** | Every box has a QR (`SM1-JK-01`) that really scans and a per-member sequential code (`JK-01`) that works when the camera cannot. Labels can be printed on a sheet (PDF). |
| **S2** | **People and Spaces** | Separate co-managing Members and Helpers; give every room/space its own unique icon; archive instead of deleting so references never dangle. |
| **S3** | **Collaboration** | Create a move with an optional Member Roster and two independent codes (Member Move Code & Helper Join Code); Owner and Members co-manage; Helpers access assigned items and QR scanning. |
| **S4** | **Box progress** | Boxes move through a fixed status pipeline with an activity log; Dashboard shows progress, concise last-5 activity rows, and obvious Critical Event alerts (move date changes, overdue tasks). |
| **S5** | **Move date and smart planner** | The move date is saved; the planner's tasks get due dates from it and re-date when it changes; views by phase and by date. |
| **S6** | **Budget** | A total budget with Blank or Calculated (Short-Distance Local / Long-Distance) presets, categories, and expenses in exact money; warnings at 80% and 100%. |
| **A** | **Accounts and settings** (supporting) | Sign in with email or Google, sign out, delete account (in the app and on a web page), see/copy/rotate the join code. |

## 5. Not in version 1 (do not build, do not show placeholders)

Truck-load layout map · task reminders and push notifications · receipt photos or text recognition · data export/backup and imports from other apps · fragile/weight data on boxes · an onboarding carousel, "missions" or badges · iOS or web app · transferring move ownership · deep links or share links (typed codes are enough) · a guest mode with no account.

If a deferred feature is wanted later it gets its own spec first. Do **not** leave buttons, settings, or screens for features that do not exist.

## 6. Roles

| Role | Can |
|---|---|
| **Owner** (exactly one per move; the creator) | Everything a Member can, plus delete the move, manage the Member Roster, rotate the Member Move Code and Helper Join Code, and remove Members or Helpers. Cannot leave without deleting the move. |
| **Member** (joins via Member Move Code and claims a Roster slot) | Co-manage the move on equal footing: read and write all boxes, tasks, budget items, categories, people, spaces, move name, and move date; view join codes; leave the move. |
| **Helper** (joins via Helper Join Code) | View only tasks and boxes assigned to them; update status/subtasks on their assigned tasks; scan any box QR code (or enter its code) to confirm/advance box status; leave the move. Cannot view Budget or create/edit/delete boxes, tasks, people, spaces, or move settings. |

## 7. Platform and fixed technology choices

| Choice | Value |
|---|---|
| Platform | Android native; Kotlin; Jetpack Compose; Material 3. Phones first (tablets must not break). |
| Android versions | `minSdk 26` (default; decision D06), `targetSdk` = the current Google Play requirement (36 at the time of writing; check Play policy before release). |
| Backend | Firebase: Authentication, Cloud Firestore, Cloud Functions (TypeScript), Hosting, App Check. **No Cloud Storage** in v1. |
| Local data | **Firestore's own persistent offline cache.** No second database, no hand-written sync engine. |
| Account | Required (email/password or Google). |
| Scanning | CameraX + ML Kit barcode scanning. QR generation: ZXing core. |
| Environments | Local emulators, a staging Firebase project, a production Firebase project. They never share data. |
| Languages | English first; every string in resource files so translation is possible later. |

## 8. Quality bar (applies to everything)

1. **Offline first.** Everything except sign-in, creating/joining a move, and deleting an account works with no network and syncs later.
2. **No silent data loss.** A change is durable on the phone before the UI says it is saved; sync conflicts never discard someone's work silently.
3. **Honesty.** The UI never reports something that did not happen; no simulated or placeholder features.
4. **Privacy by default.** No home addresses in the data model, no analytics or advertising SDKs, nothing sent to third parties except Firebase. Collect the minimum.
5. **Accessibility.** Contrast ≥ 4.5:1 for text (≥ 7:1 for primary text and key actions, as a margin for glare), targets ≥ 48 dp with 64 dp for frequently repeated actions, never colour alone, labelled controls, support for 200% font size and screen readers. The evidence behind the design choices is in `frontend/06_DESIGN_RESEARCH.md`.
6. **Small and simple.** Few dependencies, small files, one way of doing each thing; see `03_GUARDRAILS.md`.
7. **Proven.** Every rule in these documents has an automated test (`backend/02_RULES_AND_TESTS.md`, `frontend/05_TEST_PLAN.md`), or an explicit note that it needs a device.

## 9. Words used in these documents

See `../GLOSSARY.md`. Always use those terms in code, UI text and docs.
