# Controls: choosing the right component

Tags and source IDs resolve in `sources.md`.

## Decision table

| Situation | Component | Source |
|---|---|---|
| One choice among a few side-by-side options (time range, view mode) | `SingleChoiceSegmentedButtonRow` | [Spec · S22] |
| Any number of 2-5 options (multi-select) | `MultiChoiceSegmentedButtonRow` | [Spec · S22] |
| More than five options, or more complex choices | Chips instead of segmented buttons | [Spec · S22] |
| Narrow content from a set of options | `FilterChip` (you track `selected`; checkmark leading icon) | [Spec · S21] |
| Represent something the user entered (a chosen item, a contact) | `InputChip` (trailing X removes) | [Spec · S21] |
| Pick one value from a list, showing the current value | `ExposedDropdownMenuBox` | [Spec · S23] |
| Menu from an icon or button (sort, overflow, actions) | `DropdownMenu` + `DropdownMenuItem` | [Spec · S23] |
| Grouped or checkable menu items | `DropdownMenuPopup`, `DropdownMenuGroup`, `CheckableDropdownMenuItem` (M3 Expressive) | [Spec · S23] |
| Confirm, or a simple two-button decision | `AlertDialog` | [Spec · S14] |
| Form, image, or 3+ buttons in a dialog | `Dialog` with your own container | [Spec · S14] |
| Short secondary task or extra details over the current screen | `ModalBottomSheet` | [Spec · S24; Practice · S38] |
| Choose a date | Date picker (see `forms.md`) | [Spec · S17] |

## Notes per component

**Segmented buttons**
- Multi-select allows any number, including none. [Spec · S22]

**Chips**
- Assist and suggestion chips were merged into expressive buttons in M3
  Expressive; use the Buttons docs for those cases. [Spec · S21]
- Filter and input chips support corner morphing (12dp unselected → fully round
  selected) via `FilterChipDefaults.shapes()` / `InputChipDefaults.shapes()`.
  [Spec · S21]
- The Compose chip page does not cover horizontally scrolling chip rows. Practice
  sources: when chips scroll, show a peek of the next chip so hidden options are
  discoverable [Practice · S56 Toyota]; one system suggests a dropdown instead of
  chips beyond about 8 options [Practice · S56 UX4G, single source].

**Sort vs filter**
- Sort is a single choice (one order at a time): use a menu or exposed dropdown
  that shows the current value [Spec · S23]. Filters narrow content: use filter
  chips [Spec · S21].
- Show active state: selected chips, and a non-default sort displayed as
  "Sort by: X" [Practice · S56 SAP]. Sort sits in a filter bar alongside chips
  [Practice · S56 eBay].

**Menus**
- Exposed dropdown menus only for single selection. [Spec · S23]
- Do not use a menu for a single action; do not hide important actions in one.
  [Practice · S56 SAP]

**Dialogs**
- Dialogs interrupt; reserve them for things that need attention (confirming a
  deletion, requesting input, choosing from options). [Spec · S14]
- For blocking problems use prominent treatment (dialog); for minor ones use
  subtler patterns. [Practice · S40]

**Bottom sheets**
- Compose: `ModalBottomSheet` + `SheetState`; partial height with
  `skipPartiallyExpanded = false`; remove the sheet from composition after hiding.
  Marked experimental. [Spec · S24]
- When to use (Compose docs are silent; NN/g): modal when the user must act or
  dismiss first; non-modal when they keep using the background. Short
  interactions only. Support Back plus a visible Close. Do not stack sheets, use
  them for always-needed info, or replace full page flows. [Practice · S38]

## Gaps

- m3.material.io usage pages for chips, menus, segmented buttons, sheets
- Standard (non-modal) bottom sheet Compose API (`BottomSheetScaffold`) not read
- Sliders, switches, checkboxes, radio button selection guidance
