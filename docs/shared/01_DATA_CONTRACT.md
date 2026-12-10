# 01 — Data contract (canonical)

The backend agent and the front-end agent both build to this file. If code and this file disagree, this file wins and the disagreement is reported. Change it only with the owner's approval, then update both sides. **Contract version: `3.2`.**

Why each rule exists is stated in brief so it is not "simplified" away; the failure modes are listed in `03_GUARDRAILS.md`.

## 1. Conventions

| Topic | Rule |
|---|---|
| **Ids** | Every user-created **Firestore document id** is a lowercase UUID v4 generated on the client (`UUID.randomUUID()`) or server. Seeded documents use fixed ids defined in this file (`tpl-<key>`, `cat-<key>`, `spc-<key>`). **Never derive a Firestore document id from a name, initials, a counter, or a timestamp** so two offline phones never overwrite the same document. Human-facing box label codes (`shortCode`, e.g. `JK-01`) are separate fields, never document ids. |
| **Instants** | Firestore `Timestamp`. `createdAt` and `updatedAt` are written with `FieldValue.serverTimestamp()`. While offline the client shows its own estimate (`ServerTimestampBehavior.ESTIMATE` when reading). |
| **Calendar dates** | String `YYYY-MM-DD`: a day on the calendar in the user's local time zone, with no time and no zone (`moveDate`, `dueDate`, expense `date`). Never an epoch number. |
| **Money** | Integer **minor units** (cents) in a field named `…Minor`, with one ISO-4217 currency per move. **Never floating point.** |
| **Enums** | Stored as UPPER_SNAKE_CASE exactly as listed. Reading an unknown value must not crash: show a neutral fallback and never write the unknown value back. |
| **Colours** | Stored as a palette **key**, never a hex string: `BLUE, RED, GREEN, PURPLE, ORANGE, TEAL, PINK, SLATE`. Hex values live only in the app's theme. |
| **Deleting** | Boxes, tasks, expenses, categories: hard delete, preceded in the UI by an **Undo** window (the client re-creates the same document id from its in-memory copy). People and spaces are **archived** (`archivedAt` set), never deleted, because other documents point at them. |
| **Provenance** | Every data document has `createdAt`, `createdBy`, `updatedAt`, `updatedBy` (`createdBy`/`updatedBy` are Firebase Auth uids). |
| **Writes** | Update **only the fields that changed** (`update()` with a map), never replace a whole document, so edits to different fields by different people both survive. |
| **Atomicity** | A change touching several documents is one `WriteBatch` (status change + activity entry; seeding; recomputing dates). **Do not use client transactions**: they fail offline. A batch holds at most 500 operations. |
| **Sizes** | Strings: names 1–60 chars unless stated; free text ≤ 2,000. Arrays are bounded as stated. Documents stay far below the 1 MiB Firestore limit. |
| **Field policy** | Documents contain exactly the fields listed (rules reject unknown fields). Optional fields are omitted or `null` as stated. |

## 2. Firestore layout

```
users/{uid}                          profile (the user reads/writes only their own)
users/{uid}/moveRefs/{moveId}        the user's list of moves (written by functions only)
joinCodes/{code}                     SERVER ONLY (no client access)
rateLimits/{uid}                     SERVER ONLY (join-attempt throttling)
moves/{moveId}                       the move
moves/{moveId}/members/{uid}         membership & role: OWNER | MEMBER | HELPER (functions only)
moves/{moveId}/roster/{rosterId}     Member Roster slots claimed via Member Move Code (functions write; OWNER/MEMBER read)
moves/{moveId}/private/join          current Member Move Code & Helper Join Code (functions write; OWNER/MEMBER read)
moves/{moveId}/people/{personId}     Members and Helpers assignable to boxes/tasks  [S2]
moves/{moveId}/spaces/{spaceId}      rooms and areas (each with a unique icon)      [S2]
moves/{moveId}/boxes/{boxId}         boxes (shortCode = INITIALS-NN, e.g. JK-01)    [S1, S4]
moves/{moveId}/boxes/{boxId}/photos/{photoId}  synced compressed box contents photo [S1, S4]
moves/{moveId}/activity/{entryId}    box status & move-date log (create-only)       [S4]
moves/{moveId}/tasks/{taskId}        planner tasks                                  [S5]
moves/{moveId}/categories/{catId}    budget categories (OWNER/MEMBER only)          [S6]
moves/{moveId}/expenses/{expId}      expenses (OWNER/MEMBER only)                   [S6]
```

Database: the `(default)` database in each Firebase project. There is no Cloud Storage use in v1.

## 3. Documents

`ts` = Timestamp · `date` = `YYYY-MM-DD` string · `?` = may be `null` or absent · every data document (3.6–3.13) also has the four provenance fields from §1 (omitted below).

### 3.1 `users/{uid}`
`displayName` (string 1–60), `initials` (string? 1–3 uppercase ASCII letters `^[A-Z]{1,3}$`), `createdAt` (ts). No email (Authentication holds it).

### 3.2 `users/{uid}/moveRefs/{moveId}` (functions only)
`role` (`OWNER`|`MEMBER`|`HELPER`), `joinedAt` (ts). The id is the `moveId`. The app lists a user's moves from this collection (it is cached offline).

### 3.3 `joinCodes/{code}` (server only)
`moveId`, `codeType` (`MEMBER_ROSTER`|`HELPER`), `createdBy`, `createdAt`, `expiresAt` (ts), `revokedAt` (ts?). `{code}` = the normalised 10-character join code (§5).

### 3.4 `moves/{moveId}`
| Field | Type | Who may change |
|---|---|---|
| `name` | string 1–80 | `OWNER` / `MEMBER` |
| `ownerUid` | string | server only |
| `moveDate` | date? | `OWNER` / `MEMBER` |
| `currency` | string (ISO-4217, default `USD`) | server at creation; fixed once any expense exists |
| `budgetTotalMinor` | int? (≥ 0; `null` = no budget set) | `OWNER` / `MEMBER` |
| `memberCount` | int | server only |
| `templateVersion` | int | server only |
| `schemaVersion` | int (`3`) | server only |
| `createdAt`, `createdBy`, `updatedAt`, `updatedBy` | provenance | rules enforce |
Do not put street addresses in `name`.

### 3.5 `moves/{moveId}/members/{uid}` (functions only)
`role` (`OWNER`|`MEMBER`|`HELPER`), `displayName` (copied when joining), `initials` (1–3 uppercase ASCII letters; unique per Member within a move), `joinedAt` (ts), `linkedPersonId` (string?).

### 3.5a `moves/{moveId}/roster/{rosterId}` (functions write, `OWNER`/`MEMBER` read)
`name` (1–60), `initials` (1–3 uppercase ASCII letters, unique across the move's Members and Roster), `color` (palette key), `personId` (UUID of the pre-created `people/{personId}` record), `claimedByUid` (string?), `claimedAt` (ts?), plus provenance.

### 3.5b `moves/{moveId}/private/join` (functions write, `OWNER`/`MEMBER` read)
`memberCode` (normalised, 10 chars), `memberCodeExpiresAt` (ts), `helperCode` (normalised, 10 chars), `helperCodeExpiresAt` (ts), `code` (alias of `helperCode`), `expiresAt` (alias of `helperCodeExpiresAt`), `createdAt` (ts). Lets the owner/members display and share the independent Member Move Code and Helper Join Code.

### 3.6 `people/{personId}` — a Member or Helper (S2)
`name` (1–60), `initials` (1–3 chars, derived from the name on creation, editable), `color` (palette key), `roleKind` (`MEMBER`|`HELPER`?, defaults to `HELPER` if absent), `linkedUid` (string?: a participant this person represents), `archivedAt` (ts?).
Two people may share a name (the UI warns; ids are unique). Members within a move have distinct `initials` for sequential box labelling.

### 3.7 `spaces/{spaceId}` — a room or area (S2)
`name` (1–60), `kind` (`ROOM`|`STORAGE`|`UTILITY`|`OTHER`), `color` (palette key), `icon` (string 1–40 from the app's fixed room icon set; each active space in a move uses its own unique icon), `archivedAt` (ts?).

### 3.8 `boxes/{boxId}` (S1, S4)
| Field | Type | Notes |
|---|---|---|
| `shortCode` | string, 4–8 chars | Per-member initials + sequential number (§5), e.g. `JK-01`, `JK-12`, `JMK-100`. **Immutable.** |
| `name` | string 0–80 | Empty only while `PREPARED` (an unused label). |
| `items` | list<string> | ≤ 100 entries, each 1–120 chars. |
| `notes` | string ≤ 500 | |
| `status` | enum | `PREPARED`, `PACKED`, `LOADED`, `UNLOADED`, `DELIVERED`, `UNPACKED` (§4). |
| `personId` | string? | → `people` id (who owns/packs it). |
| `destinationSpaceId` | string? | → `spaces` id (which room it belongs in). |
| `stagingLocation` | string? ≤ 80 | Free-text staging location where the box sits before truck loading. |
| `destinationLocation` | string? ≤ 80 | Free-text destination location when the box is taken off the truck. |
| `boxIconBase64` | string? ≤ 40,000 | Optional compressed JPEG exterior thumbnail used as the box's icon/logo across lists and detail views. |
| `hasContentsPhoto` | bool? | Whether a synced contents photo exists in `boxes/{boxId}/photos/contents`. |
| `printedAt` | ts? | When its label was exported. |

### 3.8a `boxes/{boxId}/photos/{photoId}` (S1, S4)
`{photoId}` is `'contents'`. Fields: `imageBase64` (string 1–350,000; compressed JPEG photo of the box's contents), plus provenance. Readable by all move participants; created/updated/deleted by `OWNER` and `MEMBER`.

`HELPER` accounts may read `boxes` (for offline QR scan lookup) and update **only** `status` (plus `name` when advancing an unnamed `PREPARED` box to `PACKED`) alongside creating an `activity` entry. Creating, editing details, or deleting boxes requires `OWNER` or `MEMBER`.

### 3.9 `activity/{entryId}` — box status & critical event log (create-only) (S4)
| Field | Type | Notes |
|---|---|---|
| `kind` | enum? | `BOX_STATUS` (default when omitted) or `MOVE_DATE_CHANGED`. |
| `boxId` | string? | Required for `BOX_STATUS`. |
| `boxLabel` | string? | Required for `BOX_STATUS`: the box's name and code at the time. |
| `fromStatus` | enum? | `null` for the entry that creates a box (for `BOX_STATUS`). |
| `toStatus` | enum? | Required for `BOX_STATUS`. |
| `source` | enum? | `SCAN`, `MANUAL_ENTRY`, `TAP`, `UNDO` (required for `BOX_STATUS`). |
| `previousMoveDate` | date? | Optional for `MOVE_DATE_CHANGED` (`YYYY-MM-DD` or `null`). |
| `newMoveDate` | date? | Optional for `MOVE_DATE_CHANGED` (`YYYY-MM-DD` or `null`). |
| `at` | ts | Server timestamp. |
| `by` | string | uid; equals `createdBy`. |
Entries are never updated or deleted by clients. Entry ids are client UUIDs, so a retried write cannot duplicate. `HELPER` accounts may create `BOX_STATUS` entries only.

### 3.10 `tasks/{taskId}` (S5)
| Field | Type | Notes |
|---|---|---|
| `phaseId` | enum | One of the 11 phase ids in §6 (phases are a fixed list in the app, not stored). |
| `title` | string 1–120 | |
| `description` | string ≤ 2,000 | |
| `status` | enum | `TODO`, `IN_PROGRESS`, `DONE`. (There is no separate "completed" flag.) |
| `priority` | enum | `LOW`, `MEDIUM`, `HIGH`, `CRITICAL` |
| `dueOffsetDays` | int? | Days relative to the move date (negative = before, 0 = move day, positive = after). |
| `dueDate` | date? | For `TEMPLATE` tasks = `moveDate + dueOffsetDays` (§7). |
| `dueSource` | enum | `TEMPLATE` (auto-dated), `MANUAL` (the user chose a date; never auto-changed), `NONE` (no date). |
| `assignedPersonId` | string? | → `people` id |
| `subtasks` | list<{`id` string (uuid), `title` string 1–120, `done` bool}> | ≤ 50; stored as structured objects, **never** as delimiter-joined text. |
| `templateKey` | string? | Set for seeded tasks. |
| `doneAt` | ts? | Set when `status` becomes `DONE`, cleared otherwise. |

### 3.11 `categories/{catId}` (S6)
`name` (1–60), `plannedMinor` (int ≥ 0), `color` (palette key), `icon` (string key from the app's fixed icon set), `systemKey` (string?: the six seeded categories carry one; their ids are `cat-<systemKey>`, §6).

### 3.12 `expenses/{expId}` (S6)
`categoryId` (→ `categories`), `amountMinor` (int **> 0**), `date` (date), `merchant` (string ≤ 80), `note` (string ≤ 500). Editing changes the same document.

## 4. Box status pipeline (S4)

```
PREPARED ──► PACKED ──► LOADED ──► UNLOADED ──► DELIVERED ──► UNPACKED
 (label)    (contents) (on truck) (off truck)  (in final room) (emptied)
```

- Exactly these six values. (`UNKNOWN` is a UI fallback for corrupt data only.)
- `UNLOADED` marks boxes taken off the moving truck that are not yet placed in their final destination room (for example, set aside to access other boxes).
- **Forward by one step** is the normal action (scan, tap, quick scan) and needs no confirmation.
- **Jumping ahead several steps or going back** is allowed (people make mistakes) but needs an explicit confirmation and is logged with `source = TAP` (or `UNDO` for an undo).
- **Every status change is one `WriteBatch`**: update `boxes/{id}.status` **and** create one `activity` entry. The latest entry's `toStatus` always equals the box's `status`. If they ever differ, the box is "repaired" to the latest activity entry (a rare multi-device case; the client performs the repair in a batch).

### Milestone progress (a pure function, `milestoneProgress(boxes)`)
`planned` = number of boxes (all boxes, including `PREPARED` ones, which stand for boxes the user intends to pack).

| Milestone | Counted boxes |
|---|---|
| Packed | status is `PACKED` or later |
| Loaded | `LOADED` or later |
| Unloaded | `UNLOADED` or later |
| Delivered | `DELIVERED` or later |
| Unpacked | `UNPACKED` |

Each is displayed as `n / planned` and a percentage rounded **down**. `planned == 0` shows "No boxes yet" and never `0%` or `NaN`. `labelsReady` = number of `PREPARED` boxes, shown separately with an action to remove unused labels. The same function runs on subsets (per person, per space). Worked example: `test-vectors.json → progress`.

## 5. Codes and QR

**Alphabet (Crockford base32):** `0123456789ABCDEFGHJKMNPQRSTVWXYZ` (no `I`, `L`, `O`, `U`).

| Code | Rule |
|---|---|
| **Box short code** | Per-member initials (`1–3` uppercase ASCII letters `A–Z`, unique per Member in the move) + hyphen + sequential box number starting at `01` (zero-padded to at least 2 digits, up to 4 digits: `01`..`9999`), e.g. `JK-01`, `JK-02`, `JMK-15`, `JK-100`. Pattern: `^[A-Z]{1,3}-(0[1-9]|[1-9][0-9]{1,3})$`. Typed input is normalised: trim, strip optional `SM1-` prefix (case-insensitive), uppercase, extract `1–3` leading letters and `1–4` trailing digits (converting `O→0`, `I→1`, `L→1` in the digit suffix), reject `0`, and zero-pad numbers `< 10` to 2 digits (`jk1` → `JK-01`). Before saving a new box, allocate `maxExistingForInitials + 1`; on the rare synced duplicate from multi-device offline use by the same member, the later-created box is flagged for relabelling. |
| **QR payload** | `SM1-` + canonical `shortCode`, e.g. `SM1-JK-01`. Pattern: `^SM1-[A-Z]{1,3}-(0[1-9]|[1-9][0-9]{1,3})$`. Any other scanned text is "not a Smooth Moves label": it is never stored, logged or opened. |
| **Rendering** | Real QR encoder (ZXing core), error-correction level M, quiet zone ≥ 4 modules, black modules on white, never tinted. |
| **Resolution** | A payload or typed code → normalise → find the box by `shortCode` in the **active move**, using the offline cache (works with no network). |
| **Join codes** | Two independent 10-character codes per move from the Crockford base32 alphabet (`memberCode` with `codeType = MEMBER_ROSTER` for claiming a Member Roster slot, and `helperCode` with `codeType = HELPER` for joining as a restricted Helper), generated **on the server** with a cryptographic random source, shown `XXXXX-XXXXX`, normalised by uppercasing, removing spaces/hyphens, and mapping `O→0`, `I/L→1` (length 10). Valid 30 days by default; the owner can rotate either code independently, cancelling the old one immediately. |

Machine-readable examples: `test-vectors.json` (`normalise`, `qrPayload`). Both the backend and the app must pass them.

## 6. Planner template (S5) and fixed seeded data

The **only** source of starter tasks is `planner-template.v1.json` (in this folder). Its structure: `phases` (11), `tasks` (80), `defaultCategories` (6), `defaultSpaces` (6). The backend copies it into `functions/templates/` and seeds every new move with its 80 tasks, 6 categories and 6 starter spaces; the app does not read it (it reads everything from Firestore).

**Phases (fixed list, not stored; the app ships titles in `strings.xml`):**

| `phaseId` | Title | Order | Window (days from move date) |
|---|---|---|---|
| `get_set_up` | Get Set Up | 0 | none (no automatic date) |
| `plan_purge` | Plan, Purge & Well-Being | 1 | −56 … −50 |
| `supplies` | Supplies & Equipment | 2 | −49 … −43 |
| `logistics` | Logistics & Records | 3 | −42 … −36 |
| `packing` | Packing | 4 | −35 … −29 |
| `admin` | Admin & Appointments | 5 | −28 … −22 |
| `confirmations` | Confirmations & Final Prep | 6 | −21 … −14 |
| `home_stretch` | Home Stretch | 7 | −7 … −3 |
| `day_before` | Day Before the Move | 8 | −1 |
| `move_day` | Move Day | 9 | 0 |
| `post_move` | Post-Move | 10 | +1 … +30 |

- **Task ids** are `tpl-<key>` (the `key` is in the template file and never changes once released). Seeding twice writes the same documents; it can never duplicate.
- Seeding sets `dueSource = TEMPLATE` where `dueOffsetDays` is not null, otherwise `NONE`; `dueDate` is set only when the move has a `moveDate`.
- **Category ids** are `cat-<systemKey>` (e.g. `cat-packing_supplies`), `plannedMinor = 0`. **Starter space ids** are `spc-<systemKey>` (Kitchen, Living Room, Bedroom, Bathroom, Garage, Basement). Because all seeded ids are fixed, seeding twice can never duplicate anything.
- Content provenance and review: see decision D16 in `02_DECISIONS.md`.

## 7. Date maths (pure function `computeDueDate(moveDate, offsetDays)`)

`dueDate = moveDate + offsetDays` using **calendar-day arithmetic** on `YYYY-MM-DD` (`java.time.LocalDate` on Android). No time of day, no time zone, no daylight-saving effects. Vectors: `test-vectors.json → dueDates`.

**When the move date is set or changed** the client updates every task where `dueSource == TEMPLATE`, `status != DONE`, and `dueOffsetDays != null`, writing `dueDate = computeDueDate(moveDate, dueOffsetDays)`, in one batch (chunked at 500). Tasks with `MANUAL` or `NONE`, and done tasks, are untouched. Doing it again with the same date changes nothing (idempotent), so two phones doing it at once is harmless. Clearing the move date sets `dueDate = null` on those tasks.

**Too close to the move date:** if many computed dates are already in the past, keep them (shown as overdue) and offer one explicit action, **Catch up**, which moves overdue `TEMPLATE` tasks to today. Never re-date silently.

**Planner views** (derived on the device from `dueDate` and today's date): Overdue · Today · This week · Next 2 weeks · Later · No date · Done. Countdown = days from today to `moveDate`.

## 8. Budget rules (pure functions)

- Spent total = sum of `amountMinor` of all expenses. Remaining = `budgetTotalMinor − spent` (when a total is set).
- **State** (when `budgetTotalMinor > 0`): `OK` below 80% of the total, `WARNING` from 80% up to but not including 100%, `OVER` at 100% or more (integer maths: `spent * 100 >= total * 80`). Vectors: `test-vectors.json → budgetThresholds`.
- A category with `plannedMinor > 0` shows over/under the same way against its own spending. The sum of planned amounts is shown against the total as information, never as a blocking error.
- Deleting a category that has expenses is not allowed unless the user chooses to move those expenses to the Miscellaneous category (`cat-miscellaneous`) in the same batch.
- **Budget presets (`Blank` vs. `Calculated`)**: When setting or changing `budgetTotalMinor`, the user may choose **Blank** (default categories remain or reset to `plannedMinor = 0`) or **Calculated** (`SHORT_DISTANCE` local move within ~50 miles, or `LONG_DISTANCE` cross-state move). Calculated mode distributes `budgetTotalMinor` across the 6 seeded categories using integer minor-unit arithmetic normalized to 100% from the statistical range midpoints in `budgetDesign/BudgetFormulas.png` (`SHORT_DISTANCE` weights `100, 40, 10, 20, 15, remainder 30` out of `215`; `LONG_DISTANCE` weights `150, 10, 15, 10, 10, remainder 15` out of `210` across `transportation`, `packing_supplies`, `professional_services`, `new_home_essentials`, `food_refreshments`, `miscellaneous`).

## 9. Environments

| Environment | Firebase project | Android build variant | Application id |
|---|---|---|---|
| Local | emulator suite (project id `demo-smoothmoves`) | `debug` | `<base>.debug` |
| Staging | `smooth-moves-staging` (exists) or a new one | `staging` | `<base>.staging` |
| Production | a new project (owner names it) | `release` | `<base>` |

`<base>` is decided in `02_DECISIONS.md` D23. Each variant has its own Firebase app registration, its own `google-services.json`, and its own signing fingerprints. **A variant must never use another environment's project.** The app contains a build-time check that the project id in each variant's configuration matches the variant.

## 10. Invariants that automated tests must protect

1. A `shortCode` never changes and always matches the pattern; `parse(format(code)) == code`.
2. A status change always writes the box update and one activity entry together; the latest activity entry's `toStatus` equals the box's `status`.
3. Milestone numerators are non-increasing (`Packed ≥ Loaded ≥ Unloaded ≥ Delivered ≥ Unpacked`) and never exceed `planned`.
4. Seeding a move twice yields the same document ids and counts.
5. Changing the move date changes only `TEMPLATE`, not-done tasks; applying it twice is a no-op.
6. Money round-trips exactly in both `1,234.50` and `1.234,50` locales; no floating point anywhere.
7. Archived people/spaces still resolve when referenced.
8. Unknown enum values never crash the app and are never written back.
9. A non-member can read or write nothing in any move (rules test).
10. Two devices never produce the same document id (client id generation is UUID).
