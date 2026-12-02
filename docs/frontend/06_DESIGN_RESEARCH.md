# 06 — Design research basis

Why the design scheme in `04_DESIGN_SYSTEM.md` looks the way it does. Every decision there traces to a row here. Read this to **challenge** a design decision, not to implement one. Research ran on **2026-12-02**. Numbers marked *(computed)* were calculated for this document from the cited raw data or from the stated formula; nothing was invented.

## 1. How strong is each piece of evidence?

| Grade | Meaning |
|---|---|
| **A** | Primary data or official source read directly for this document |
| **B** | Credible source reached only through a search-result summary, or a primary source with a stated limitation |
| **C** | Practitioner writing, self-selected polls, or regional/platform-specific data |
| **D** | Design judgment: no direct data was found, so a reasoned choice was made and is flagged |

## 2. Findings and the decisions they drive

### 2.1 How people hold and tap phones
| # | Finding | Source | Grade |
|---|---|---|---|
| R1 | In street observation of 780 people touching a phone, **49% held it one-handed, 36% cradled it (one hand holds, the other taps), 15% used two hands**; of cradlers, 72% tapped with a thumb. Method: 1,333 observations over two months to Jan 2013; no count of people encountered and **no demographic data**; the author says it is not the ultimate study and later revised his guidelines. | Hoober, UXmatters, 18 Feb 2013 (page read) | **B** (small, 2013, observational) |
| R2 | A widely repeated "75% of interactions are thumb-driven" could not be traced to a source in this research. It is **not used**. | search results disagree on attribution | — |
| R3 | A 2017 comment attributed to the same author says earlier thumb-zone drawings should be ignored and that later work found no clear differences by handedness (reported through a page summary; unverified). | UXmatters comments | **C** |
| R4 | NN/g states that a tap target's minimum size should be **1 cm × 1 cm**, citing a study of one-handed thumb use (Parhi, Karlson, Bederson, 2006). NN/g also states the average fingertip is **1.6–2 cm** wide (attributed to MIT Touch Lab) and the typical thumb's impact area about **2.5 cm**. The 9.2–9.6 mm range from the Parhi study was reported by a search summary, not read in the paper. | NN/g "Touch Targets on Touchscreens", 2019 (page read) | **A** for 1 cm / 1.6–2 cm / 2.5 cm; **B** for 9.2–9.6 mm |
| R5 | Android's density-independent pixel is defined at 160 dpi, so 1 dp = 1/160 inch. *(computed)* **48 dp = 7.6 mm, 56 dp = 8.9 mm, 64 dp = 10.2 mm.** Google's minimum is 48 dp. | definition of dp; Google Accessibility Help (search summary) | **A** (definition) |

**Decisions.** (a) Because roughly half of touching users hold the phone one-handed and one-handed use is the case that fails first, the primary actions sit in the **lower half** of the screen and are **full width or centred**, not in a top corner, and layouts are **not mirrored for handedness**. (b) Because Google's 48 dp (7.6 mm) is below the research minimum of about 9–10 mm, the design uses **target tiers**: **64 dp (10.2 mm)** for actions people repeat with full hands (scan, advance status, Undo, complete task), **56 dp (8.9 mm)** for list rows and form controls, and **48 dp** only as the floor for secondary icon buttons, with ≥ 8 dp between neighbours. (c) Risk acknowledged: the grip data is old and observational; the decision is cheap to be wrong about, because large targets cost only space.

### 2.2 Vision
| # | Finding | Source | Grade |
|---|---|---|---|
| R6 | **About 1 in 12 men and 1 in 200 women** have a colour-vision deficiency in populations of Northern European ancestry; red–green is the most common type. A 2012 worldwide review found about 8% of European men and about 0.4% of European women; **4%–6.5% in Chinese and Japanese men**. The 1-in-12 figure is **not** global. | NEI; MedlinePlus (NIH); PubMed 2012 review (search summaries) | **B** |
| R7 | Presbyopia (age-related near-vision loss) affects nearly all adults older than about 40–45; one estimate is 85% of people over 40 have some degree. | NCBI Bookshelf and other summaries | **B** |
| R8 | In the **2023 US Census CPS ASEC** table (downloaded and computed for this document), **28.8% of movers aged 20+ were 45 or older** (5,704 k of 19,774 k). *(computed from Tables 13-S)* | US Census Bureau, "Geographic Mobility: 2023", Table 13-S (read) | **A** |
| R9 | Smartphone sunlight legibility: one measurement of an **older** (STN) phone gave a sunlit contrast ratio below 1.75, "seriously washed out" (patent text); a 2026 paper argues the **surrounding luminance** matters, not only screen contrast. **No authoritative recommended contrast target for outdoor use was found.** | GSMArena Labs (discontinued test); USPTO patent text; Graphics Interface 2026 paper (summaries) | **C** |

**Decisions.** (a) **Colour never carries meaning alone.** Every status, state, and identity also has text and/or an icon. (b) **Hue choices are made for colour-blind safety**: the brand and the semantic colours sit on the **blue ↔ orange/amber** axis, which red–green deficiencies leave intact, and ordered data uses a **lightness ramp** (R10). (c) Roughly 1 in 4 adult movers is 45+ and presbyopia is near universal at that age, so body text is **16 sp**, key numbers are large, and nothing is below 12 sp. (d) Because glare erodes contrast and no outdoor target exists in the literature, the design sets a **design margin of ≥ 7:1 (WCAG's enhanced level) for primary reading text and key actions**, while keeping 4.5:1 as the minimum elsewhere. **This 7:1 value is a judgment (grade D); verify it outdoors on a real phone** (`05_TEST_PLAN.md` D-DEV-07).

### 2.3 Colour: what the research does and does not support
| # | Finding | Source | Grade |
|---|---|---|---|
| R10 | Colour-in-psychology research shows colour can carry meaning and affect behaviour, but it is described as **at a nascent stage**: effects depend on context, theory has concentrated on one hue (red), and the authors urge **caution about real-world application**. No evidence was found that a specific interface hue improves task outcomes. | Elliot 2015, *Frontiers in Psychology* mini-review; Elliot & Maier 2014 (summaries) | **B** |
| R11 | Ordered (ordinal) data is best shown with an ordered scale. In a colour-blindness simulation, **lightness differences survive** while hue differences can collapse. *(computed)* The chosen status ramp keeps its lightness order under protan, deutan and tritan simulation (§4). | design principle; computed with Machado et al. (2009) simulation matrices as commonly published | **B** (simulation matrices not re-verified against the paper) |

**Decisions.** The brand hue is **not** chosen for an emotional effect. It is chosen because (1) blue/amber/red/green form the most colour-blind-robust set for primary / warning / error / success, (2) it has a dark variant that passes ≥ 7:1 with white text, and (3) it does not collide with the status colours. The previous draft's teal was dropped because teal sits close to green under red–green deficiency.

### 2.4 Themes and text size
| # | Finding | Source | Grade |
|---|---|---|---|
| R12 | Dark-mode use cannot be generalised. Android Authority's polls are **self-selected reader samples**: 81.9% of 2,514 voters said they use dark mode; in a more recent poll 2,280 of 3,110 (about 73%) said it is always on. A Nielsen Norman Group poll of **115 mobile users** found about one-third dark, one-third light, one-third mixed. | Android Authority polls; NN/g poll via a compilation (summaries) | **C** |
| R13 | **About 25% of Dutch Android users** enlarge the system font; 16% change display size (Appt.org, via Droidcon). In a study of 1.5 million **iOS** users, **33%** changed text size (20% larger, 13% smaller) (Q42). Regional and platform-specific; no global Android figure was found. | Droidcon; Q42 (summaries) | **C** |

**Decisions.** Light and dark are **equally complete** and follow the system setting; there is no in-app theme switch (it would add an option no data justifies). Text uses `sp` and every screen is tested at **200% font scale**, because a quarter to a third of users in the available samples use non-default sizes.

### 2.5 Who moves, how, and on what device
| # | Finding | Source | Grade |
|---|---|---|---|
| R14 | **7.8% of Americans moved in 2023** (25.6 M of 327.2 M, ages 1+); **54% of movers stayed in the same county**; **41%** cited housing-related reasons, 23% family, 21% employment, 15% other. *(computed)* | US Census Bureau CPS ASEC 2023, Tables 1 and 13-S (read) | **A** |
| R15 | Mover rate peaks at **18.1% (ages 20–24) and 18.9% (25–29)**, falls to 11.4% (30–34), 8.7% (35–39), 6.3% (40–44), and is 5.7% or lower from 45 on, 2.5% at 75+. Movers aged 20–29 are **31.9%** of all movers; 30–44 are 23.0%; 45+ are 22.3%. *(computed)* | same | **A** |
| R16 | In a 2025 online panel survey (Pollfish, **n = 2,500**, fielded Jan 2025), **38% used a professional mover and 62% did a DIY move**. Other surveys that ask about *plans* give lower DIY shares (CivicScience: 42% plan to hire professionals), so the share depends on the question. | Move.org "State of Moving" (page read); CivicScience (summary) | **C** (online panel; self-reported) |
| R17 | **99.96% of phones in portrait have a window narrower than 600 dp** (Android's "compact" class). | Android Developers, window size classes (page read; method not stated) | **B** |

**Decisions.** The app targets **short, local, DIY moves** by people who are mostly in their 20s–40s but include a large 45+ minority: **compact-width, single-pane phone layouts** first; larger windows centre the same layout at a maximum content width (≈ 640 dp) with no two-pane variant in v1. The typical move is local, so nothing in the design assumes long-distance logistics.

### 2.6 Stress and cognitive load
| # | Finding | Source | Grade |
|---|---|---|---|
| R18 | Under acute stress, working memory is impaired; one source cites a **2016 meta-analysis across 51 studies** (not verified against the paper). Design practitioners conclude that under stress people use fast, intuitive judgments, and that the most reliable way to lower cognitive load is to put **less on the screen**. | Smashing Magazine, "Designing for Stress and Emergency" (Nov 2025); other summaries | **C** (practitioner; meta-analysis unverified) |

**Decisions (judgment, grade D, informed by R18).** One primary action per screen; at most five bottom-navigation destinations; short forms with progressive disclosure; recognition over recall (named people and spaces in pickers, never codes); **Undo instead of confirm dialogs**; plain language; empty states that say what to do next. These are rules, not claims that a specific threshold was measured.

## 3. Options considered

| Criterion (from the research) | **A. Static high-contrast blue** (chosen) | B. Warm teal/orange (previous draft) | C. Material You dynamic colour |
|---|---|---|---|
| Guaranteed contrast margin (R9, R12) | **Yes**, every token pair measured, primary text ≥ 7:1 | Mostly (primary 5.47:1 only) | **No**: colours come from the user's wallpaper; contrast and colour-blind safety cannot be guaranteed by the app |
| Colour-blind robustness (R6, R11) | **Blue/amber/red axis + lightness ramp** | Teal vs green weak under red–green deficiency | Unpredictable |
| Predictability for support and docs | **Same look on every phone** | Same | Different per phone |
| Implementation cost | Low (standard Material 3 + 3 extended roles) | Low | Low, but semantic colours still need fixed values |
| Fit for a stressed, outdoor, one-handed tool | **High** | Medium | Medium |
**Result:** A. Dynamic colour is off by default; if the owner wants it later it should apply only to neutral surfaces, with the semantic and status colours fixed.

## 4. Computed colour evidence (supports `04_DESIGN_SYSTEM.md`)
- **Status ramp lightness (L\*)** under normal / protan / deutan / tritan simulation, light theme: PREPARED 95 → 95/95/95; PACKED 90 → 91/89/90; LOADED 79 → 80/78/79; DELIVERED 63 → 65/61/64; UNPACKED 40 → 41/38/39. The order is preserved in every case.
- **Person/space colour distinctness** (CIE76 ΔE, worst case over the four vision types): most pairs exceed 10; the weakest are **Slate–Pink 4.1, Orange–Pink 4.7, Teal–Green 5.5, Blue–Teal 7.8**. Therefore the palette **cannot** identify all eight colours for every viewer; **initials and names always accompany a colour**, and new people receive colours in the order with the largest worst-case distance (design doc §4). *The ΔE 10 "clearly different at a glance" threshold is a judgment; CIE76 is a crude metric; use a real colour-blindness simulator in review.*

## 5. What this research could not establish
- No user testing was done; nothing here was measured on real devices or with real movers.
- The grip, font-size, and dark-mode statistics are **old, regional, or self-selected** (grades B and C).
- No outdoor contrast target exists in the sources found; **7:1 is a design margin**.
- Mover statistics are for the **United States** (2023). The owner's market was not specified; check it (and local DIY share) before relying on them.
- Colour-blindness simulation uses commonly published matrices, not re-checked against the original paper.
- The "thumb-driven 75%" figure and the 2016 stress meta-analysis were not verified and are not used as design inputs.

## 6. Sources
| Id | Source | URL | Read |
|---|---|---|---|
| S1 | Hoober, "How Do Users Really Hold Mobile Devices?", UXmatters, 2013 | https://www.uxmatters.com/mt/archives/2013/02/how-do-users-really-hold-mobile-devices.php | page read |
| S2 | Nielsen Norman Group, "Touch Targets on Touchscreens", 2019 | https://www.nngroup.com/articles/touch-target-size/ | page read |
| S3 | NEI, color blindness | https://www.nei.nih.gov/eye-health-information/eye-conditions-and-diseases/color-blindness | search summary |
| S4 | MedlinePlus, color vision deficiency | https://medlineplus.gov/genetics/condition/color-vision-deficiency | search summary |
| S5 | Worldwide prevalence of red-green color deficiency (2012) | https://pubmed.ncbi.nlm.nih.gov/22472762/ | search summary |
| S6 | Elliot, color psychology mini-review (2015) | https://www.frontiersin.org/articles/10.3389/fpsyg.2015.00368/full | search summary |
| S7 | US Census Bureau, Geographic Mobility 2023 (CPS ASEC), Tables 1 and 13-S | https://www.census.gov/data/tables/2023/demo/geographic-mobility/cps-2023.html | spreadsheets downloaded and computed |
| S8 | Move.org, "The State of Moving" (2025 survey) | https://www.move.org/the-state-of-moving | page read |
| S9 | Android Developers, window size classes | https://developer.android.com/develop/ui/views/layout/use-window-size-classes | page read |
| S10 | Android Authority dark-mode polls | https://www.androidauthority.com/dark-mode-survey-results-1090716/ | search summary |
| S11 | Droidcon, "Font size considerations for accessibility" (Appt.org data) | https://www.droidcon.com/2024/02/08/font-size-considerations-for-accessibility/ | search summary |
| S12 | Smashing Magazine, "Designing for Stress and Emergency" (2025) | https://smashingmagazine.com/2025/11/designing-for-stress-emergency/ | search summary |
| S13 | Google Accessibility Help, touch target size | https://support.google.com/accessibility/android/answer/7101858 | search summary |
| S14 | WCAG 2.2, contrast (minimum) | https://www.w3.org/WAI/WCAG22/Understanding/contrast-minimum | search summary |

*(The 7:1 "enhanced" contrast level is from WCAG 2.x (success criterion 1.4.6); it is quoted from general knowledge and was not re-read for this document.)*
