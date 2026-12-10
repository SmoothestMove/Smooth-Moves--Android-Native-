# Accessibility (WCAG 2.2 AA + Android defaults)

Tags and source IDs resolve in `sources.md`.

## Touch targets

- At least 48dp in each dimension for anything interactive. [Spec · S25]
- Material components pad to 48dp only when interactive (e.g. `Checkbox` with
  `onCheckedChange = null` gets no padding). [Spec · S25]
- For a smaller visual, add `minimumInteractiveComponentSize()` before the `size`
  modifier; for custom clickables, set `sizeIn(minWidth = 48.dp, minHeight = 48.dp)`
  to avoid overlapping expanded targets. [Spec · S25]
- WCAG 2.5.8 AA sets a 24x24 CSS px floor (with spacing exceptions); Android's
  48dp is stricter and is the rule here. [Spec · S36, S25]

## Semantics and TalkBack

- `Image`/`Icon` need a localized `contentDescription`; `null` for decorative.
  `Button`, `Text`, `clickable`, `toggleable` already provide semantics.
  [Spec · S25]
- `clickable`/`toggleable` merge child semantics by default. [Spec · S25]
- `onClickLabel` turns TalkBack's "Double tap to activate" into a specific hint;
  `combinedClickable` supports long-click labels. [Spec · S25]
- Control reading order with `isTraversalGroup` and `traversalIndex`
  (e.g. search bar and results). [Spec · S15]
- Every gesture needs a selectable control or custom action. [Spec · S26]

## WCAG 2.2 criteria most relevant to management apps

| Criterion | Level | Meaning | Source |
|---|---|---|---|
| 1.4.1 Use of Color | A | Color is never the only signal | [Spec · S37] |
| 1.4.3 Contrast (Minimum) | AA | Text 4.5:1, large text 3:1 | [Spec · S37] |
| 1.4.11 Non-text Contrast | AA | UI components and meaningful graphics 3:1 | [Spec · S37] |
| 2.4.11 Focus Not Obscured | AA | Focused element not fully hidden by your overlays | [Spec · S35] |
| 2.5.7 Dragging Movements | AA | Every drag/swipe action has a single-tap alternative | [Spec · S35] |
| 2.5.8 Target Size (Minimum) | AA | 24x24 CSS px floor (Android uses 48dp) | [Spec · S35, S36] |
| 3.2.6 Consistent Help | A | Repeated help options appear in the same relative place | [Spec · S35] |
| 3.3.7 Redundant Entry | A | Don't make users re-enter info from the same process | [Spec · S35] |
| 3.3.8 Accessible Authentication | AA | No memory or puzzle tests without an alternative | [Spec · S35] |

## Font scaling

- Android 14 supports up to 200% with nonlinear scaling (large text grows less).
  Use `sp` for text and `lineHeight`; never `sp` for padding; do not do math with
  `fontScale` or `scaledDensity`. [Spec · S27]
- Test at 200%: Settings → Accessibility → Display size and text → Font size.
  [Spec · S27]

## Reduced motion

- "Remove animations" sets the animator duration scale to 0; Compose 1.2+ honors
  it automatically; check `ANIMATOR_DURATION_SCALE` for View or third-party
  animations. [Practice · S58]

## Testing checklist

- [ ] TalkBack: every element reachable by swipe, concise labels, main workflows
      completable, temporary messages announced [Spec · S26]
- [ ] Switch Access: highlights only on actionable items, once each; text entry
      possible [Spec · S26]
- [ ] Voice Access run-through [Spec · S26]
- [ ] Accessibility Scanner on each screen [Spec · S26]
- [ ] Compose UI Check mode in Android Studio previews (contrast, large-screen
      text stretching, color-vision simulation) [Spec · S26]
- [ ] Play pre-launch report accessibility findings [Spec · S26]
- [ ] Compose UI tests against the semantics tree [Spec · S26]
- [ ] 200% font size pass [Spec · S27]
- [ ] Feedback from people with disabilities [Spec · S26]

## Gaps

- Espresso `AccessibilityChecks` API details (not verified)
- Keyboard and focus-indicator guidance for tablets with keyboards
