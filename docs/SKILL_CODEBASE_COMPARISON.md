# `android-management-app-design` Skill vs. Smooth Moves Codebase Comparison

This document compares the rules and recommendations in [SKILL.md](file:///d:/Smooth%20Moves%20(Android%20Native)/docs/skills/android-management-app-design/SKILL.md) (and its `references/` files) against the current Android implementation in `android/`. It highlights what already aligns, where the codebase diverges, and what changes are appropriate—distinguishing **concrete code improvements** from **product/architecture decisions** that should be confirmed with the app owner.

---

## 1. Executive Summary

The Smooth Moves Android app (`com.smoothmoves.app`) already has strong foundations in **accessibility sizing**, **light/dark theming**, **edge-to-edge**, **predictive back**, **determinate progress indicators**, **keyed `LazyColumn`s**, and **Undo snackbars**.

The largest gaps relative to the skill are:
1. **No adaptive layouts or window size classes:** The app locks to a single-column `CenteredScreenPane` (`maxContentWidth = 640.dp`) and a bottom `NavigationBar` at all screen sizes, rather than using `currentWindowAdaptiveInfo().windowSizeClass`, `NavigationSuiteScaffold` / `NavigationRail`, or `ListDetailPaneScaffold`.
2. **Nested `Scaffold`s:** Both `SmoothMovesNavHost` and individual feature screens (`DashboardScreen`, `BoxesScreen`, `BudgetScreen`, `PlanScreen`, `BoxDetailScreen`, `MoveSettingsScreen`, `ScanScreen`, `PeopleSpacesScreen`) wrap themselves in a `Scaffold` with their own `SnackbarHostState`, which can cause inconsistent inset/snackbar behavior.
3. **Legacy value-based `OutlinedTextField`:** All forms use `OutlinedTextField(value, onValueChange)` (including `PasswordVisualTransformation` in `AuthScreen`) instead of the state-based `TextFieldState` / `SecureTextField` APIs recommended for Compose 1.13+ (`composeBom = "2026.05.00"`).
4. **Missing list/interaction polish:** No `Modifier.animateItem()`, no `PullToRefreshBox`, no `SwipeToDismissBox` (though single-tap actions and Undo snackbars already exist), and no `ExposedDropdownMenuBox` for sort/pickers.
5. **Product-level divergences from `references/smooth-moves.md`:** `smooth-moves.md` is explicitly `Example (judgment)`—differences such as 5 bottom tabs (including Scan) vs. 4 tabs + Scan FAB, Firestore offline cache vs. Room + WorkManager, and the absence of a Truck Manifest screen, Notifications, or Glance Widgets reflect v1 product scope and should be confirmed before changing.

---

## 2. Detailed Comparison by Area

### A. Foundations: Theme, Color, Typography, Shape, Spacing, Motion
*Reference: [foundations.md](file:///d:/Smooth%20Moves%20(Android%20Native)/docs/skills/android-management-app-design/references/foundations.md)*

| Rule / Guideline | Current Codebase | Status | Recommended Change |
|---|---|---|---|
| Light & dark `ColorScheme` with paired `on*` roles | `LightColorScheme` and `DarkColorScheme` in [Color.kt](file:///d:/Smooth%20Moves%20(Android%20Native)/android/app/src/main/java/com/smoothmoves/app/ui/theme/Color.kt#L9-L101) define paired `on*` roles plus `ExtendedColors` (`success`, `warning`). | Aligned | Keep. |
| Surface container roles (`surfaceContainerHigh`, etc.) | `Color.kt` does not set `surfaceContainer*` roles; `Dialog`s rely on default `AlertDialog` styling. | Partial | Add `surfaceContainerLow`, `surfaceContainer`, and `surfaceContainerHigh` to `LightColorScheme` / `DarkColorScheme` and use `surfaceContainerHigh` + `MaterialTheme.shapes.extraLarge` for custom dialogs. |
| Dynamic color on API 31+ (`SDK_INT >= S`) | [Theme.kt](file:///d:/Smooth%20Moves%20(Android%20Native)/android/app/src/main/java/com/smoothmoves/app/ui/theme/Theme.kt#L10-L29) uses static brand schemes only. | Open decision | Skill notes dynamic color vs. brand-only is a product decision. Keep static brand scheme unless owner opts into dynamic color. |
| Typography in `sp` for `fontSize` & `lineHeight`, no `sp` padding | [Type.kt](file:///d:/Smooth%20Moves%20(Android%20Native)/android/app/src/main/java/com/smoothmoves/app/ui/theme/Type.kt#L11-L121) defines all 15 M3 styles with `sp` sizes and `lineHeight`, plus `tnum` on display/headlineLarge. [Dimens.kt](file:///d:/Smooth%20Moves%20(Android%20Native)/android/app/src/main/java/com/smoothmoves/app/ui/theme/Dimens.kt) uses `dp` for spacing. | Aligned | Keep. |
| Responsive margins (16dp compact, 24dp medium/expanded) | `SmoothMovesSpacing.screenGutter` is fixed at `16.dp` in [Dimens.kt](file:///d:/Smooth%20Moves%20(Android%20Native)/android/app/src/main/java/com/smoothmoves/app/ui/theme/Dimens.kt#L13). | Gap | Scale horizontal gutter to `24.dp` on medium/expanded window width classes. |
| Motion (`animateItem()`, `AnimatedVisibility`, `SharedTransitionLayout`, `MotionScheme`) | Zero occurrences of `Modifier.animateItem()`, `AnimatedVisibility`, `AnimatedContent`, or `SharedTransitionLayout` across `android/app/src/main/java`. | Missing | Add `Modifier.animateItem()` to `LazyColumn` items (e.g., `BoxesScreen`, `PlanScreen`, `BudgetScreen`) since keys are already present. Consider `AnimatedVisibility` / `AnimatedContent` for state/filter transitions. |

---

### B. System UI & Adaptive Layout
*Reference: [system-ui-and-adaptive.md](file:///d:/Smooth%20Moves%20(Android%20Native)/docs/skills/android-management-app-design/references/system-ui-and-adaptive.md)*

| Rule / Guideline | Current Codebase | Status | Recommended Change |
|---|---|---|---|
| `enableEdgeToEdge()` in `Activity.onCreate()` | Called before `super.onCreate()` in [MainActivity.kt](file:///d:/Smooth%20Moves%20(Android%20Native)/android/app/src/main/java/com/smoothmoves/app/MainActivity.kt#L12). | Aligned | Keep. |
| `android:windowSoftInputMode="adjustResize"` | Set on `MainActivity` in [AndroidManifest.xml](file:///d:/Smooth%20Moves%20(Android%20Native)/android/app/src/main/AndroidManifest.xml#L26). | Aligned | Keep. |
| Predictive back (`enableOnBackInvokedCallback`) | `android:enableOnBackInvokedCallback="true"` in [AndroidManifest.xml](file:///d:/Smooth%20Moves%20(Android%20Native)/android/app/src/main/AndroidManifest.xml#L16); no blocking `BackHandler` overrides found. | Aligned | Add `BackHandler` only where needed for two-pane `ListDetailPaneScaffold` on compact windows. |
| `WindowSizeClass` (`currentWindowAdaptiveInfo()`) | Not used anywhere; `material3-adaptive` is not in [libs.versions.toml](file:///d:/Smooth%20Moves%20(Android%20Native)/android/gradle/libs.versions.toml). | Missing | Add `androidx.compose.material3.adaptive` / `material3-adaptive-navigation-suite` dependencies and compute `windowSizeClass` near `SmoothMovesAppRoot`. |
| `NavigationSuiteScaffold` (bar on compact, rail on medium/expanded) | [SmoothMovesNavHost.kt](file:///d:/Smooth%20Moves%20(Android%20Native)/android/app/src/main/java/com/smoothmoves/app/ui/navigation/SmoothMovesNavHost.kt#L520-L526) always renders `SmoothMovesBottomBar` (`NavigationBar`). | Needs change | Replace `Scaffold` + `SmoothMovesBottomBar` with `NavigationSuiteScaffold` so medium/expanded windows (and non-compact heights) automatically switch to a `NavigationRail`. |
| Top-level destinations & Scan FAB | [AppRoutes.kt](file:///d:/Smooth%20Moves%20(Android%20Native)/android/app/src/main/java/com/smoothmoves/app/ui/navigation/AppRoutes.kt#L30-L66) defines 5 tabs (`HOME`, `BOXES`, `SCAN`, `PLAN`, `BUDGET`). `smooth-moves.md` suggests 4 tabs + Scan as the one `FAB`. | Product decision | Confirm with owner: 5 tabs is within M3's 3–5 destination rule `[Spec · S7, S9]`, so either keeping 5 tabs or moving `SCAN` to a persistent `FAB` is valid. |
| Canonical `ListDetailPaneScaffold` | `BoxesScreen` → `BoxDetailScreen` navigates to a separate route (`AppRoutes.BOX_DETAIL`). | Needs change | Adopt `ListDetailPaneScaffold` for Boxes → Box Detail so expanded windows show list and detail side-by-side while compact windows show one pane with back handling. |
| Nested `Scaffold`s | `SmoothMovesNavHost` has a `Scaffold` ([SmoothMovesNavHost.kt](file:///d:/Smooth%20Moves%20(Android%20Native)/android/app/src/main/java/com/smoothmoves/app/ui/navigation/SmoothMovesNavHost.kt#L469-L532)) AND child screens (`DashboardScreen`, `BoxesScreen`, `BudgetScreen`, `PlanScreen`, `MoveSettingsScreen`, `ScanScreen`, etc.) each create their own `Scaffold` + `SnackbarHostState`. | Needs change | Hoist a single `SnackbarHostState` (or snackbar callback) to the top-level shell, or remove inner `Scaffold`s on tab destinations so padding, IME insets, and snackbars above the bottom bar/rail behave consistently. |

---

### C. Controls & Pickers
*Reference: [controls.md](file:///d:/Smooth%20Moves%20(Android%20Native)/docs/skills/android-management-app-design/references/controls.md)*

| Rule / Guideline | Current Codebase | Status | Recommended Change |
|---|---|---|---|
| `SingleChoiceSegmentedButtonRow` for 2–5 options | Used well in [AuthScreen.kt](file:///d:/Smooth%20Moves%20(Android%20Native)/android/app/src/main/java/com/smoothmoves/app/feature/auth/AuthScreen.kt#L317), [BudgetForms.kt](file:///d:/Smooth%20Moves%20(Android%20Native)/android/app/src/main/java/com/smoothmoves/app/feature/budget/BudgetForms.kt#L538), [LabelsScreen.kt](file:///d:/Smooth%20Moves%20(Android%20Native)/android/app/src/main/java/com/smoothmoves/app/feature/labels/LabelsScreen.kt#L90), [PeopleSpacesScreen.kt](file:///d:/Smooth%20Moves%20(Android%20Native)/android/app/src/main/java/com/smoothmoves/app/feature/people/PeopleSpacesScreen.kt#L228), [PlanScreen.kt](file:///d:/Smooth%20Moves%20(Android%20Native)/android/app/src/main/java/com/smoothmoves/app/feature/plan/PlanScreen.kt#L520), [ScanScreen.kt](file:///d:/Smooth%20Moves%20(Android%20Native)/android/app/src/main/java/com/smoothmoves/app/feature/scan/ScanScreen.kt#L459). | Aligned | Keep. |
| `FilterChip` for filtering | Used in `BoxesScreen`, `BudgetScreen`, `DashboardScreen`, `PlanScreen`, `PeopleSpacesScreen`. | Aligned | Ensure horizontally scrolling `FilterChip` rows (e.g., [BoxesScreen.kt](file:///d:/Smooth%20Moves%20(Android%20Native)/android/app/src/main/java/com/smoothmoves/app/feature/boxes/BoxesScreen.kt#L329-L349), [BudgetScreen.kt](file:///d:/Smooth%20Moves%20(Android%20Native)/android/app/src/main/java/com/smoothmoves/app/feature/budget/BudgetScreen.kt#L723-L745)) have `contentPadding` / peek spacing so off-screen chips are discoverable. |
| `ExposedDropdownMenuBox` for single selection showing current value | Not used anywhere. Sort in [BoxesScreen.kt](file:///d:/Smooth%20Moves%20(Android%20Native)/android/app/src/main/java/com/smoothmoves/app/feature/boxes/BoxesScreen.kt#L314-L326) is an `OutlinedButton` toggle; `PersonPicker` / `SpacePicker` in [EntityPickers.kt](file:///d:/Smooth%20Moves%20(Android%20Native)/android/app/src/main/java/com/smoothmoves/app/ui/components/EntityPickers.kt#L90-L125) use `OutlinedButton` + `AlertDialog`. | Partial | Use `DropdownMenu` or `ExposedDropdownMenuBox` labeled `"Sort by: X"` for sort options. For `PersonPicker` / `SpacePicker`, `AlertDialog` is defensible due to inline "Add New", or can be migrated to `ExposedDropdownMenuBox` / `ModalBottomSheet` for cleaner single-select UX. |
| `ModalBottomSheet` for short secondary tasks | Not used anywhere; secondary flows use `AlertDialog`. | Opportunity | Consider `ModalBottomSheet` for filter/sort panels or quick-add forms instead of tall `AlertDialog`s. |

---

### D. Data Display & Dashboards
*Reference: [data-display.md](file:///d:/Smooth%20Moves%20(Android%20Native)/docs/skills/android-management-app-design/references/data-display.md)*

| Rule / Guideline | Current Codebase | Status | Recommended Change |
|---|---|---|---|
| Determinate `LinearProgressIndicator(progress = { ... })` with text cue | [StatusAndProgressComponents.kt](file:///d:/Smooth%20Moves%20(Android%20Native)/android/app/src/main/java/com/smoothmoves/app/ui/components/StatusAndProgressComponents.kt#L134-L184) and [BudgetScreen.kt](file:///d:/Smooth%20Moves%20(Android%20Native)/android/app/src/main/java/com/smoothmoves/app/feature/budget/BudgetScreen.kt#L682-L689) pair `LinearProgressIndicator` with explicit text counts/percentages and `ProgressBarRangeInfo` semantics. | Aligned | Animate `progress` with `animateFloatAsState` + `ProgressIndicatorDefaults.ProgressAnimationSpec` as recommended in `feedback-and-states.md`. |
| Dashboard single-screen summary & exceptions first | [DashboardScreen.kt](file:///d:/Smooth%20Moves%20(Android%20Native)/android/app/src/main/java/com/smoothmoves/app/feature/dashboard/DashboardScreen.kt#L179-L241) stacks 7 cards vertically (Countdown, BoxProgress with 5 milestone rows, Person Breakdown, Space Breakdown, Quick Actions, Recent Activity, Budget, Next Tasks). | Partial | On compact phones this exceeds one screen. Consider condensing into a tighter summary (e.g., primary packed/loaded progress + exception callouts, collapsing secondary milestones behind tap) and using a 2-column Bento/grid layout on expanded windows. |
| Truck Manifest screen | Not present in `android/`. | Out of current v1 scope | `smooth-moves.md` lists a Manifest tab; confirm with owner if this is a planned v2 feature. |

---

### E. Lists, Detail Views & Search
*Reference: [lists-detail-search.md](file:///d:/Smooth%20Moves%20(Android%20Native)/docs/skills/android-management-app-design/references/lists-detail-search.md)*

| Rule / Guideline | Current Codebase | Status | Recommended Change |
|---|---|---|---|
| `LazyColumn` with stable `key`s | `BoxesScreen`, `BudgetScreen`, `PlanScreen`, and `PeopleSpacesScreen` all use `LazyColumn` with stable `key`s. | Aligned | Add `Modifier.animateItem()` to item cards. |
| `SwipeToDismissBox` + single-tap alternative + Undo | No `SwipeToDismissBox` is used; actions use overflow `DropdownMenu` + `OutlinedButton` + Undo snackbar ([BoxesScreen.kt](file:///d:/Smooth%20Moves%20(Android%20Native)/android/app/src/main/java/com/smoothmoves/app/feature/boxes/BoxesScreen.kt#L498-L561)). | Partial (compliant with WCAG 2.5.7) | Single-tap alternatives and Undo are already implemented. Optionally add `SwipeToDismissBox` for quick box status advance or expense delete while keeping the tap/menu alternatives. |
| `PullToRefreshBox` | Not used anywhere. | Missing | Wrap main list screens (`BoxesScreen`, `PlanScreen`, `BudgetScreen`) in `PullToRefreshBox` if manual refresh/re-sync feedback is desired alongside Firestore listeners. |
| `SearchBar` + `isTraversalGroup` / `traversalIndex` | Search in `BoxesScreen`, `BudgetScreen`, and `PlanScreen` uses a plain `OutlinedTextField`. | Partial | Consider M3 `SearchBar` if search is primary, and wrap search field + filter/results in `semantics { isTraversalGroup = true }` with `traversalIndex` for TalkBack order. |
| No-results state with next step | `BoxesScreen`, `BudgetScreen`, and `PlanScreen` all show clear no-results cards with a `"Clear filters"` button. | Aligned | Keep. |

---

### F. Forms & Data Entry
*Reference: [forms.md](file:///d:/Smooth%20Moves%20(Android%20Native)/docs/skills/android-management-app-design/references/forms.md)*

| Rule / Guideline | Current Codebase | Status | Recommended Change |
|---|---|---|---|
| State-based `TextFieldState` / `rememberTextFieldState()` | All 42 text fields across the app use value-based `OutlinedTextField(value, onValueChange)`. | Needs update | Migrate forms incrementally to `OutlinedTextField(state = ...)` (`TextFieldState`) with `InputTransformation` / `OutputTransformation` to avoid Compose 1.13+ deprecation and cursor/IME glitches. |
| `SecureTextField` for passwords | [AuthScreen.kt](file:///d:/Smooth%20Moves%20(Android%20Native)/android/app/src/main/java/com/smoothmoves/app/feature/auth/AuthScreen.kt#L425-L460) uses `OutlinedTextField` with `PasswordVisualTransformation()`. | Needs update | Migrate password fields (`AuthScreen`, `AccountScreen` re-auth if any) to `SecureTextField`. |
| `isError` + `supportingText` for validation | Used consistently in `AuthScreen`, `AccountScreen`, `MoveSettingsScreen`, `BudgetForms`, etc. | Aligned | Keep; ensure `imeAction = ImeAction.Next` / `Done` is set on all multi-field forms (some fields in `BoxDetailScreen` and `AccountScreen` omit `keyboardOptions`). |
| Modal `DatePickerDialog` storing epoch millis | [MoveDateComponents.kt](file:///d:/Smooth%20Moves%20(Android%20Native)/android/app/src/main/java/com/smoothmoves/app/ui/components/MoveDateComponents.kt#L32-L123) and [ChooseMoveScreen.kt](file:///d:/Smooth%20Moves%20(Android%20Native)/android/app/src/main/java/com/smoothmoves/app/feature/moves/ChooseMoveScreen.kt#L187-L225) use `DatePickerDialog` + `rememberDatePickerState`. | Aligned | Keep. |

---

### G. Feedback, States, Offline & Sync
*Reference: [feedback-and-states.md](file:///d:/Smooth%20Moves%20(Android%20Native)/docs/skills/android-management-app-design/references/feedback-and-states.md)*

| Rule / Guideline | Current Codebase | Status | Recommended Change |
|---|---|---|---|
| Loading / Empty / Error / Offline / Success states | `InMoveTabGate` handles `SyncState.InitialLoad`; `EmptyStateSection` handles empty states with a CTA; `SyncChip` + `WriteFailureFeed` surface offline/sync/error states; `SnackbarHost` handles Undo/saved feedback. | Mostly aligned | Add explicit loading indicators (rather than a static text card in `InMoveTabGate` at [SmoothMovesNavHost.kt](file:///d:/Smooth%20Moves%20(Android%20Native)/android/app/src/main/java/com/smoothmoves/app/ui/navigation/SmoothMovesNavHost.kt#L706-L714)) and ensure offline-blocked actions (e.g., `AccountScreen` save/delete) clearly explain why they are disabled when offline. |
| Offline-first architecture (Room + WorkManager vs. Firestore persistence) | Uses Firebase Firestore offline `PersistentCacheSettings` ([FirestoreProvider.kt](file:///d:/Smooth%20Moves%20(Android%20Native)/android/app/src/main/java/com/smoothmoves/app/data/firestore/FirestoreProvider.kt#L11)) + [SyncStatusMonitor.kt](file:///d:/Smooth%20Moves%20(Android%20Native)/android/app/src/main/java/com/smoothmoves/app/data/session/SyncStatusMonitor.kt). No Room or WorkManager. | Architecture difference | Firestore's built-in persistent cache already provides local-first reads/writes and queued sync without Room/WorkManager; keep this architecture, but verify photo/label offline behavior and last-write-wins conflict visibility (e.g., `BoxHistoryCard` / `RecentActivityCard`). |

---

### H. Settings & Account
*Reference: [settings-and-account.md](file:///d:/Smooth%20Moves%20(Android%20Native)/docs/skills/android-management-app-design/references/settings-and-account.md)*

| Rule / Guideline | Current Codebase | Status | Recommended Change |
|---|---|---|---|
| Concise overview with current values & neutral destructive styling | [MoveSettingsScreen.kt](file:///d:/Smooth%20Moves%20(Android%20Native)/android/app/src/main/java/com/smoothmoves/app/feature/moves/MoveSettingsScreen.kt#L190-L260) shows current move name, date, and currency. [AccountScreen.kt](file:///d:/Smooth%20Moves%20(Android%20Native)/android/app/src/main/java/com/smoothmoves/app/feature/account/AccountScreen.kt#L182-L194) styles `"Delete account"` with `MaterialTheme.colorScheme.error`. | Minor divergence | Settings guidelines suggest neutral styling for destructive actions inside settings lists (reserving bright red for confirmation/errors), though `error` button + confirmation dialog is common in account deletion flows. |
| In-app link to notification channel settings (`ACTION_CHANNEL_NOTIFICATION_SETTINGS`) | Not implemented (no notifications yet). | Missing (tied to Notifications) | Add when notification channels are introduced. |

---

### I. Notifications & Widgets
*Reference: [notifications-and-widgets.md](file:///d:/Smooth%20Moves%20(Android%20Native)/docs/skills/android-management-app-design/references/notifications-and-widgets.md)*

| Rule / Guideline | Current Codebase | Status | Recommended Change |
|---|---|---|---|
| Notification channels + `POST_NOTIFICATIONS` runtime prompt | No `NotificationChannel`, no `POST_NOTIFICATIONS` permission in `AndroidManifest.xml`. | Not implemented | When adding moving-day / task reminders, create a `"Move reminders"` channel (`IMPORTANCE_DEFAULT`, `CATEGORY_REMINDER`) and request `POST_NOTIFICATIONS` on `SDK_INT >= TIRAMISU` in context. |
| Jetpack Glance home-screen widget | No Glance dependency in `libs.versions.toml` and no `AppWidgetProvider`. | Not implemented | Add `androidx.glance:glance-appwidget` for the 2x1 `"Boxes packed"` progress widget if in scope. |

---

### J. Accessibility & Non-Negotiables (`SKILL.md §5`)
*Reference: [accessibility.md](file:///d:/Smooth%20Moves%20(Android%20Native)/docs/skills/android-management-app-design/references/accessibility.md)*

- **48dp minimum touch targets:** Strong compliance via `SmoothMovesTargets` (`floor = 48.dp`, `tier2 = 56.dp`, `tier1 = 64.dp`) used across buttons, chips, and icon buttons.
- **`contentDescription` on icons/images:** Consistently provided on standalone icons and `null` on decorative icons inside labeled buttons/rows.
- **200% font scaling & contrast:** Typography uses `sp` for size and `lineHeight`; `Color.kt` uses high-contrast pairs. Still needs a manual 200% font-size pass and Accessibility Scanner / TalkBack sweep (`accessibility.md` testing checklist).
- **Single-tap alternatives for gestures:** All actions are tap-accessible.

---

## 3. Prioritized Summary of Appropriate Changes

1. **P0 — Fix Shell & Adaptive Layout:**
   - Remove duplicate inner `Scaffold`s on tab screens (`DashboardScreen`, `BoxesScreen`, `BudgetScreen`, `PlanScreen`) and unify snackbar handling in `SmoothMovesNavHost`.
   - Add `material3-adaptive` + `material3-adaptive-navigation-suite`, adopt `NavigationSuiteScaffold` (bar → rail on medium/expanded), and use `ListDetailPaneScaffold` for Boxes → Box Detail.
   - Scale horizontal margins from `16.dp` to `24.dp` on medium/expanded windows.
2. **P1 — Modernize Forms, Lists & Controls:**
   - Migrate `AuthScreen` passwords to `SecureTextField` and form inputs to `TextFieldState`; add missing `keyboardOptions` (`ImeAction.Next`/`Done`) in `BoxDetailScreen` and `AccountScreen`.
   - Add `Modifier.animateItem()` to `LazyColumn` items, `animateFloatAsState` on `LinearProgressIndicator`, `PullToRefreshBox` on list screens, and `ExposedDropdownMenuBox` / `"Sort by: X"` for sort controls.
   - Add `surfaceContainer*` color roles to `Color.kt` and `isTraversalGroup` semantics on search/filter headers.
3. **P2 — Confirm Product Scope with Owner:**
   - Decide on **Scan FAB vs. 5th bottom tab**, **dynamic color on API 31+**, **moving-day notifications**, **Glance widget**, and **Truck Manifest**.
