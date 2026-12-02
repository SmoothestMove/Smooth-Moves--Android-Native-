# 04 — Design system and accessibility rules

A fresh design for Smooth Moves: calm, high-contrast, legible at arm's length with one hand. **Layouts are malleable** (see `03_SCREENS_AND_FUNCTIONS.md`); these tokens and rules are not. Implement them as a Material 3 theme in `ui/theme/` so screens contain no literals (G25). Contrast figures below were computed with the WCAG relative-luminance formula when this document was written.

## 1. Principles
1. **Calm and clear**, not decorative: neutral surfaces, one brand colour, colour used for meaning, not ornament.
2. **Glanceable on moving day:** large type for the important number, status shown with text + icon + colour, generous spacing.
3. **Thumb-first:** primary actions in the lower half of the screen; ≥ 48 dp targets, 56 dp for the frequent ones (scan, advance status, Undo).
4. **Light and dark are both complete**; follow the system setting; no screen hard-codes a theme.
5. **Meaning is never colour-only.**

## 2. Colour tokens (Material 3 roles)

| Role | Light | Dark |
|---|---|---|
| `background` | `#F6F7F5` | `#0E1312` |
| `surface` | `#FFFFFF` | `#151B1A` |
| `surfaceVariant` | `#E9EDEB` | `#222A28` |
| `onSurface` | `#1A1D1C` | `#E2E8E6` |
| `onSurfaceVariant` | `#46504C` | `#B6C0BC` |
| `outline` | `#707B77` | `#8A9792` |
| `primary` / `onPrimary` | `#0F766E` / `#FFFFFF` | `#5FD6C9` / `#00201D` |
| `primaryContainer` / `onPrimaryContainer` | `#CDEBE6` / `#00302C` | `#00504A` / `#B9F2EA` |
| `secondary` / `onSecondary` | `#9A4A07` / `#FFFFFF` | `#F2B173` / `#3D1D00` |
| `error` / `onError` | `#B3261E` / `#FFFFFF` | `#F2B8B5` / `#601410` |
| `errorContainer` / `onErrorContainer` | `#F9DEDC` / `#410E0B` | `#8C1D18` / `#F9DEDC` |
| `success` (extended) | `#1B6B2F` | `#8FD99B` |
| `successContainer` / `onSuccessContainer` (extended) | `#D4EED7` / `#0B3A16` | `#12501F` / `#C9F0CE` |
| `warning` (extended) | `#8A5300` | `#F5C36B` |
| `warningContainer` / `onWarningContainer` (extended) | `#FFE6BF` / `#442A00` | `#5C3900` / `#FFE6BF` |

Define `success` and `warning` as an extension of the theme (`LocalExtendedColors`), because Material 3 has no such roles.

**Measured contrast (text pairs need ≥ 4.5:1; `outline` is non-text and needs ≥ 3:1):**

| Pair | Light | Dark |
|---|---|---|
| `onSurface` on `surface` | 16.98 | 14.06 |
| `onSurface` on `background` | 15.80 | 15.10 |
| `onSurfaceVariant` on `surface` | 8.36 | 9.35 |
| `onSurfaceVariant` on `surfaceVariant` | 7.08 | 7.87 |
| `primary` on `surface` (links, text buttons) | 5.47 | 9.93 |
| `onPrimary` on `primary` | 5.47 | 9.76 |
| `onPrimaryContainer` on `primaryContainer` | 11.39 | 7.55 |
| `secondary` on `surface` / `onSecondary` on `secondary` | 6.26 / 6.26 | 9.40 / 8.23 |
| `error` on `surface` / `onError` on `error` | 6.54 / 6.54 | 10.22 / 7.66 |
| `onErrorContainer` on `errorContainer` | 12.77 | 7.17 |
| `success` on `surface` / `onSuccessContainer` on `successContainer` | 6.58 / 10.43 | 10.44 / 7.68 |
| `warning` on `surface` / `onWarningContainer` on `warningContainer` | 6.33 / 10.98 | 10.72 / 8.49 |
| `outline` on `surface` / on `background` (non-text) | 4.39 / 4.08 | 5.75 / 6.18 |

If you change any value, recompute and keep every pair above its threshold (a unit test can compute these from the theme).

### Box status chips (always **text + icon + colour**)
| Status | Icon (suggested) | Container / text (light) | Container / text (dark) | Contrast (light / dark) |
|---|---|---|---|---|
| `PREPARED` | label / sell | `#E3E7E5` / `#2A312F` | `#2C3432` / `#D5DBD9` | 10.66 / 9.10 |
| `PACKED` | inventory_2 | `#DAE7FF` / `#0A2A5E` | `#16305C` / `#CFE0FF` | 11.19 / 9.78 |
| `LOADED` | local_shipping | `#FFE6BF` / `#442A00` | `#5C3900` / `#FFE6BF` | 10.98 / 8.49 |
| `DELIVERED` | home | `#CDEBE6` / `#00302C` | `#00504A` / `#B9F2EA` | 11.39 / 7.55 |
| `UNPACKED` | check_circle | `#D4EED7` / `#0B3A16` | `#12501F` / `#C9F0CE` | 10.43 / 7.68 |

### Person / space / category palette (stored as keys; contract §1)
Used as **fills** with white text or icon on top: `BLUE #1D4ED8` (6.70), `RED #B91C1C` (6.47), `GREEN #15803D` (5.02), `PURPLE #7E22CE` (6.98), `ORANGE #C2410C` (5.18), `TEAL #0F766E` (5.47), `PINK #BE185D` (6.04), `SLATE #475569` (7.58) — white-on-fill contrast in parentheses, all ≥ 4.5. **Do not use these colours as text or thin icons on a dark surface** (against `#151B1A` they measure only 2.3–3.5:1): in dark theme keep the fill + white label and write the name in `onSurface` beside it. Each swatch has a spoken name (its key in words). Fixed keys mean no code ever parses a colour from data.

## 3. Typography
Use the Material 3 type scale with the system default font (no custom font files). Roles: `headlineSmall` (screen titles), `titleLarge/Medium` (card titles), `bodyLarge` (16 sp, default text), `bodyMedium` (14 sp, secondary), `labelLarge` (buttons, chips), `labelMedium` (12 sp, captions). **Nothing smaller than 12 sp.** Key numbers on the dashboard (progress, countdown) use `displaySmall`/`headlineLarge`. Text uses `sp` and containers use `heightIn(min=…)` so 200% font scale never clips content.

## 4. Spacing, shape, elevation, motion
- **Spacing scale (dp):** 4, 8, 12, 16, 24, 32; screen gutter 16; card padding 16; list item vertical padding 12.
- **Shape:** small 8, medium 12, large 16; bottom sheets and dialogs 24 on the top corners/all corners; chips 8; avatars circular.
- **Elevation:** flat design — rely on tonal surfaces and 1 dp borders (`outline` at 40% opacity is allowed for dividers only). No heavy shadows.
- **Motion:** short (≤ 200 ms) standard Material transitions; respect the system "remove animations" setting; nothing that moves continuously.
- Dashboard and cards use `surface` on `background`; the bottom bar is the Material 3 `NavigationBar`.

## 5. Components (build once, reuse everywhere)
`StatusChip`, `PersonChip`/`ColorChip` (swatch + spoken name), `QrCode`, `ProgressRow` (label, `n/total`, %, bar), `SyncChip`, `EmptyState` (icon, sentence, primary action), `ErrorState` (message, retry), `ConfirmDialog`, `UndoSnackbar`, `PersonPicker`, `SpacePicker`, `MoneyField` (locale-aware, inline error), `DateField` (opens `DatePicker`), `FormScaffold` (one shared form layout for add and edit), `SectionCard`. A screen composes these; it does not invent its own variants (G27).

## 6. Iconography
A fixed set of about 30 Material Symbols added as vector drawables (labels, box, truck, home, check, camera, flash, qr, person, room, calendar, wallet, edit, delete, undo, share, copy, add, search, filter, settings, warning, cloud states, sync, lock, back, close, more). Decorative icons have `contentDescription = null`; informative and icon-only buttons are labelled. Do not add the full icon library (G29).

## 7. States every screen has
| State | Rule |
|---|---|
| Loading | Skeleton or progress announced as "Loading"; first load of a move says "Downloading your move…" |
| Empty | Say what belongs here and offer the primary action ("No boxes yet. Make labels"). Never a bare `0`. |
| Error | Plain-language cause and a retry or next step; no technical text. |
| Offline | Local actions work without any warning; the sync chip shows state; network-only actions explain themselves. |
| Success | Confirmation after the data is durable locally ("Saved. Will sync when online."). |
| Destructive | Undo snackbar ≥ 8 s; named confirmation only for irreversible server-side actions. |

## 8. Accessibility rules
1. Touch targets ≥ 48 × 48 dp (use `minimumInteractiveComponentSize()` on custom clickables); frequent actions 56 dp.
2. Every control has a name; related text is merged so a screen reader reads one sentence per row ("Kitchen 3, Packed, owner Sam, 12 items").
3. Custom controls expose role and state (tabs `selected`, toggles `toggleable`, progress `progressBarRangeInfo` with a text value).
4. Charts, progress, status and sync states have a **text alternative**; nothing depends on colour alone.
5. Text contrast ≥ 4.5:1 (≥ 3:1 for ≥ 18 sp or 14 sp bold); non-text UI ≥ 3:1; verified in both themes.
6. Layouts verified at 200% font scale and at a 320 dp-wide window; edge-to-edge with correct `WindowInsets` (status/navigation bars and the keyboard never hide content or actions; the focused field scrolls into view).
7. Focus order follows visual order; dialogs trap and restore focus.
8. Haptics and sounds never carry meaning alone; announce dynamic changes (scan result, sync state, Undo availability).
9. Static checks cannot certify accessibility: finish with the Accessibility Scanner and a TalkBack walk-through of scanning a box, changing its status, adding an expense, and completing a task, on a real device.

## 9. Review checklist (use on every UI change)
- [ ] No literal colours, sizes, shapes or text in the composable (tokens and `strings.xml` only).
- [ ] Light and dark reviewed; contrast measured for any new colour.
- [ ] ≥ 48 dp targets; icon-only controls labelled; meaning not colour-only.
- [ ] Loading, empty, error, offline and success states exist and are strings.
- [ ] Rotation and process death keep the user's place and drafts.
- [ ] 200% font scale and a narrow window checked.
- [ ] Destructive action has Undo or a named confirmation.
- [ ] A screen reader reads each row as one meaningful sentence.
- [ ] One shared form for add and edit; no copy-pasted dialog.
