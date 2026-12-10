# Settings and account screens

Tags and source IDs resolve in `sources.md`. Primary source: Android's settings
design guidelines (source.android.com), written for platform settings and for app
developers designing their own settings. [Practice · S34]

## Principles

- Give a good overview: users should be able to glance at a settings screen and
  understand each setting and its current value. [Practice · S34]
- Put frequently used settings at the top. Limit items per screen; more than
  10-15 can overwhelm, so move some to sub-screens. [Practice · S34]
- If a setting belongs in two places, give it its own screen and link to it from
  both, rather than duplicating switches. [Practice · S34]

## Labels

- Brief, meaningful titles; avoid vague ones like "General settings."
  [Practice · S34]
- Show the current status or value under the title, with specifics.
  [Practice · S34]
- Put the most important words first; avoid generic verbs (set, change, manage),
  repeated section words, and jargon. [Practice · S34]
- Rephrase negatives ("don't", "never") neutrally (e.g. "block"). Prefer
  impersonal labels ("Notifications", not "Notify me"); if you must address the
  user, use "you", not "I". [Practice · S34]
- Long titles wrap rather than truncate. No menus or actions on long press.
  [Practice · S34]

## Screen types

| Type | Use for | Source |
|---|---|---|
| Settings list | Most screens; mix of switches, menus, sliders; group with dividers | [Practice · S34] |
| List view | Lists of items (accounts, devices) with optional sort/filter | [Practice · S34] |
| Entity screen | Settings for one thing (account, device); entity header with icon, title, subtitle; all settings relate to it | [Practice · S34] |
| Main switch | A whole feature on/off at the top; turning it off disables related settings | [Practice · S34] |
| Radio selection | Choosing one option for a setting | [Practice · S34] |

- Positive actions use the theme color; destructive ones (clear data, delete) are
  neutral gray. Simple options can use a dropdown. [Practice · S34]

## Notification settings link

- Add an in-app button that opens a channel's system settings with
  `ACTION_CHANNEL_NOTIFICATION_SETTINGS`; channel behavior cannot be changed
  programmatically after creation. [Spec · S30]

## Account

- Accessible authentication: no memory tests, puzzles, or retyping without an
  alternative or helper. [Spec · S35, 3.3.8]
- Passwords: `SecureTextField`. [Spec · S11]

## Gaps

- Paywall / upgrade screen guidance (none retrieved)
- Account deletion and data-export requirements (Play policy not researched)
- Compose settings components (the Preference library is View-based; no Compose
  source read)
