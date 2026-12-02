# 00 — Product brief

Read this first. It assumes you know nothing about Smooth Moves.

## 1. What the product is

**Smooth Moves** is an Android app for people who move house **without hiring a moving company**. A household uses it to:

1. **Label and track boxes.** Each box gets a printed QR label. Scanning a label (or typing its short code) records that the box was packed, loaded onto the truck, delivered, or unpacked.
2. **Share the work.** Several people (family, friends) join the same "move" with a code and see the same live data, even when their phones are offline.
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
Account (signed-in person)
  └─ belongs to one or more MOVES (a shared workspace; one OWNER, up to 9 MEMBERS)
       ├─ People       (helpers boxes and tasks can be assigned to)
       ├─ Spaces       (rooms/areas: kitchen, garage, ...)
       ├─ Boxes        (each has a QR label + short code, a status, items, a person, a destination space)
       │    └─ Activity (an unchangeable log: "Box X moved from PACKED to LOADED by Sam at 10:42")
       ├─ Tasks        (the planner checklist, dated from the move date)
       └─ Budget       (a total, categories, expenses)
```

## 4. Version 1 scope

Everything below is **in**. Section and screen detail is in `frontend/02_FEATURE_SPECS.md` and `frontend/03_SCREENS_AND_FUNCTIONS.md`; stored data in `01_DATA_CONTRACT.md`.

| Id | Capability | Outcome in one line |
|---|---|---|
| **S1** | **Real QR codes, scanning and manual entry** | Every box has a QR that really scans and a short typed code that works when the camera cannot. Labels can be printed on a sheet (PDF). |
| **S2** | **People and Spaces** | Add, edit, archive and pick helpers and rooms everywhere; nothing ever points at something that no longer exists. |
| **S3** | **Collaboration** | Create a move or join one with a code; all members share one live, offline-capable data set; the owner manages members and the code. |
| **S4** | **Box progress** | Boxes move through a fixed status pipeline with an activity log; a dashboard shows correct, explainable progress per milestone, per person, per space. |
| **S5** | **Move date and smart planner** | The move date is saved; the planner's tasks get due dates from it and re-date when it changes; views by phase and by date. |
| **S6** | **Budget** | A total budget, categories, and expenses in exact money; warnings at 80% and 100%. |
| **A** | **Accounts and settings** (supporting) | Sign in with email or Google, sign out, delete account (in the app and on a web page), see/copy/rotate the join code. |

## 5. Not in version 1 (do not build, do not show placeholders)

Box photos · truck-load layout map · task reminders and push notifications · receipt photos or text recognition · data export/backup and imports from other apps · fragile/weight data on boxes · an onboarding carousel, "missions" or badges · iOS or web app · transferring move ownership · read-only member role · deep links or share links (a typed join code is enough) · a guest mode with no account.

If a deferred feature is wanted later it gets its own spec first. Do **not** leave buttons, settings, or screens for features that do not exist.

## 6. Roles

| Role | Can |
|---|---|
| **Owner** (exactly one per move; the creator) | Everything a member can, plus rename or delete the move, rotate the join code, remove members. Cannot leave without deleting the move (ownership transfer is out of scope). |
| **Member** | Read and write all data of the move; leave the move. |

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
