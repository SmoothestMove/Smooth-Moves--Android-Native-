# 02 — Decisions and open questions

Each row is a choice that the product brief and contract do not settle by themselves. **Build the stated default** unless it is marked "Needs owner" and blocks you; in that case ask. Keep code easy to change where a default is a guess. "Owner" means the person who commissioned the app.

**Settled** = the owner answered. **Default** = the agent proceeds. **Needs owner** = a person must answer; the default is shown so work can continue where possible.

| Id | Decision | Default (build this) | Alternatives | Status |
|---|---|---|---|---|
| D00 | Overall approach | A **fresh build** (clean-room): do not read, copy or imitate any other code, design or planning documents that may exist in this repository or its history (for example an earlier prototype); everything needed is in this folder. | — | **Settled** |
| D01 | Platform | Android native, Kotlin, Jetpack Compose. | Flutter, React Native | **Settled** |
| D02 | Data storage | Firebase Firestore is the online record; its **persistent offline cache** is the on-device store; no Room, no custom sync engine. | Local database plus custom sync | **Settled** |
| D03 | Backend | Firebase (Auth, Firestore, Functions in TypeScript, Hosting, App Check), redesigned per `backend/`. | — | **Settled** |
| D04 | Roles | Two: `OWNER` (one per move) and `MEMBER`; at most 10 members per move. | Viewer role, owner transfer | Default |
| D05 | Join code | 10 characters, server-generated, valid 30 days, rotatable; rotating cancels the old code. Typed by hand; no links. | Single-use codes; share links | Default |
| D06 | `minSdk` | 26 (Android 8.0), so `java.time` works without desugaring. | 24, with core library desugaring | Default |
| D07 | Several moves per user | Data model supports it; the UI shows a move switcher only when the user has more than one. | One move per account | Default |
| D08 | Progress denominator | All boxes, including `PREPARED` ones; `labelsReady` shown separately with "Remove unused labels". | Exclude `PREPARED` from the total | Default |
| D09 | Planner phases | A **fixed list of 11 phases** shipped in the app (not editable by users). Tasks can be added to any phase. | User-editable phases | Default |
| D10 | Starter list content | Use `shared/planner-template.v1.json` (80 tasks). | Author a new list; developer-written | **Settled** (owner: the list reflects the most common and important moving tasks) |
| D11 | Currency | One currency per move, `USD` by default, fixed once an expense exists; number formatting follows the device locale. | Per-expense currency | Default |
| D12 | Deleting | Hard delete with Undo for boxes, tasks, expenses, categories; archive for people and spaces. | Soft-delete everything and purge later | Default |
| D13 | Who re-dates the plan when the move date changes | The **client**, in one idempotent batch. | A Cloud Function trigger | Default |
| D14 | Account deletion when the user owns a move | If other members exist, ownership passes to the earliest-joined member and the user is removed; if the user is the only member, the whole move is deleted. The UI states exactly this before confirming. | Block deletion until the owner removes the others | **Needs owner** |
| D15 | Design | A fresh design system, grounded in the research in `frontend/06_DESIGN_RESEARCH.md`, and flexible layouts (`frontend/04_DESIGN_SYSTEM.md`). Layouts are free to change as long as every function listed in `frontend/03_SCREENS_AND_FUNCTIONS.md` is present and usable. | Owner supplies designs | **Settled** |
| D16 | Review and provenance of the starter list | The owner reviews the day offsets and wording before launch (the offsets were spread evenly within each phase's window by a script; nine tasks that referred to an earlier app's own features were replaced by six written for this app, and one was retitled: those seven carry `"origin": "adapted"` or `"new"`). The owner states the list was derived from a highly rated moving app (MoveAdvisor); **the owner should confirm that reusing that content is permitted** and rewrite wording if not. | Rewrite all wording independently | **Needs owner** |
| D17 | "Catch up" for a move date that is too close | Show overdue tasks as overdue; one explicit **Catch up** action moves overdue template tasks to today. | Silent compression | Default |
| D18 | App Check | Register the Play Integrity provider; **monitor** first, **enforce** once staging traffic is clean; debug builds use the debug provider. | Not used (weaker abuse protection) | Default |
| D19 | Firebase region | The owner chooses once, before the production project is created (the Firestore location cannot be changed later); use the same region for Functions. | — | **Needs owner** |
| D20 | Email verification | Not required to use the app. | Required before create/join | Needs owner (default shown) |
| D21 | Crash reporting and analytics | None in v1. If crash reporting is wanted later, decide privacy first. | Crashlytics | Default |
| D22 | Languages | English only in v1; all text in resources. | More languages | Default |
| D23 | Application id | `com.smoothmoves.app` (staging `.staging`, debug `.debug`). **If the owner wants to update an existing Play Store listing, the new app must use that listing's existing application id** (it can never be changed after publishing). | Reuse the existing id | **Needs owner** |
| D24 | Production Firebase project | A new project, created by the owner, named by the owner. | Reuse staging | **Needs owner** |
| D25 | Currency symbol / region formats | Device locale | — | Default |

## Questions agents should raise instead of guessing
1. A requirement is ambiguous or two documents conflict: this contract wins over area documents, which win over `AGENTS.md` summaries; report the conflict.
2. A task needs a library, service or permission not named in the documents: propose it with a one-paragraph justification; do not add it silently.
3. A task needs a secret, a console action, or a paid feature: stop and ask; never invent credentials.
4. A document describes something you cannot make work (for example an API that has changed): say so and propose the smallest alternative.
