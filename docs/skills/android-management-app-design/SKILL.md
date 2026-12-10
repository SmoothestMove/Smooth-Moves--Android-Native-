---
name: android-management-app-design
description: Evidence-backed UI/UX rules for native Android management apps (trackers, inventory, budgets, tasks, moving/relocation) built with Jetpack Compose and Material 3. Use when designing, building, or reviewing Android screens - dashboards and charts, lists/detail/search, forms, feedback/offline states, settings, notifications, widgets, theming, motion, edge-to-edge, predictive back, phones through tablets and foldables.
license: Proprietary
compatibility: Agent-agnostic. Targets Kotlin + Jetpack Compose + Material 3, minSdk 29 (Android 10). Web access helps for re-verifying sources but is not required.
metadata:
  author: Jay (Justin Ketcham)
  version: "1.0"
  sources-retrieved: "2026-12"
---

# Android management-app design

Rules for designing and building native Android apps whose job is to help people
track and manage things: items, tasks, money, schedules, people. Written for any
coding agent. Stack: Kotlin, Jetpack Compose, Material 3 with brand theming,
minSdk 29, phones plus tablets and foldables, WCAG 2.2 AA plus Android defaults.

## 1. Evidence policy (read first, applies to every file)

Every rule in `references/` carries a tag and a source ID that resolves in
`references/sources.md`:

| Tag | Meaning |
|---|---|
| `[Spec]` | Official Android / Material / W3C documentation |
| `[Research]` | Named empirical study, with its limits stated |
| `[Practice]` | Established design systems or UX research firms (NN/g, SAP Fiori, eBay, etc.) |

Rules contain **no unsourced judgment**. Reasoned heuristics appear only inside
blocks labelled `Example (judgment)` and in `references/smooth-moves.md`.

When you apply this skill:
- Do not state a number, API, threshold, or statistic that is not in these files
  or verified in your current session. Say "not covered" instead.
- When two sources conflict, the files say so. Surface the conflict to the user
  rather than silently picking one.
- Sources were retrieved December 2026. Material 3 Expressive and several Compose
  APIs are marked experimental. If you can browse, re-check the cited page before
  relying on an experimental API, and note the date you checked.
- Every file ends with a **Gaps** list. Do not fill gaps from memory.

## 2. Workflow

1. **Identify the screen type** and open the matching reference (section 3).
2. **Check the use context** (section 4) and apply the listed rules.
3. **Apply foundations**: theme, spacing, motion (`foundations.md`), system UI
   and adaptive layout (`system-ui-and-adaptive.md`).
4. **Pick components** from `controls.md` and the screen-type file.
5. **Design every state**: loading, empty, error, offline, success
   (`feedback-and-states.md`).
6. **Run the non-negotiables** (section 5) and `accessibility.md` checks.
7. **Report** each decision as: choice → why → tag + source ID → rejected
   alternative → open questions.

## 3. Routing table

| Task or screen | Read |
|---|---|
| Theme, color, typography, shape, spacing, motion | `references/foundations.md` |
| Edge-to-edge, insets, predictive back, window size classes, navigation bar/rail/drawer, canonical layouts | `references/system-ui-and-adaptive.md` |
| Chips, segmented buttons, menus/dropdowns, bottom sheets, date pickers | `references/controls.md` |
| Dashboards, KPIs, charts, progress vs target | `references/data-display.md` |
| Lists, detail views, search, sort/filter, swipe, pull-to-refresh | `references/lists-detail-search.md` |
| Forms, text input, validation, pickers | `references/forms.md` |
| Snackbars, dialogs, progress, empty states, errors, offline and sync | `references/feedback-and-states.md` |
| Settings and account screens | `references/settings-and-account.md` |
| Notifications, permission prompts, home-screen widgets | `references/notifications-and-widgets.md` |
| Touch targets, TalkBack, font scaling, contrast, reduced motion, testing | `references/accessibility.md` |
| Smooth Moves screens and decisions | `references/smooth-moves.md` |
| Full source list | `references/sources.md` |

## 4. Use-context rules for management apps

People using management apps are often moving, interrupted, or rushed. Apply:

| Context | Rules (details in the linked file) |
|---|---|
| On the go, one-handed | Primary nav at the bottom on compact windows (3-5 destinations) [Spec · S7, S9]. 48dp minimum targets [Spec · S25]. In Hoober's 2013 field study, 49% of phone use was one-handed; directional only, phones are larger now [Research · S43]. NN/g notes the screen middle is usually easiest to reach, so do not justify a pattern by reachability alone [Practice · S38]. |
| Poor connectivity | Offline-first: UI reads from the local store, writes locally first for critical data, sync via WorkManager, last-write-wins conflicts can change displayed values after sync [Spec · S10]. See `feedback-and-states.md`. |
| Bright light, outdoors | WCAG AA contrast (4.5:1 text, 3:1 graphics and controls) [Spec · S37]. No outdoor-specific source was retrieved; see Gaps. |
| Stressed or rushed | Show status first and summarize with exceptions [Practice · S42]. Plain-language errors with a fix, input preserved [Practice · S40]. Undo via snackbar for reversible actions [Spec · S13]. Users must not re-enter information already given in the same process [Spec · S35, WCAG 3.3.7]. |

## 5. Non-negotiables (check before calling any screen done)

- [ ] Every interactive element is at least 48x48dp; smaller visuals use
      `minimumInteractiveComponentSize()` [Spec · S25]
- [ ] Icons and images have a localized `contentDescription`, or `null` if purely
      decorative [Spec · S25]
- [ ] Text uses `sp`; layout survives 200% font size [Spec · S27]
- [ ] Text contrast 4.5:1 (3:1 large), UI components and meaningful graphics 3:1,
      color never the only signal [Spec · S37]
- [ ] Any drag or swipe action also works with a single tap [Spec · S35, WCAG 2.5.7]
- [ ] `enableEdgeToEdge()` is called and insets are applied so nothing interactive
      sits under system bars [Spec · S2]
- [ ] Back works with predictive back; no high-priority back callbacks used for
      logging or business logic [Spec · S3]
- [ ] Layout decisions use window size classes, never `isTablet` checks [Spec · S4]
- [ ] Every data screen designs loading, empty, error, and offline states
      [Practice · S39; Spec · S10]
- [ ] Light and dark color schemes both exist and use paired `on*` roles [Spec · S1]

## 6. Gaps across the whole skill

Not verified, so do not invent rules for these:
- Material 3 guidance pages on m3.material.io (JavaScript-rendered, not retrievable)
- Outdoor and bright-light readability research
- Compose chart libraries and chart semantics in Compose
- Current (post-2013) one-handed grip statistics
- Localization and RTL (out of scope by request)
- Wear OS (out of scope by request)
