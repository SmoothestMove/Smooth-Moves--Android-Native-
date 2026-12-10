# 02 — Feature specs (front end)

For each capability in the v1 scope (`../shared/00_PRODUCT_BRIEF.md` §4): goal, behaviour, rules, edge cases, and **acceptance criteria** in Given/When/Then form. Data shapes, enums, formulas and codes are in `../shared/01_DATA_CONTRACT.md`; screens and their required functions in `03_SCREENS_AND_FUNCTIONS.md`; look and accessibility in `04_DESIGN_SYSTEM.md`; tests in `05_TEST_PLAN.md`. Every acceptance criterion must have an automated test (or an explicit "needs a device" note).

**Conventions for all features**
- All user-visible text is in `strings.xml`. Every screen has loading, empty, error and offline-aware states (`04_DESIGN_SYSTEM.md` §7).
- Everyday actions work offline. Show "Saved. Will sync when online." when offline, "Saved." when online.
- Destructive actions: Undo snackbar ≥ 8 s for deletes; a named confirmation for irreversible server-side actions (leave/remove/delete move, delete account).
- Every list uses stable keys (the document id). Nothing blocks on the network.

---

## S1 — QR codes, scanning and manual entry

**Goal.** Every box has a QR that really scans and a short code that works without a camera; labels can be printed.

### Behaviour
- **Creating boxes.** Two ways: (a) *Quick add*: name (optional), person and space (optional) → a new box with a fresh short code, status `PACKED` if a name was given else `PREPARED`; (b) *Make labels*: choose a count in sets of 9 (9, 18, 27 or custom 1–120) and Member/space → that many `PREPARED` boxes with fresh codes (one batch, ≤ 120 boxes) → the label PDF is generated.
- **Short code.** Generated per contract §5 as `<INITIALS>-<NN>` starting at `01` for the selected Member (e.g. `JK-01`, `JK-02`, never edited). Shown as `JK-01` on Box Details and `JK01` in the coloured footer of the printed label.
- **QR.** `QrCode(payload)` displays the real QR (`SM1-JK-01`) on Box Details (large, high contrast, with "Copy code").
- **Label sheet.** `LabelSheetGenerator` per `01_ARCHITECTURE.md` §5 and `../shared/labelDesign`: PDF, 9 labels per page (`3 × 3` grid of `2.5 in × 3.0 in` cells), prominent Member palette colour framing and bottom bar, `2.32 in` white QR inner square, and `0.29 in` bold white code text. After generating: **Open** and **Share** actions (system share sheet); set `printedAt` on those boxes. Works on every supported Android version; runs off the main thread with a progress indicator.
- **Scanner screen.** Full-screen camera with a framing guide, torch toggle (when the device has a torch), and always-visible **Type a code** action. Two modes selectable at the top: **Look up** (opens the box) and **Move forward** (see S4 Quick scan). A scan is accepted when the payload matches the contract pattern and a box with that short code exists in the active move.
- **Result feedback.** Short haptic + a banner naming the box ("Kitchen 3 — now Loaded"); an unrecognised payload shows "That isn't a Smooth Moves label" (nothing is stored, logged or opened); a valid payload with no matching box shows "No box with this code in this move". The same payload is ignored for 1.5 s after a result.
- **Manual entry.** A field that uppercases, inserts the hyphen after four characters, accepts a pasted `SM1-…` payload, corrects `O`→`0` and `I`/`L`→`1`, and enables **Open box** only for a valid 8-character code; errors are shown inline in words. Available from the Scan screen, from the Boxes list ("Find by code"), and as the main action when the camera is not usable.
- **Camera permission.** Asked when the Scan screen is first opened, after a short explanation. Denied → explanation + **Type a code** + **Try again**. Permanently denied → explanation + **Open settings** + **Type a code**. Permission revoked while open → returns to the denied state without crashing. The app works fully without the camera.

### Edge cases
Two boxes with the same short code after a sync (extremely rare): the later-created one shows a "Duplicate label — create a new label" banner and its QR is replaced after the user confirms; lookup prefers the earlier box. Camera unavailable (emulator, hardware fault): treat as "denied".

### Acceptance
1. *Given* a box with code `K7M2QD4X`, *when* its on-screen QR is scanned by another phone running the app in the same move, *then* that box opens.
2. *Given* the camera permission is permanently denied, *when* the user opens Scan, *then* they can open the box by typing `k7m2-qd4x` (case, hyphen, and `O/I/L` tolerant).
3. *Given* the same label stays in view for 3 s, *then* exactly one result is produced.
4. *Given* a QR containing `https://example.com`, *when* scanned, *then* "That isn't a Smooth Moves label" appears and nothing is stored or opened.
5. *Given* 108 boxes created at once in a move, *then* all have distinct short codes and the PDF has 12 pages of 9 labels.
6. *Given* the PDF is exported on a minimum-SDK device and a current device, *then* it saves, opens/shares, and its QR codes decode with the app's own scanner *(device test)*.
7. *Given* airplane mode, *when* a box is created, *then* it appears immediately with its QR and syncs later.

---

## S2 — People and Spaces

**Goal.** Add, edit, archive and choose helpers and rooms everywhere, with nothing left pointing at something that no longer exists.

### Behaviour
- **People** and **Spaces** are managed on one screen with two tabs. People separates co-managing **Members** (and Member Roster slots) from **Helpers**. Each space has its own unique room icon selected from the app's room icon set.
- **Add/Edit** (one shared form for add and edit): name (required ≤ 60), initials (people; auto-filled from the name, editable ≤ 3), colour (choose from the 8-key palette; each swatch has a spoken name), space kind (Room, Storage, Utility, Other), and unique room icon (spaces). Duplicate names show a non-blocking warning; duplicate active space icons are prevented.
- **Archive** sets `archivedAt` with an Undo snackbar. Archived entries are hidden from lists and pickers except where already selected, where they show "Name (archived)". A "Show archived" toggle allows **Restore**. They are never hard-deleted.
- **Pickers** (shared composables `PersonPicker`, `SpacePicker`) are used in the box form, task form and label creation, with **Add new** inline.
- **"This is me":** a person can be linked to the signed-in member (`linkedUid`); the dashboard can show "My boxes".
- **Starter data:** a new move starts with **no people** and six spaces seeded by the server with fixed ids (`spc-kitchen`, `spc-living_room`, `spc-bedroom`, `spc-bathroom`, `spc-garage`, `spc-basement`). The app never seeds anything itself (two phones doing so would duplicate), and no personal names are ever created automatically.

### Acceptance
1. *Given* a person assigned to 5 boxes, *when* archived, *then* all 5 boxes still show "Name (archived)"; *when* Undo is tapped within the window, *then* the person is active again.
2. *Given* two people named "Sam", *then* both exist with different ids and a warning shows on the second.
3. *Given* a fresh move, *then* there are zero people and six spaces.
4. *Given* TalkBack, *then* each colour option is announced by name ("Blue").
5. *Given* the same screen is used for add and edit, *then* there is exactly one form implementation.

---

## S3 — Collaboration

**Goal.** One person creates a move, others join with a code, everyone sees the same live data, and nobody else can.

### Flows
1. **Auth.** Sign in with email/password or Google; create an account; "Forgot password" sends a real reset email and always shows the neutral message "If an account exists for that address, a reset email was sent". Email format validated before submit. The submit button re-enables after every outcome; errors are specific, plain-language, from `strings.xml`.
2. **Choose a move** (shown when signed in with no active move, and from the move switcher): **Create** (name; move date optional) or **Join** (one field for the code). The join field formats as typed (`XXXXX-XXXXX`), is case/hyphen tolerant, and shows only the generic error from the function. Needs network; offline shows "Connect to the internet to create or join a move." and keeps the screen usable.
3. **Move settings** (owner and members): name, move date (S5), currency (read-only once an expense exists), **Join code** (owner only): code, Copy, Share (text only), expiry date, **Generate new code** (confirm: the old code stops working). **Members**: list (name, role, "(you)"); the owner can **Remove** a member (confirm); a member can **Leave** (confirm); the owner sees **Delete move** (type the move name to confirm).
4. **Sync chip** in the top bar of every in-move screen (`SyncState`): "Downloading your move…" until the first server data arrives, then Offline / Syncing (n changes) / Up to date; tappable for a one-line explanation; announced for accessibility.
5. **Account**: display name (calls `updateDisplayName`), Sign out, **Delete account** (explains exactly the D14 behaviour, requires a recent sign-in, calls `deleteAccount`, clears the device cache). The same deletion is available on the web page.
6. **Lost access:** when the server says access was lost (removed from the move, or the move was deleted), show one dialog, clear the move's cached data, and return to Choose a move.

### Rules
- The active move id is restored after every restart; there is no default move.
- Sign-out, leaving, removal and account deletion clear the device cache before anyone else can sign in (G3).
- A removed member sees nothing further from that move.

### Acceptance
1. *Given* user A created a move, *when* user B joins with the shown code, *then* B sees A's boxes and a change by either shows for the other within a few seconds.
2. *Given* a non-member (rules emulator), *then* every read or write of that move is denied.
3. *Given* the app is killed and restarted with no network, *then* the same move opens with its data.
4. *Given* A signs out and B signs in on the same phone, *then* B never sees A's data.
5. *Given* the owner rotates the code, *then* the old code is rejected and the new works.
6. *Given* a wrong password, *then* the button re-enables and an error shows.
7. *Given* airplane mode, *when* a box is edited and connectivity returns, *then* the other phone receives exactly one change and the activity log has no duplicates.
8. *Given* a member is removed while their phone is online, *then* their phone shows the access-lost dialog and holds no data of that move.
9. *Given* a freshly joined phone with no network after joining, *then* the app shows the move's data that was downloaded; before the first download it shows "Downloading your move…" instead of an empty list.

---

## S4 — Box progress

**Goal.** Everyone can see how far the move has got, per milestone, per person and per space, and each box's history; changing a status is one quick action.

### Behaviour
- **Changing status** (Box Details control, list long-press/overflow, Quick scan): forward by one step happens immediately; going back or skipping ahead shows "Change status from Packed to Delivered?" first. Each change is one batch: update the box and create an `activity` entry. After a change show an **Undo** snackbar (8 s) that applies the reverse with `source = UNDO`.
- **Quick scan** (Scan screen, mode **Move forward**): each valid scan advances the scanned box one step (`PREPARED→PACKED`, `PACKED→LOADED`, …) and shows the result banner with a short haptic; scanning a box already at `UNPACKED` says so. Moving a `PREPARED` box to `PACKED` asks for the box's name if it is empty (a one-field dialog that saves the name with the status change). The user can switch off "Move forward" to only look up.
- **Dashboard progress.** Five milestone rows (Packed, Loaded, Unloaded, Delivered, Unpacked) each showing `n / planned`, the percentage in text, and a bar; "No boxes yet" when empty; a **Labels ready** chip (`PREPARED` count) with **Remove unused labels** (deletes those boxes after a confirmation naming the count; Undo available). Breakdown by person and by space (expandable, same function on subsets). **Recent activity**: concise list of the last **5** box activity entries, preceded by high-contrast **Critical Events** (move date changes and overdue tasks) exempt from the 5-item limit.
- **Box Details**: name, exterior box icon/logo photo (`boxIconBase64`), synced contents photo (`boxes/{boxId}/photos/contents`), free-text staging location (before truck loading) and destination location (off the truck), QR + code (S1), 6-step status stepper (`PREPARED → PACKED → LOADED → UNLOADED → DELIVERED → UNPACKED`), person and space pickers, items list (add/remove/tick by editing text), notes, and the **history** (activity entries for this box, newest first, read-only), plus **Delete box** (Undo). Upon scanning an unused `PREPARED` label for the first time, Box Details highlights first-scan setup so the user can capture the box icon photo, contents photo, staging/destination locations, and save directly as `PACKED`.
- **Boxes list**: search by name or code; filter by status, person, space; sort by newest or name; each row shows the box's exterior icon photo (when present), name, code, status chip (text + icon), person chip, space, and location summary.
- **Repair rule:** if a box's `status` differs from its latest activity entry's `toStatus`, the client repairs the box to the entry in a batch.

### Acceptance
1. *Given* 10 boxes with statuses 4×`PREPARED`, 3×`PACKED`, 1×`LOADED`, 1×`UNLOADED`, 1×`DELIVERED`, *then* the card shows Packed 6/10 (60%), Loaded 3/10 (30%), Unloaded 2/10 (20%), Delivered 1/10 (10%), Unpacked 0/10 (0%), Labels ready 4 (vectors in `test-vectors.json`).
2. *Given* zero boxes, *then* "No boxes yet" (never `0%` or `NaN`).
3. *Given* any status change, *then* exactly one activity entry exists for it and its `toStatus` equals the box's status.
4. *Given* a change then Undo, *then* the box has its previous status and the history shows both entries.
5. *Given* two phones change one box's status while offline, *then* after sync the box status equals the latest activity entry and both entries are kept.
6. *Given* a Quick scan of a `PREPARED` box with no name, *then* the name dialog appears and the name is saved together with the status change.
7. *Given* an archived person, *then* the per-person breakdown still counts their boxes under "Name (archived)".

---

## S5 — Move date and smart planner

**Goal.** Enter the move date once; the plan turns into dated tasks and re-dates itself when the date changes.

### Behaviour
- **Setting the date.** A Dashboard card ("Your move date"), a banner at the top of the Plan tab when unset, and Move settings. Material 3 `DatePicker`. Saved to `moves/{id}.moveDate` (works offline). A date in the past is allowed with a warning.
- **Countdown.** "N days to go" / "Move day" / "N days since", from the device's date through the `Clock` (never a constant), on the Dashboard and the Plan header.
- **Re-dating** (`PlannerDates`): after the date is set or changed, show "Update N task dates?" (count of `TEMPLATE`, not-done tasks that will change) then apply the contract §7 batch; offer Undo. Manual dates and done tasks never change.
- **Plan tab.** Toggle **By phase** (11 phases in order; each header shows the phase title, "n of m done", and a derived "about N weeks before the move" or "move day") and **By date** (Overdue, Today, This week, Next 2 weeks, Later, No date, Done). A search field covers all tasks. Filters: person, status (open/done).
- **Catch up.** When the date is close and many tasks are overdue, a banner explains and offers **Catch up** (contract §7); confirm shows the count; Undo restores previous dates.
- **Task form** (one shared form for add and edit): title (required), description, phase, priority, status (To do / In progress / Done), due date (*Auto-dated from your move date* with **Set my own date** / **Use move-date schedule**), assigned person, subtasks (add, tick, reorder is not required, remove). Setting a date by hand makes `dueSource = MANUAL`. Marking Done sets `doneAt`. Deleting a task has Undo. New tasks created by the user have no `templateKey`.
- **Quick complete:** a checkbox on each row marks Done/To do with one tap and a 64 dp target (tier 1).
- **No move date:** tasks show "No date"; the banner explains what setting the date does.

### Acceptance
1. *Given* move date `2027-03-15`, *then* a task with offset −42 shows `2027-02-01`, offset 0 shows `2027-03-15`, offset +7 shows `2027-03-22` (vectors).
2. *Given* the date changes to `2027-03-22`, *then* not-done `TEMPLATE` tasks move by 7 days; a `MANUAL` task and a done task do not; applying the same date again changes nothing.
3. *Given* the user edits a template task's date, *then* it becomes `MANUAL` and a later date change leaves it.
4. *Given* no move date, *then* no task shows a due date and the banner is visible.
5. *Given* rotation or process death with the task form open, *then* the draft is restored.
6. *Given* a subtask title containing `,`, `||`, `##` or emoji, *then* it round-trips unchanged.
7. *Given* the device date 2027-03-10 and move date 2027-03-15, *then* the countdown says 5 days (using an injected clock).
8. *Given* 30 overdue template tasks and **Catch up**, *then* they all show today's date, remain `TEMPLATE`, and Undo restores their previous dates.
9. *Given* a brand-new move created with a move date, *then* it has 80 tasks, the dated ones carrying `moveDate + offset`.

---

## S6 — Budget

**Goal.** Know the total, what is planned per category, what has been spent, and be warned in time, with exact money.

### Behaviour
- **Money input** (`core/Money`): parses with the device locale (`1,234.50`, `1.234,50`, `1234.5`), stores integer minor units, rejects empty, ≤ 0, more decimals than the currency allows, and non-numbers, with an inline message. All displayed amounts are formatted from minor units. No floating-point arithmetic.
- **Setting the total.** A dismissible card "Set your total budget" (never a blocking wizard); it lets the user choose a **Blank** preset (default categories start at 0 planned) or a **Calculated** preset (**Short-distance / Local move** vs. **Long-distance move**, automatically predefining the 6 category planned amounts using normalized integer math from `../shared/budgetDesign/BudgetFormulas.png`), can be skipped, and is reachable later from the Budget screen and Move settings.
- **Summary.** Total, spent, remaining, and a banner by state (contract §8): `OK` nothing; `WARNING` at 80%: "You've used 80% of your budget" (icon + text + colour); `OVER` at 100%: "You're over budget by $X". The Dashboard budget card shows the same numbers; when no total is set it shows a prompt to set one.
- **Categories.** Six defaults (ids `cat-<systemKey>`, planned 0) plus user categories. Add/Edit (one shared form): name, planned amount, colour (palette key), icon (from the fixed set). **Delete** is allowed when no expense uses the category; otherwise the dialog offers **Move N expenses to Miscellaneous and delete** (one batch) or Cancel. Undo for deletes. The list shows each category's spent and planned with a bar and text; "Planned: X of Y" is informational.
- **Expenses.** Add/Edit (one shared form): amount (required), category (picker, default the last used), date (default **today** from the clock, via `DatePicker`), merchant, note. Editing updates the same document. Delete with Undo. The list is grouped by date (newest first) with search by merchant/note and a category filter.
- **Charts.** A single donut or bar chart of spending by category is optional; if present it has a text list alternative so values are readable without colour and for screen readers. No other charts in v1.
- **Not in v1:** receipt photos or text recognition, exports, multiple currencies.

### Acceptance
1. *Given* input `1.234,50` in a German-locale test and `1,234.50` in a US-locale test, *then* both store `123450` (vectors).
2. *Given* `0`, `-5`, `12.345` (USD) or `abc`, *then* the expense is rejected with an inline message.
3. *Given* total 1,000.00 and spent 790.00 / 800.00 / 1,000.00, *then* the state is OK / WARNING / OVER (vectors) and the banner matches.
4. *Given* the "Set your total budget" card is dismissed, *then* categories and expenses are unchanged and the page is fully usable.
5. *Given* a category with 3 expenses, *when* deleted with "Move to Miscellaneous", *then* the 3 expenses are now in Miscellaneous and the category is gone; Undo restores both.
6. *Given* an expense's amount is edited, *then* its document id is unchanged.
7. *Given* a new expense, *then* its default date is the clock's current date.
8. *Given* a screen reader, *then* each category's spent/planned values are announced as text.

---

## A — Accounts and settings (supporting)

Covered by S3 flows 1, 3, 5 and the Settings screen in `03_SCREENS_AND_FUNCTIONS.md`. Additional acceptance:
1. *Given* a signed-in user chooses **Delete account**, *then* the app explains what happens (D14), requires a recent sign-in, calls the function, clears the cache, and ends on the sign-in screen.
2. *Given* no network, *then* "Delete account" explains that a connection is needed rather than failing silently.
3. *Given* the privacy policy URL (set by the owner), *then* it is linked from sign-in and Settings.

---

## What not to build (v1)
Truck map, reminders and notifications, receipts, exports/backup/imports, fragile/weight, onboarding carousel or missions, guest mode, move-ownership transfer, deep links. Do not leave placeholders for them.
