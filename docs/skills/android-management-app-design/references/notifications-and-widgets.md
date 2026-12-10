# Notifications and widgets

Tags and source IDs resolve in `sources.md`.

## Notification channels

- Required since Android 8.0 (API 26); a notification without a channel does not
  appear. With minSdk 29 every notification needs one. [Spec · S30]
- Create one channel per notification type (e.g. reminders, sync problems,
  shared-list updates). Re-creating with the same values is a no-op, so creating
  at every startup is safe. [Spec · S30]
- Importance is set at creation and then controlled by the user [Spec · S30]:

| User-visible | Constant | Behavior |
|---|---|---|
| Urgent | `IMPORTANCE_HIGH` | Sound + heads-up |
| High | `IMPORTANCE_DEFAULT` | Sound |
| Medium | `IMPORTANCE_LOW` | No sound |
| Low | `IMPORTANCE_MIN` | No sound, not in status bar |

- Users can change sound, vibration, importance at any time; you can still edit
  name and description. Tag with categories like `CATEGORY_REMINDER`.
  [Spec · S30]

## Notification permission (Android 13+)

- `POST_NOTIFICATIONS` is a runtime permission on API 33+. New installs start
  with notifications off. [Spec · S31]
- Ask in context, after users understand the value, ideally from a user action
  (e.g. turning on a reminder). Show a short rationale when
  `shouldShowRequestPermissionRationale()` is true. [Spec · S31]
- Check `areNotificationsEnabled()` before relying on delivery. Denial blocks all
  channels. [Spec · S31]
- Once granted, send only notifications users value; they can see your volume and
  revoke. [Spec · S31]
- The permission applies to Android 13 (API 33)+; guard the request with an
  `SDK_INT >= TIRAMISU` check, since this skill's minSdk is 29. Target API 33+ so
  you control when the prompt appears. [Spec · S31]

## Widgets (Jetpack Glance)

- Build widgets with Glance: Compose-runtime based but not interoperable with
  regular Compose UI; do not mix them. [Spec · S32]
- Follow the canonical widget layouts and the widget quality guidelines.
  [Spec · S32]

Widget quality tiers [Spec · S33]:

| Area | Minimum (Tier 3) | Standard (Tier 2) | Differentiated (Tier 1) |
|---|---|---|---|
| Size | Fills grid bounds (touches two opposite edges) | Defined min/max; layout shows more content when larger, not bigger text | Reaches all four edges; resizes to 2x1 and at least two of 1x1, 2x2, 4x2, 4x4 |
| Color | Text/icons meet contrast | | Theming based on device/app context; light and dark palettes; system corner radius |
| Targets | | ≥ 48x48dp | Consistent header with icon, title, contextual actions |
| States | | Empty/zero states fill larger sizes; logged-out shows a use case or CTA | System loading state; errors shown in the widget |
| Freshness | Not consistently stale; updates after actions in widget and app | Manual refresh if data changes faster than the widget | |
| Preview | Has a preview image | Preview is accurate | Correct proportions; user content or system theme |
| Naming | | | Distinct name and short value description |

## Gaps

- Notification layout/style guidance (actions, grouping, progress notifications):
  the overview page fetched did not contain it
- Canonical widget layouts page (not read)
- Exact alarms / scheduling reminders (permissions not researched)
