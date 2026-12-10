# Foundations: theme, color, type, shape, spacing, motion

Tags and source IDs resolve in `sources.md`.

## Theme setup

- An M3 theme has three subsystems (color scheme, typography, shapes), passed to
  `MaterialTheme(colorScheme, typography, shapes)`. Components pick them up
  automatically. [Spec · S1]
- Some M3 APIs need `@OptIn(ExperimentalMaterial3Api::class)`. [Spec · S1]
- **Brand theming** (this skill's chosen approach): keep stock M3 components and
  behavior; customize color, type, and shape through the theme. Do not hard-code
  colors in components; read `MaterialTheme.colorScheme`, `.typography`, and
  `.shapes`. [Spec · S1, S6]

## Color

- The scheme derives from five key colors, each mapped to a 13-tone palette. [Spec · S1]
- Roles: **primary** for prominent elements (main buttons, active states);
  **secondary** for less prominent ones such as filter chips; **tertiary** for
  contrasting accents. [Spec · S1]
- Every role has a container variant and an `on` variant. Always pair them
  (`onPrimary` on `primary`, `onPrimaryContainer` on `primaryContainer`) to keep
  contrast accessible. [Spec · S1]
- Generate both schemes with Material Theme Builder (exports `Color.kt` and
  `Theme.kt` with `lightColorScheme()` / `darkColorScheme()`); switch with
  `isSystemInDarkTheme()`. [Spec · S1]
- **Dynamic color** needs Android 12 (API 31). Check
  `Build.VERSION.SDK_INT >= Build.VERSION_CODES.S` and fall back to the static
  brand scheme on Android 10-11. APIs: `dynamicLightColorScheme(context)`,
  `dynamicDarkColorScheme(context)`. [Spec · S1]
- **Decision for the app owner:** dynamic color replaces brand colors with
  wallpaper-derived ones. With minSdk 29, a brand scheme is required anyway (the
  fallback); whether to also offer dynamic color on API 31+ is a product choice,
  not a rule. [Spec · S1]
- Contrast minimums: 4.5:1 text (3:1 large), 3:1 for UI components and meaningful
  graphics; color is never the only signal. [Spec · S37]

## Typography

- M3 `Typography` has 15 styles: display, headline, title, body, label, each in
  large/medium/small. Default font is Roboto. [Spec · S1]
- Override only the styles you need. M3 has no `defaultFontFamily`; set
  `fontFamily` on each `TextStyle`. [Spec · S1]
- Text sizes in `sp`; define `lineHeight` in `sp` too, or it will not scale and
  text looks cramped. Do not use `sp` for padding, because nonlinear scaling makes
  `sp` values non-additive (4sp + 20sp may not equal 24sp). [Spec · S27]

## Shape

- `Shapes` has five sizes: `extraSmall`, `small`, `medium`, `large`,
  `extraLarge`. Apply theme-wide or per component. `RectangleShape` and
  `CircleShape` are also available. [Spec · S1]
- Custom dialogs: use `MaterialTheme.shapes.extraLarge` with the
  `surfaceContainerHigh` color. [Spec · S14]

## Spacing and layout grid

- Standard horizontal margin on compact windows is 16dp; margins should grow on
  larger windows. Body content and actions stay within the margins. [Spec · S8]
- Establish consistent spacing between like elements. [Spec · S8]
- SAP Fiori for Android uses 16dp margins on compact and 24dp on medium/expanded,
  a 24dp spacer between panes, and 4dp increments for internal spacing.
  [Practice · S56]
- Use `contentPadding` (not outer padding) on lazy lists so first/last items are
  inset, and `Arrangement.spacedBy()` for gaps between items. [Spec · S18]

## Motion

| Need | Compose API | Source |
|---|---|---|
| Show/hide an element | `AnimatedVisibility` | [Spec · S28] |
| Container grows/shrinks with content | `Modifier.animateContentSize()` | [Spec · S28] |
| Swap different content (counter, state layout) | `AnimatedContent` | [Spec · S28] |
| One property (alpha, color, size) | `animate*AsState` | [Spec · S28] |
| Several properties in sync from one state | `Transition` / `updateTransition` | [Spec · S28] |
| Thumbnail → detail hero transition | `SharedTransitionLayout` + `sharedElement` / `sharedBounds` | [Spec · S28] |
| Continuous motion (loading pulse) | `InfiniteTransition` | [Spec · S28] |
| List item add/remove/move | `Modifier.animateItem()` (requires item keys) | [Spec · S18] |

- **Motion scheme:** M3 has a standard and an expressive `MotionScheme`, each
  offering fast/default/slow specs in two families. Use **spatial** specs for
  shape or bounds changes (they may overshoot) and **effects** specs for color or
  alpha (no overshoot). `MotionScheme.expressive()` is marked
  `@ExperimentalMaterial3ExpressiveApi`. [Spec · S29]
- The expressive scheme is described as Material's recommendation for prominent
  UI and hero interactions. [Spec · S29]
- **Reduced motion:** Android's "Remove animations" setting sets the animator
  duration scale to 0. Compose (1.2+) respects it automatically; Views and
  third-party animation code may need a manual check of
  `Settings.Global.ANIMATOR_DURATION_SCALE`. [Practice · S58]
- Avoid animated text and excessive motion when signalling errors; a subtle icon
  animation is acceptable. [Practice · S41]

## Gaps

- m3.material.io color, type, shape, and motion pages (not retrievable)
- `MaterialExpressiveTheme` guidance page (fetch failed); only the `MotionScheme`
  reference was read
- Material duration/easing tokens and recommended transition patterns between
  screens
- Icon style guidance (Material Symbols)
