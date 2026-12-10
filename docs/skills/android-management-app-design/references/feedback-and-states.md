# Feedback, states, offline and sync

Tags and source IDs resolve in `sources.md`.

## Every data screen has these states

| State | Rule | Source |
|---|---|---|
| Loading | Show a progress indicator while work runs; do not show "no records" while still loading (users lose trust when it changes) | [Practice · S39] |
| Loading with local data present | Show local data immediately; reserve the loading state for when no local data exists yet | [Spec · S10] |
| Empty | Say what is empty, explain what fills it, and give a direct next step (create button, sample data, help link) | [Practice · S39] |
| Error | Explicit error state; model UI state as a sealed type (Loading / Success / Error) | [Spec · S10] |
| Offline | Tell users when an action needs connectivity | [Spec · S10, S13] |
| Success / saved | Brief, non-blocking confirmation (snackbar) | [Spec · S13] |

## Choosing the feedback component

| Message | Component | Source |
|---|---|---|
| Brief, non-blocking confirmation; undo; network status; "saved" | Snackbar | [Spec · S13] |
| Needs attention or a decision before continuing (confirm delete) | `AlertDialog` | [Spec · S14] |
| Minor warning | Subtle inline banner or label | [Practice · S40] |
| Blocking problem | Prominent treatment such as a dialog | [Practice · S40] |
| Field-level problem | Inline at the field (`isError` + `supportingText`) | [Spec · S12; Practice · S41] |
| Known progress | Determinate linear/circular indicator | [Spec · S16] |
| Unknown duration | Indeterminate indicator | [Spec · S16] |

## Snackbars

- Host in `Scaffold(snackbarHost = { SnackbarHost(state) })`; call
  `showSnackbar()` from a coroutine. [Spec · S13]
- `actionLabel` adds one action; `duration` defaults to `Short`; `Indefinite`
  stays until dismissed. Branch on `SnackbarResult.ActionPerformed` /
  `Dismissed` (e.g. restore vs finalize a deletion). [Spec · S13]

## Progress indicators

- Determinate when progress is measurable (pass 0.0-1.0 to `progress`);
  indeterminate when it is not. [Spec · S16]
- Linear for page-level or width-spanning work; circular centered on the element
  loading (button, card). [Spec · S16]
- Animate `progress` with `animateFloatAsState` and
  `ProgressIndicatorDefaults.ProgressAnimationSpec`. [Spec · S16]
- Expressive wavy variants exist; they change linear indicator height and can be
  hard to see at very small sizes. [Spec · S16]

## Error messages

- Plain language, no raw codes (codes only for diagnosis); describe the specific
  problem; explain how to fix it; neutral tone; keep the user's input; offer
  one-tap corrections where possible. [Practice · S40]
- Near the element that caused it; high contrast; color plus icon or text.
  [Practice · S40]
- Read local-source failures with `catch`; use `retry` if collection must resume.
  Retry network errors with exponential backoff only when recoverable; do not
  retry unauthorized requests. [Spec · S10]

## Offline-first and sync

- The local store (e.g. Room) is the single source of truth. The UI never reads
  the network directly; network changes appear when the local store updates.
  [Spec · S10]
- Expose `Flow` → `StateFlow` (`stateIn`, `WhileSubscribed(5_000)`) → collect with
  `collectAsStateWithLifecycle()`. Expect data to change while a screen is open.
  [Spec · S10]

Write strategy by data type [Spec · S10]:

| Strategy | Use for | UI |
|---|---|---|
| Online-only | Near-real-time operations (e.g. payments) | Disable the action or show a non-dismissible dialog or snackbar when offline |
| Queued | Analytics, logs | Little or no feedback |
| Lazy (local first, sync soon) | Critical user data (items, tasks, expenses) | Update UI immediately; user never loses input |

- Sync runs as persistent WorkManager work with network constraints and retries.
  Pull-based suits short offline periods; push-based (e.g. FCM) suits long ones;
  hybrid mixes both. [Spec · S10]
- Conflicts: last-write-wins is the common mobile approach, so a displayed value
  may change after sync. Make sure users can see the outcome of their changes once
  synced. [Spec · S10]

## Gaps

- Design guidance for sync-status indicators (pending, synced, failed badges)
- Skeleton/shimmer loading patterns
- Toast usage (not covered)
