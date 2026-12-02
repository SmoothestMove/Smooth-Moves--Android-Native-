# 04 — Design system and accessibility rules

The visual and interaction scheme for Smooth Moves: **calm, high-contrast, colour-blind-safe, one-handed.** Every choice here is traced to evidence (or flagged as judgment) in `06_DESIGN_RESEARCH.md`; read it to challenge a decision, not to implement one. **Layouts are malleable** (see `03_SCREENS_AND_FUNCTIONS.md`); the tokens and rules below are not. Implement them as a Material 3 theme in `ui/theme/` so screens contain no literals (G25). All contrast figures were computed with the WCAG relative-luminance formula when this document was written; the unit test U-THM-01 recomputes them.

## 1. Principles (each with its research basis)
1. **Thumb-first.** About half of touching users hold a phone one-handed (R1). Primary actions sit in the lower half, are full-width or centred, and layouts are not mirrored for handedness.
2. **Big where it repeats.** Targets are tiered (§6) because Android's 48 dp minimum is 7.6 mm, below the ~9–10 mm research minimum (R4, R5).
3. **Never colour alone.** About 1 in 12 men and 1 in 200 women have colour-vision deficiency (R6). Every status, state and identity also has text and/or an icon.
4. **High contrast with margin.** Glare erodes contrast and no outdoor target exists, so primary text and key actions are designed to ≥ 7:1 (judgment, R9); everything else ≥ 4.5:1.
5. **Calm and quiet.** One primary action per screen, little on screen, plain words, Undo not confirmation (R18, judgment).
6. **Both themes, equal quality.** Dark-mode adoption cannot be generalised (R12), so light and dark are both complete and follow the system; no in-app theme switch.
7. **Phone first.** 99.96% of phones in portrait are compact width (R17): single pane; wider windows centre the same layout at a maximum content width.

## 2. Colour tokens (Material 3 roles)

| Role | Light | Dark |
|---|---|---|
| `background` | `#F5F7FA` | `#0D1117` |
| `surface` | `#FFFFFF` | `#151B23` |
| `surfaceVariant` | `#E7EBF1` | `#212A35` |
| `onSurface` | `#11161C` | `#E6EBF2` |
| `onSurfaceVariant` | `#424B57` | `#B4BECC` |
| `outline` | `#5F6B7A` | `#8B98A8` |
| `primary` / `onPrimary` | `#1E40AF` / `#FFFFFF` | `#AFC6FF` / `#0A2263` |
| `primaryContainer` / `onPrimaryContainer` | `#DBE5FF` / `#0A1F4D` | `#1B3A8C` / `#DBE5FF` |
| `secondary` / `onSecondary` | `#3D4F6B` / `#FFFFFF` | `#B9C7E0` / `#1B2A44` |
| `error` / `onError` | `#B3261E` / `#FFFFFF` | `#F2B8B5` / `#601410` |
| `errorContainer` / `onErrorContainer` | `#F9DEDC` / `#410E0B` | `#8C1D18` / `#F9DEDC` |
| `success` (extended) | `#1B6B2F` | `#8FD99B` |
| `successContainer` / `onSuccessContainer` (extended) | `#D4EED7` / `#0B3A16` | `#12501F` / `#C9F0CE` |
| `warning` (extended) | `#8A5300` | `#F5C36B` |
| `warningContainer` / `onWarningContainer` (extended) | `#FFE6BF` / `#442A00` | `#5C3900` / `#FFE6BF` |

`success` and `warning` are extended roles (`LocalExtendedColors`): Material 3 has none. **Dynamic (wallpaper) colour is not used** (see the options table in `06_DESIGN_RESEARCH.md`). Semantic colours (`success`, `warning`, `error`) are **always accompanied by an icon and words**: check, triangle, octagon.

**Measured contrast** (target: **≥ 7** for primary reading text and key actions, **≥ 4.5** elsewhere, **≥ 3** non-text):

| Pair | Light | Dark | Target |
|---|---|---|---|
| `onSurface` on `surface` | 18.18 | 14.45 | 7 |
| `onSurface` on `background` | 16.94 | 15.80 | 7 |
| `onSurfaceVariant` on `surface` | 8.84 | 9.22 | 7 |
| `onSurfaceVariant` on `surfaceVariant` | 7.39 | 7.72 | 4.5 |
| `primary` on `surface` (links, text buttons) | 8.72 | 10.18 | 7 |
| `onPrimary` on `primary` (buttons) | 8.72 | 8.68 | 7 |
| `onPrimaryContainer` on `primaryContainer` | 12.66 | 8.21 | 7 |
| `secondary` on `surface` / `onSecondary` on `secondary` | 8.30 / 8.30 | 10.15 / 8.42 | 4.5 |
| `error` on `surface` / `onError` on `error` | 6.54 / 6.54 | 10.14 / 7.66 | 4.5 |
| `onErrorContainer` on `errorContainer` | 12.77 | 7.17 | 7 |
| `success` on `surface` / `onSuccessContainer` on `successContainer` | 6.58 / 10.43 | 10.36 / 7.68 | 4.5 / 7 |
| `warning` on `surface` / `onWarningContainer` on `warningContainer` | 6.33 / 10.98 | 10.64 / 8.49 | 4.5 / 7 |
| `outline` on `surface` / on `background` (non-text) | 5.43 / 5.06 | 5.90 / 6.45 | 3 |

If you change a value, recompute and keep every pair at or above its target.

## 3. Box status: an ordered lightness ramp
Status is **ordered** (PREPARED → UNPACKED), so it is shown as a ramp whose **lightness changes monotonically**; lightness order survives every simulated colour-vision deficiency (R11, computed in `06_` §4). Always **text + icon + chip colour**. PREPARED is drawn as an outlined chip (no fill beyond a faint tint).

| Status | Icon (suggested) | Light: container / text (contrast) | Dark: container / text (contrast) |
|---|---|---|---|
| `PREPARED` | sell | `#EEF1F4` / `#2A312F` (11.73) | `#2A312F` / `#D5DBD9` (9.48) |
| `PACKED` | inventory_2 | `#D6E2FF` / `#0A1F4D` (12.30) | `#2B4486` / `#E4ECFF` (7.80) |
| `LOADED` | local_shipping | `#A9C3FF` / `#0A1F4D` (9.07) | `#4767C4` / `#FFFFFF` (5.24) |
| `DELIVERED` | home | `#6F95F0` / `#001236` (6.35) | `#7C9DF0` / `#05163F` (6.65) |
| `UNPACKED` (done) | check_circle | `#1B6B2F` / `#FFFFFF` (6.58) | `#8FD99B` / `#0B2A12` (9.28) |

Chips are ≥ 32 dp tall with 12 sp or larger labels; as a control (tap to change status) the touch area is 56 dp.

## 4. Person, space and category colours (stored as keys; contract §1)
Eight keys, used as **fills with a white label/icon** (white-on-fill contrast in parentheses, all ≥ 4.5): `BLUE #0369A1` (5.93), `RED #B91C1C` (6.47), `GREEN #15803D` (5.02), `PURPLE #7E22CE` (6.98), `ORANGE #C2410C` (5.18), `TEAL #0F766E` (5.47), `PINK #BE185D` (6.04), `SLATE #475569` (7.58). `BLUE` is deliberately cyan-leaning so it is not mistaken for the brand blue (`#1E40AF`) used by buttons.

**Colour alone cannot identify all eight people.** Under simulated colour blindness some pairs fall below a clear-difference threshold (worst: Slate–Pink 4.1, Orange–Pink 4.7, Teal–Green 5.5, Blue–Teal 7.8; see `06_` §4). Therefore:
- A person's **initials** are always shown with their colour, and a name appears beside it; colour is a convenience.
- New people get colours **in this order**, chosen so each next colour is as different as possible from those already used under all four vision types: **ORANGE, BLUE, PURPLE, SLATE, GREEN, RED, TEAL, PINK** (the first five are at least 13 apart; the sixth, 10.8). The user can change it.
- In dark theme, swatches get a 1.5 dp ring in `outline`, because the fills measure only 2.3–3.5:1 against the dark surface; **never use these colours as text or thin icons on a dark surface**.
- Each swatch has a spoken name (its key in words).

## 5. Typography
Material 3 type scale, the system font (no font files). Roles: `headlineSmall` (screen titles), `titleLarge/Medium` (card titles), **`bodyLarge` 16 sp (default text)**, `bodyMedium` 14 sp (secondary), `labelLarge` (buttons, chips), `labelMedium` 12 sp (captions). **Nothing below 12 sp.** Key numbers (progress, countdown, budget remaining) use `headlineLarge`/`displaySmall` with `tabular` figures. Text sizes are `sp`; containers use `heightIn(min=…)` so **200% font scale never clips** content. Sentence case; no all-caps for more than a word; line length ≤ ~65 characters on wide windows.

## 6. Targets, reach, spacing
| Tier | Use for |
|---|---|
| **Tier 1: 64 dp (10.2 mm)** | Actions repeated with full hands: scan shutter/target, advance status, Undo, complete-task checkbox/row action, primary buttons on forms |
| **Tier 2: 56 dp (8.9 mm)** | List rows, form fields, chips acting as controls, bottom-bar items |
| **Floor: 48 dp (7.6 mm)** | Secondary icon-only buttons only, with ≥ 8 dp between neighbours |
Physical sizes follow from dp = 1/160 inch. Rules: ≥ 8 dp gap between adjacent targets; destructive actions never adjacent to frequent ones (gap ≥ 16 dp, or in an overflow menu); primary actions in the **lower half**, full width or centred; **one primary action per screen**; bottom navigation with 5 items (Material's limit is 3–5). Custom `clickable`s apply `minimumInteractiveComponentSize()` or the tier size.

## 7. Layout, spacing, shape, motion
- **Compact first:** single pane at all widths; on windows ≥ 600 dp the same layout is centred with a **maximum content width of 640 dp**. No two-pane layouts in v1.
- **Spacing scale (dp):** 4, 8, 12, 16, 24, 32; screen gutter 16; card padding 16; list-row vertical padding 12.
- **Shape:** small 8, medium 12, large 16; dialogs and sheets 24; chips 8; avatars circular.
- **Elevation:** flat. Tonal surfaces and 1 dp borders (`outline`) instead of shadows.
- **Motion:** ≤ 200 ms standard Material transitions; respect the system "remove animations" setting; nothing animates continuously.
- **Edge to edge** with correct `WindowInsets`; the keyboard and system bars never hide content or actions; the focused field scrolls into view.

## 8. Components (build once, reuse)
`StatusChip`, `PersonChip`/`ColorChip` (swatch + initials + spoken name), `QrCode`, `ProgressRow` (label, `n/total`, %, bar), `SyncChip`, `EmptyState`, `ErrorState`, `ConfirmDialog`, `UndoSnackbar`, `PersonPicker`, `SpacePicker`, `MoneyField`, `DateField`, `FormScaffold` (one shared layout for add and edit), `SectionCard`. Screens compose these and invent no variants (G27).

## 9. Icons
A fixed set of about 30 Material Symbols as vector drawables (label/sell, box, truck, home, check, camera, flash, qr, person, room, calendar, wallet, edit, delete, undo, share, copy, add, search, filter, settings, warning, error, cloud states, sync, lock, back, close, more). Decorative icons have `contentDescription = null`; informative and icon-only buttons are labelled. Do not add the full icon library (G29).

## 10. States every screen has
| State | Rule |
|---|---|
| Loading | Skeleton or progress announced as "Loading"; the first load of a move says "Downloading your move…" |
| Empty | Say what belongs here and offer the primary action ("No boxes yet. Make labels"). Never a bare `0`. |
| Error | Plain-language cause and a retry or next step; no technical text. |
| Offline | Local actions work with no warning; the sync chip shows state; network-only actions explain themselves. |
| Success | Confirmation after the data is durable locally ("Saved. Will sync when online."). |
| Destructive | Undo snackbar ≥ 8 s; a named confirmation only for irreversible server-side actions. |

## 11. Accessibility rules
1. Target tiers per §6 (never below 48 dp).
2. Every control has a name; related text is merged so a screen reader reads one sentence per row ("Kitchen 3, Packed, owner Sam, 12 items").
3. Custom controls expose role and state (tabs `selected`, toggles `toggleable`, progress `progressBarRangeInfo` with a text value).
4. Charts, progress, status and sync states have a text alternative; nothing depends on colour alone.
5. Contrast per §2, in both themes; non-text UI ≥ 3:1.
6. Verified at **200% font scale** and a 320 dp-wide window; keyboards and bars never hide content.
7. Focus order follows visual order; dialogs trap and restore focus.
8. Haptics and sounds never carry meaning alone; announce dynamic changes (scan result, sync state, Undo availability).
9. Review colour with a **colour-blindness simulator** (protan, deutan, tritan) and **outdoors in bright light on a real phone** (`05_TEST_PLAN.md` D-DEV-07). Static checks cannot certify accessibility: finish with the Accessibility Scanner and a TalkBack walk-through.

## 12. Review checklist (every UI change)
- [ ] No literal colours, sizes, shapes or text in the composable (tokens and `strings.xml` only).
- [ ] Light and dark reviewed; contrast measured for any new colour; primary text and key actions ≥ 7:1.
- [ ] Tier-1 actions are 64 dp, in the lower half; no target below 48 dp; ≥ 8 dp gaps.
- [ ] Meaning not colour-only; checked in a colour-blindness simulator.
- [ ] Loading, empty, error, offline and success states exist and are strings.
- [ ] Rotation and process death keep the user's place and drafts.
- [ ] 200% font scale and a narrow window checked.
- [ ] Destructive action has Undo or a named confirmation.
- [ ] A screen reader reads each row as one meaningful sentence.
- [ ] One shared form for add and edit; no copy-pasted dialog.
