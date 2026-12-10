# Forms and data entry

Tags and source IDs resolve in `sources.md`.

## Text fields

- Use the **state-based** API (`TextFieldState`, `rememberTextFieldState()`).
  From Compose 1.13, value-based `BasicTextField`, M2 `TextField`, and
  `VisualTransformation` are deprecated. [Spec · S11]
- `TextField` (filled) or `OutlinedTextField` for Material designs;
  `BasicTextField` only for fully custom designs (no label or placeholder).
  [Spec · S11]
- `TextFieldState` has no UI dependency, so it can live in a ViewModel. Change
  text with `edit {}`, `setTextAndPlaceCursorAtEnd()`, `clearText()`; `initialText`
  only applies on first composition. [Spec · S11]
- `label` is a persistent caption; `placeholder` is hint text while empty.
  [Spec · S11]
- `TextFieldLineLimits.SingleLine` or `MultiLine(min, max)`. [Spec · S11]

## Keyboard

- Set `keyboardType` (e.g. `KeyboardType.Phone`, `Number`, `Email`) and
  `imeAction` (e.g. `ImeAction.Next` moves focus to the next field). Use
  `onKeyboardAction` for custom logic and call `performDefaultAction()` to keep
  built-in behavior. [Spec · S11]
- `capitalization` and `autoCorrect` are hints the keyboard may ignore.
  [Spec · S11]
- With `adjustResize` set, the app receives IME insets so fields are not hidden by
  the keyboard. [Spec · S2]

## Filtering and formatting input

- `InputTransformation` filters what is stored (e.g. `maxLength(n)`, digits only);
  chain with `.then()`, most selective first. Do not mutate state inside
  `transformInput`. [Spec · S11]
- `OutputTransformation` formats display only (e.g. phone number punctuation)
  without changing stored text. [Spec · S11]
- Passwords: `SecureTextField` (hides input, blocks cut/copy; mobile default shows
  the last typed character briefly). [Spec · S11]

## Validation and errors

- Mechanics: `isError = true` switches the field to the error style;
  `supportingText` shows the message under the field. Show both so the error is
  not conveyed by color alone. Do not flag an empty field before the user has
  typed. [Spec · S12]
- Placement and wording: put the message next to its field; make it specific,
  plain-language, and say how to fix it; keep a neutral, non-blaming tone; keep
  the user's input. [Practice · S40, S41]
- Pair color with an icon; reserve red for errors. [Practice · S41]
- An error summary at the top is fine but never replaces per-field messages.
  Do not report errors only through tooltips. [Practice · S41]
- **Conflict on timing (surface it to the user):** Android's quick guide
  validates on every keystroke [Spec · S12]; NN/g advises waiting until the user
  leaves the field before showing an error [Practice · S41], while noting
  real-time guidance helps where mistakes are common [Practice · S40]. The
  Android page is a code sample, not design guidance, so treat the display timing
  as a per-field design decision.
- Confirm success only on complex fields (usernames, passwords). [Practice · S41]
- Repeated errors on the same field point to a design problem. [Practice · S41]

## Process rules (WCAG 2.2)

- Do not make users re-enter information they already gave in the same process
  (auto-fill or let them select it). [Spec · S35, 3.3.7]
- Authentication must not require memorizing, puzzles, or retyping without an
  alternative or helper. [Spec · S35, 3.3.8]
- A focused field must not be fully hidden by other content you added (sticky
  bars, sheets). [Spec · S35, 2.4.11]

## Pickers

| Need | Picker | Source |
|---|---|---|
| Date inline in a compact layout | Docked `DatePicker` under a read-only field | [Spec · S17] |
| Focused date choice | Modal `DatePickerDialog` | [Spec · S17] |
| User likely knows the date; typing is faster | Modal input (`DisplayMode.Input`) | [Spec · S17] |
| A span of dates | `DateRangePicker` (docked or modal) | [Spec · S17] |

Store dates as `Long?` epoch millis in the parent. [Spec · S17]
Single-value choice from a list: `ExposedDropdownMenuBox` (see `controls.md`).

## Gaps

- Autofill guide (not read)
- Time pickers, sliders, steppers
- Multi-step form / wizard patterns
- `supportingText` character counters and required-field marking
