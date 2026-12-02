# Glossary

Use these exact terms in code, UI text and documents. Terms are listed alphabetically.

| Term | Meaning |
|---|---|
| **Account** | A person's sign-in (email/password or Google) managed by Firebase Authentication. |
| **Activity entry** | One unchangeable log line saying a box changed status: from, to, who, when, how. Stored in `moves/{id}/activity`. |
| **App Check** | A Firebase feature that checks requests come from the genuine app (Play Integrity on Android). |
| **Archive** | Hide a person or space without deleting it, so things that refer to it still make sense. |
| **Batch (`WriteBatch`)** | Several Firestore writes that succeed or fail together; also work offline. Preferred over transactions, which fail offline. |
| **Box** | A physical moving box with a QR label and a short code. |
| **Cache (offline cache)** | Firestore's on-device copy of data the app has loaded. It lets the app work with no network and uploads queued writes later. |
| **Callable function** | A Firebase Cloud Function the app calls by name (create/join a move, delete an account…). Needs network. |
| **Catch up** | The explicit action that moves overdue template tasks to today when the move date is close. |
| **Contract** | `shared/01_DATA_CONTRACT.md`: the single definition of stored data that backend and app both obey. |
| **Crockford base32** | A 32-character alphabet without confusable letters: `0123456789ABCDEFGHJKMNPQRSTVWXYZ`. |
| **Due offset (`dueOffsetDays`)** | A task's day distance from the move date (negative before, 0 move day, positive after). |
| **Due source** | `TEMPLATE` (automatically dated), `MANUAL` (the user chose), `NONE` (no date). |
| **Emulator Suite** | Firebase's local test copies of Auth, Firestore, Functions and Hosting. |
| **Guardrail (G#)** | A numbered rule in `shared/03_GUARDRAILS.md` that prevents a known failure. |
| **Join code** | The 10-character code a person types to ask to join a move. Server-generated, expires, can be rotated. |
| **Labels ready** | The number of boxes still in `PREPARED` status (printed or planned labels not yet used). |
| **Member** | A signed-in person who belongs to a move (including the owner). |
| **Milestone** | One of Packed, Loaded, Delivered, Unpacked: progress measured across boxes. |
| **Minor units** | Money as an integer of the smallest unit (cents). 12.34 USD is `1234`. |
| **Move** | One relocation: a shared workspace with members and data, identified by `moveId`. |
| **Move date** | The day of the move, stored as `YYYY-MM-DD` on the move. Drives task due dates. |
| **Owner** | The one member who created the move and manages it (rename, delete, join code, members). Not the same as a *Person*. |
| **Person** | A helper that boxes and tasks can be assigned to (collection `people`). May or may not be a member. |
| **Phase** | One of 11 fixed stages of the plan (Get Set Up … Post-Move). Not stored; a fixed list in the app. |
| **Planner / Plan** | The task checklist tab and its logic. |
| **Quick scan / Move forward mode** | Scanning a label advances that box by one status step. |
| **QR payload** | The text inside a label's QR code: `SM1-` + the 8-character short code. |
| **Rules (security rules)** | Server-side Firestore rules that decide who may read or write what. |
| **Seeding** | Creating a new move's starter tasks, categories and spaces from the template, with fixed ids. |
| **Short code** | A box's 8-character code, shown `K7M2-QD4X`; the typed alternative to scanning. |
| **Space** | A room or area (kitchen, garage…) that boxes are destined for (collection `spaces`). |
| **Status** | A box's stage: `PREPARED → PACKED → LOADED → DELIVERED → UNPACKED`. |
| **Sync chip / Sync state** | The small indicator showing Downloading / Offline / Syncing / Up to date. |
| **Template (planner template)** | `shared/planner-template.v1.json`: the starter tasks, phases, categories and spaces. |
| **Template task** | A task seeded from the template (id `tpl-<key>`). |
| **Undo** | A snackbar for ≥ 8 s after a destructive or status change that reverses it. |
| **v1** | The first release; scope in `shared/00_PRODUCT_BRIEF.md`. |
| **Verify (`[verify]`)** | A marker meaning "depends on current library or service behaviour; check the current documentation and prove it with a small test". |
