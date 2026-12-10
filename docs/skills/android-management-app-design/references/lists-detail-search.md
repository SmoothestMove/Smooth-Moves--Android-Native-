# Lists, detail, and search

Tags and source IDs resolve in `sources.md`.

## Lists

- Use `LazyColumn` / `LazyRow` / lazy grids for long or unbounded lists; a
  scrolling `Column` is fine only for small, known content. [Spec · S18]
- Always give items a stable, unique `key` (Bundle-storable type). Without keys,
  reordering or inserting loses item state and scroll position. [Spec · S18]
- Animate additions, removals, and moves with `Modifier.animateItem()` (needs
  keys). [Spec · S18]
- Grouped data: `stickyHeader {}` per group; do the grouping in the ViewModel.
  [Spec · S18]
- Give items a default size and use realistically sized placeholders; 0px
  placeholders make the list compose far more items than needed and jump.
  [Spec · S18]
- Large datasets: Paging (`collectAsLazyPagingItems`). [Spec · S18]
- Do not nest an unbounded `LazyColumn` inside a vertically scrolling `Column`
  (it throws). Put headers and footers inside one `LazyColumn` with `item {}`.
  [Spec · S18]
- React to scroll position via `derivedStateOf` on `firstVisibleItemIndex`.
  [Spec · S18]

## Row gestures

- `SwipeToDismissBox` reveals background content and triggers an action per swipe
  direction; return `false` from `confirmValueChange` to snap back (e.g. toggle
  done) and `true` to dismiss (e.g. delete). [Spec · S20]
- Any swipe or drag action must also be possible with a single tap (e.g. a
  button or menu item). [Spec · S35, WCAG 2.5.7]
- Every touch gesture needs a selectable control or custom action for Switch
  Access users. [Spec · S26]
- For destructive swipes, offer Undo in a snackbar (`actionLabel = "Undo"`, act on
  `SnackbarResult`). [Spec · S13]

## Pull to refresh

- `PullToRefreshBox(isRefreshing, onRefresh)` wrapping the scrollable content.
  [Spec · S19]
- Widgets: if data refreshes more often than the widget, users must be able to
  refresh manually. [Spec · S33] (In-app pull to refresh has no equivalent stated
  rule in the retrieved source.)

## Detail views

- List → detail should use the list-detail canonical layout
  (`ListDetailPaneScaffold`): side by side on expanded, one pane at a time on
  medium/compact, state preserved on resize. [Spec · S5]
- Hero transition from list thumbnail to detail: shared elements
  (`SharedTransitionLayout`). [Spec · S28]

## Search

- `SearchBar` for apps where search is a persistent, primary feature.
  Experimental API. [Spec · S15]
- Keep `expanded` in `rememberSaveable`. Expand on focus; collapse on submit or
  when a result is chosen. [Spec · S15]
- Suggestions pattern: tapping a suggestion copies it into the query and
  collapses. Filtered-results pattern: filter on each keystroke and show results
  in a `LazyColumn`. A trailing icon can open sort/filter options. [Spec · S15]
- Accessibility: wrap bar and results in `semantics { isTraversalGroup = true }`
  and set `traversalIndex` for TalkBack order. [Spec · S15]
- No-results state: say clearly that nothing matched and offer a next step.
  [Practice · S39]

## Sort and filter

See `controls.md` (menus for sort, filter chips for filtering).

## Gaps

- `DockedSearchBar` guidance (source silent)
- `contentType` API details (page truncated)
- List item anatomy (`ListItem` slots, density)
