# Smooth Moves module

Smooth Moves is a native Kotlin Android app for planning and running a home move:
boxes, rooms, a truck load plan, a budget, and collaborators. Audience: DIY movers
not hiring a moving company. Brand personality: calm and reassuring; monochrome
palette to start.

**Everything in this file is `Example (judgment)`** unless a line cites a source.
It shows how the generic rules apply; it is not evidence. Confirm product
decisions with the app owner before treating them as fixed.

## Screen map

| Destination | Purpose | Canonical layout |
|---|---|---|
| Home | Status at a glance: packed/loaded progress, budget left, next tasks | Single pane; summary tiles |
| Inventory | Boxes by room; search; scan to add | List-detail [Spec · S5] |
| Manifest | Truck load plan (cab, overhead, front/middle/back zones) | Supporting pane on expanded (plan + box list) [Spec · S5] |
| Budget | Spend vs budget by category; expense log | Single pane; list below summary |

- Four destinations in `NavigationSuiteScaffold`: bar on compact, rail otherwise
  [Spec · S6, S9]. Scan is the one FAB, the highest-importance action
  [Spec · S7].

## Component decisions

| Data or task | Choice | Rule applied |
|---|---|---|
| Boxes packed per day | Bars (each day is a total), range via `SingleChoiceSegmentedButtonRow` (7 days / 4 weeks / all) | Segmented for few options [Spec · S22]; bars vs line is judgment |
| Packed / loaded vs total | `LinearProgressIndicator` with "85 of 120" text | Determinate progress [Spec · S16]; text so color isn't the only cue [Spec · S37] |
| Budget by category | Bullet-style bars (spent vs budgeted) + one headline "remaining" number | Bullet graphs over gauges [Practice · S42] |
| Rooms with box counts | Ordered list or ordered bars | Order by value [Practice · S54] |
| Truck manifest grid | Visual grid + text list of zones and counts | Text equivalent for graphics [Spec · S50] |
| Expense log | `LazyColumn` with keys; Sort via `DropdownMenu`; category `FilterChip`s; swipe-to-delete + Undo snackbar + overflow "Delete" | [Spec · S18, S21, S23, S20, S13, S35] |
| Add box / expense | Form with `KeyboardType.Number` for amounts, `ImeAction.Next`, room via `ExposedDropdownMenuBox`, move date via modal `DatePickerDialog` | [Spec · S11, S23, S17] |
| Moving-day reminders | Channel "Move reminders" (`IMPORTANCE_DEFAULT`, `CATEGORY_REMINDER`); ask permission when user turns on a reminder | [Spec · S30, S31] |
| Home-screen widget | "Boxes packed" progress widget in Glance, 2x1 minimum, manual refresh | [Spec · S32, S33] |

## Use-context decisions

- **New home without Wi-Fi:** boxes, scans, and expenses use the lazy write
  strategy (local first, WorkManager sync) [Spec · S10]. Collaborator edits can
  be overwritten by last-write-wins, so the item detail should show who changed
  what after sync (judgment on how; the requirement to show outcomes is
  [Spec · S10]).
- **Carrying boxes, one hand:** Scan FAB and bottom navigation; 48dp targets
  [Spec · S7, S25].
- **Driveway in daylight:** monochrome palette must still pass 4.5:1 / 3:1
  [Spec · S37]; brand scheme as the static fallback for Android 10-11
  [Spec · S1]. Whether to offer dynamic color on API 31+ is an open product
  decision.
- **Stressed on moving day:** Home leads with "what's left" and exceptions
  (unpacked rooms, over-budget categories) [Practice · S42]; reversible actions
  get Undo [Spec · S13].

## Known data issues from the current mockup

- Room counts sum to 125 while total boxes is 120 (inherited from the source
  screenshot). Resolve before shipping; a summary that does not add up erodes
  trust.
- The mockup uses the name "Swift Relocations" and 44px targets; update to Smooth
  Moves branding and 48dp [Spec · S25].

## Open questions for the owner

- Dynamic color on API 31+: yes or brand-only?
- Collaborator roles (who can delete, who can edit budget)?
- Which screens need to work fully offline versus read-only offline?
