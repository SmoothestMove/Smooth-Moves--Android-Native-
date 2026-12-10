# Smooth Moves — development docs for AI agents

These documents let AI coding agents build **Smooth Moves** from scratch: an Android app for people moving house without a moving company, with a Firebase backend. The **backend** and the **app** are built separately by two agents who meet only at a written contract. Nothing here assumes you have seen any earlier version of the app; a fresh start is deliberate (see `AGENTS.md`, "Clean-room rule").

**What was decided by the owner:** Android native (Kotlin + Jetpack Compose) · Firebase as the online record, with Firestore's own offline cache and sync (no separate local database) · scope: real QR codes with manual entry, people and spaces, collaboration, box progress, a saved move date with a smart planner, and a budget · a fresh design with flexible layouts · a starter task list the owner provided. Everything else is a default in `shared/02_DECISIONS.md`.

## Reading order

| #   | File                                                                                                                                                                                                        | Why                                         |
| --- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------- |
| 1   | `GLOSSARY.md`                                                                                                                                                                                               | The words used everywhere                   |
| 2   | `shared/00_PRODUCT_BRIEF.md`                                                                                                                                                                                | What and why; what is in v1 and what is not |
| 3   | `shared/01_DATA_CONTRACT.md`                                                                                                                                                                                | The data both sides obey                    |
| 4   | `shared/02_DECISIONS.md`                                                                                                                                                                                    | Defaults and open owner decisions           |
| 5   | `shared/03_GUARDRAILS.md`                                                                                                                                                                                   | Failure modes to design out                 |
| 6a  | `backend/AGENTS.md` → `01_BACKEND_SPEC.md` → `02_RULES_AND_TESTS.md`                                                                                                                                        | Backend agent                               |
| 6b  | `frontend/AGENTS.md` → `01_ARCHITECTURE.md` → `02_FEATURE_SPECS.md` → `03_SCREENS_AND_FUNCTIONS.md` → `04_DESIGN_SYSTEM.md` → `05_TEST_PLAN.md` (+ `06_DESIGN_RESEARCH.md`, the evidence behind the design) | App agent                                   |
| 7   | `AGENT_SKILLS.md`                                                                                                                                                                                           | Optional skills and tools                   |

## Before work starts: owner actions

Agents cannot do these; some block work (see `shared/02_DECISIONS.md`):

1. **D19** Choose the Firebase region before creating the production project (the Firestore location cannot be changed later).
2. **D24 / D23** Create the production Firebase project; decide the Android application id (it cannot change after publishing; if updating an existing Play listing, use that listing's id).
3. **D16** Review the starter task list: wording, priorities, and the day offsets (spread evenly inside each phase by a script). Confirm that reusing the list's content is permitted (the owner states it was derived from MoveAdvisor).
4. **D14** Confirm what happens to a move when its owner deletes their account.
5. Per build variant, register the Android app in the right Firebase project with the **debug, upload and Play-signing SHA fingerprints**, and give each variant's `google-services.json` to the app agent. Without this, Google sign-in cannot work outside debug builds.
6. Publish a privacy policy and, for the Play listing, the account-deletion web page URL (the backend agent builds the page).
7. Set billing alerts on each Firebase project; restrict the Android API key in Google Cloud.

## Working in parallel

1. **Freeze the contract.** Any change is made to `shared/01_DATA_CONTRACT.md` by the owner (or with approval), then both agents adapt.
2. **Backend agent** builds `backend/`, proving it with the emulator test suite. Its first deliverable is `firebase.json` + rules + rules tests, so the app agent can run against emulators.
3. **App agent** can do milestones F0 and F1 (scaffold, pure logic) with no backend; F2 onward needs the Emulator Suite configuration from the backend agent, or fakes.
4. **Shared test data:** `shared/test-vectors.json` and `shared/planner-template.v1.json` are copied into each side's tests; do not edit the copies independently.
5. **Integration checkpoint:** the emulator-backed tests in `frontend/05_TEST_PLAN.md` §2.4 (create/join/deny/offline/sign-out) run with both halves present. Do not call the work done before they pass or you have explained why they could not run.
6. **Report format (both agents):** files created or changed; tests added and their results; assumptions; deviations from the docs with reasons; what could not be run (device, camera, emulator, Firebase project); owner actions still needed; open questions.

## Kickoff prompts (paste into any agent that reads `AGENTS.md`)

**Backend:** ".Read `docs/AGENTS.md`, then follow `docs/backend/AGENTS.md`. Build the backend described in `docs/backend/01_BACKEND_SPEC.md`, proven by the tests in `docs/backend/02_RULES_AND_TESTS.md`, using the contract in `docs/shared/01_DATA_CONTRACT.md`. Create `backend/` as a new folder at the repository root (the documentation lives in `docs/`; do not put code there). Do not edit anything else, including `docs/` and `android/`. Start with emulator setup, `firestore.rules` and rules tests; then the functions. Report as described in `docs/README.md`"

**App:** "Read `docs/AGENTS.md`, then follow `docs/frontend/AGENTS.md`. Build the Android app from scratch in a new `android/` folder at the repository root, using `docs/frontend/01_ARCHITECTURE.md` through `docs/frontend/05_TEST_PLAN.md` and the contract in `docs/shared/01_DATA_CONTRACT.md`. Work one milestone at a time starting with F0; stop after each milestone and report. Do not edit `backend/` or `docs/`."

## Known limits of these documents

- Written without building or running anything. Library and service details are marked **[verify]** where they depend on current behaviour; check current documentation and prove each with a small test.
- The starter task list was taken from the owner's existing list; nine tasks that referred to an earlier app's own features were replaced by six written for this app, and one was retitled (those seven carry `origin: adapted` or `new`); the owner reviews all of it (D16).
- Defaults, not owner decisions, are used for roles, code lifetime, and similar points (see `shared/02_DECISIONS.md`).
- Skills and commands were researched on 2026-12-02 and may have changed.
