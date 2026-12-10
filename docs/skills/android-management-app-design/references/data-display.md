# Data display: dashboards, KPIs, charts

Tags and source IDs resolve in `sources.md`. Pair with any chart-color tooling you
have; this file covers selection and layout, not palettes.

## Dashboard principles

- A dashboard is a single-screen display of the most important information needed
  for a job, readable at a glance. Common failures: exceeding one screen, missing
  context, excess precision, poor display media. [Practice · S42]
- Summarize and highlight exceptions rather than listing everything. [Practice · S42]
- Give every KPI a comparison (target, previous period) and a direction cue.
  [Practice · S59]
- Keep the KPI set small (about 4-6 is common advice) and reveal detail on tap
  (progressive disclosure). [Practice · S59]
- On compact screens, every essential detail must stay reachable even if it moves
  behind a tap. [Practice · S56]

## Choosing a chart

Material's data-visualization guidance lists line, bar, stacked bar, candlestick,
area, timeline, horizon, and waterfall charts, and says the choice depends on the
data and what you want to convey. Its detailed text was not retrievable.
[Spec, partial · S50]

| Need | Use | Avoid | Source |
|---|---|---|---|
| Progress or spend vs target | Progress bar, or bullet-style bar with target marker | Gauges and dials (much space, little information) | [Practice · S42] |
| Compare categories | Bars, ordered by value | Unordered bars | [Practice · S54; Spec, cross-platform · S60] |
| Change over time | Line chart | | [Spec, cross-platform · S60] |
| Trend next to a number | Sparkline (trend, not exact values) | Reading values off it | [Practice · S46, S42] |
| Part of a whole, small space | Donut or pie with labels | Unlabelled slices, color-only legend | [Practice · S47; Spec · S37] |
| Unknown audience data literacy | Common types (line, bar) | Novel chart types | [Practice · S49] |
| Determinate task progress | `LinearProgressIndicator(progress = { … })` | Indeterminate spinner when progress is known | [Spec · S16] |

## Mobile chart rules

- Fewer axis labels and grid lines on small charts. [Practice · S44]
- When labels crowd: switch direct labels to a legend, hide or move the least
  important annotations below the chart, or use tooltips. [Practice · S45, S46]
- Honest scales and meaningful baselines; bars start at zero. Make the key insight
  obvious, e.g. in the title. [Practice · S48]
- Never encode meaning with color alone; add labels, patterns, or textures
  (texture fills also survive grayscale printing). [Spec · S37; Practice · S47]
- Meaningful marks need 3:1 contrast with adjacent colors. [Spec · S37]
- Give a text equivalent: a summary of what the chart shows, plus access to the
  underlying data as an accessible table. Do not just repeat the title.
  [Spec/Practice · S50; Practice · S47]
- Make sure visual encodings accurately represent the data. [Spec · S50]
- Design accessibility in from the start rather than retrofitting; the team that
  wrote Material's data-viz guidance reports this produced better visual design.
  [Practice · S51]

## Layout containers for summary screens

- **Bento / modular tiles:** suits content with a natural hierarchy (largest tile
  = most important); use a plain grid when items weigh the same. About 4-7 tiles,
  one idea per tile, one visual language. Collapse to one column ordered by
  importance on compact windows, with source order matching the hierarchy for
  screen readers. [Practice · S57; vendor blogs, lower authority]
- For many equal-weight cards, use the feed canonical layout
  (`LazyVerticalGrid` with `GridCells.Adaptive`). [Spec · S5]

## Gaps

- Material per-chart guidance text
- Compose charting libraries and chart semantics for TalkBack
- Heatmaps, scatter on small screens, and stacked-chart guidance beyond the
  separators/patterns note
