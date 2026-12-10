# System UI and adaptive layout

Tags and source IDs resolve in `sources.md`.

## Edge-to-edge

- Apps targeting Android 15 (API 35)+ get edge-to-edge enforced. On earlier
  versions, set it up yourself or the app may draw solid colors behind system bars
  and fail to animate with the keyboard. [Spec · S2]
- Call `enableEdgeToEdge()` in `Activity.onCreate()` before `setContent`. System
  bars become transparent, except 3-button navigation, which gets a translucent
  scrim. [Spec · S2]
- Set `android:windowSoftInputMode="adjustResize"` so the app receives IME insets
  and can pad content when the keyboard opens. [Spec · S2]
- Apply insets to anything that must stay visible or tappable. Main inset types:
  system bars and display cutouts. [Spec · S2]
- Do not leave interactive elements where they overlap system bars or gesture
  areas. In desktop windowing there is always a caption bar, so use
  `WindowInsets.systemBars` / `WindowInsets.captionBar`. [Spec · S2]
- Set `isAppearanceLightStatusBars` so status icons contrast with your background.
  `window.isNavigationBarContrastEnforced = false` removes the 3-button scrim.
  [Spec · S2]
- Body content continues under navigation and system bar regions. [Spec · S8]

## Predictive back

- Enabled by default; no opt-in flag needed. Opt out with
  `android:enableOnBackInvokedCallback="false"` (app or per activity). [Spec · S3]
- Android 13 added the platform API; from Android 15, system back-to-home,
  cross-task, and cross-activity animations appear for opted-in apps. [Spec · S3]
- Compose: `BackHandler` to intercept back; `PredictiveBackHandler`
  (activity-compose 1.8.0+) to animate with gesture progress and reset on
  cancellation. [Spec · S3]
- Do not use high-priority callbacks (`PRIORITY_DEFAULT`, `PRIORITY_OVERLAY`) for
  logging or business logic; they consume the event and suppress predictive
  animations. Migrate `onBackPressed` / `KEYCODE_BACK` to
  `OnBackPressedCallback`. [Spec · S3]
- In list-detail on small screens, add a `BackHandler` when only the detail pane
  shows. [Spec · S5]

## Window size classes

| Width class | Range |
|---|---|
| Compact | < 600dp |
| Medium | 600 to < 840dp |
| Expanded | 840 to < 1200dp |
| Large (opt-in) | 1200 to < 1600dp |
| Extra-large (opt-in) | ≥ 1600dp |

Height: compact < 480dp, medium 480 to < 900dp, expanded ≥ 900dp. [Spec · S4]

- Get it with `currentWindowAdaptiveInfo().windowSizeClass`; it updates at
  runtime. Compute near the top of the UI and pass derived state down. [Spec · S4]
- Prioritize width. Check height for landscape phones and flippables, where
  two-pane layouts are usually impractical. [Spec · S4]
- Size classes describe the window, not the device. Never use them for
  `isTablet` checks. Expect changes at runtime (rotation, split screen, folding).
  [Spec · S4]
- Design expanded first, then decide whether medium needs its own layout. Test at
  each breakpoint. [Spec · S4]

## Top-level navigation

- **Navigation bar:** 3-5 top-level destinations of equal importance, compact
  windows, consistent across screens. [Spec · S7, S9]
- **Navigation rail:** large-screen equivalent. Do not reuse the bottom bar on
  large screens. Medium can use a rail or horizontal items. [Spec · S7]
- **Modal drawer:** more than five destinations, but less ideal because users
  must reach the top bar on compact sizes. [Spec · S7]
- **Tabs and bottom app bar:** secondary navigation; tabs group sibling content.
  [Spec · S7]
- **`NavigationSuiteScaffold`** switches automatically: bar when width or height
  is compact (or tabletop posture), rail otherwise. Override with `layoutType`
  (e.g. permanent drawer on expanded). Keep the destination list small; use
  theme colors, not hard-coded ones. [Spec · S6]
- Give each destination an icon with `contentDescription` and a text label (the
  documented pattern). [Spec · S6, S9]

## Actions

- **FAB:** one at a time, for the highest-importance action; pin it with
  `Scaffold`. [Spec · S7]
- **Top bar:** secondary actions. **Overflow menu:** actions not needed promptly
  or often. Secondary actions may sit inline next to related content. [Spec · S7]
- Android's settings guidelines discourage overflow menus for discoverable
  actions, since users may not find them. [Practice · S34]

## Canonical layouts

| Layout | Use when | API | Adaptation |
|---|---|---|---|
| List-detail | A list whose items open to standalone detail | `ListDetailPaneScaffold` + `rememberListDetailPaneScaffoldNavigator()` | Expanded: side by side. Medium/compact: one pane at a time; back returns to list. State kept on resize. |
| Supporting pane | Secondary content only makes sense next to the main content | `SupportingPaneScaffold` | Expanded: about 70/30. Medium: even split or sheet. Compact: below main or in a bottom sheet. |
| Feed | Many similar items (cards) | `LazyVerticalGrid(GridCells.Adaptive(minSize))` | One column on compact, more as width grows; `maxLineSpan` for full-width headers. |

[Spec · S5]. Both scaffolds need `@OptIn(ExperimentalMaterial3AdaptiveApi::class)`.
[Spec · S5]

- On compact screens, keep every essential detail reachable even if it needs an
  extra tap (e.g. a filter panel beside a list on large screens becomes its own
  screen on compact). [Practice · S56]

## Gaps

- Window insets detail pages (rulers, `windowInsetsPadding`, IME animation)
- The exact Android version where predictive back became default for all apps
  (the source does not name one)
- Foldable postures beyond tabletop
