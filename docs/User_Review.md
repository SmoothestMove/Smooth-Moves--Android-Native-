# Smooth Moves — App Review & Findings

Use this document to record bugs, UI/UX feedback, and polish ideas while testing the app on your device.

---

## 1. Test Session Info

- **Date:**
- **Device / OS:**
- **Build / Variant:** (e.g. `debug` / `staging` / `release`)
- **Account / Move Used:**

---

## 2. Quick Summary

- **Overall Impression:**
- **What Worked Well:**
- **Top Blockers / Must-Fix Items:**

---

## 3. Screen-by-Screen Check

Mark `[x]` as you review each area and note any quick observations.

- [ ] **Sign-In / Create Account** —
- [ ] **Choose Move / Join Move** —
- [x] **Home (Dashboard)** — reduce the tasks in recent activity to simply show the number of tasks due today. Allow for all categories on the page to have their cards collapse and expand. Turn the progresses into a container that includes cards for box progress, space progress, and member progress (NOTE: the "progress by helper" category should be changed to "Progress by member".
- [x] **Boxes & Box Detail** — The boxes page as is currently too scattered. The docs\shared\boxesDesign\BoxesPage.png image contains a wireframe for a cleaner design that should be used instead (only apply the layout, maintain the current design scheme). Also, the box details page should have a Member and a Helper chip, if there is no helper assigned, include an "Assign Helper" button in lieu of the helpers name. Clicking this button allows allows for the assignment of a helper. The Box Details screen is also too cluttered, replace the status chips with progress bars and a "Move to [status] button as shown in docs\shared\boxesDesign\BoxDetails_Status.png
- [ ] **QR Scan** —
- [x] **Printable Labels** — On the Make Labels page the destination space field is unnecessary, the labels are not given information attached until their first scan. Also the quick add a single box option should also be removed.
- [ ] **Plan (Tasks & Phases)** —
- [x] **Budget (Categories & Expenses)** — Under expenses change the scroll filtering to a dropdown menu for better usability.
- [ ] **People & Spaces** —
- [ ] **Move Settings** —
- [ ] **Account** —
- [ ] **Offline / Sync Behavior** —

---

## 4. Findings Log

Copy and fill out a block below for each issue or suggestion.

### Example Finding (for reference)

- **Title:** Save button is clipped on small screen when keyboard is open
- **Screen / Area:** Boxes -> Create Box Dialog
- **Type:** `UI/UX`
- **Severity:** `Major`
- **Steps to Reproduce:**
  1. Open **Boxes** and tap **Add Box**.
  2. Tap the **Box Name** field so the on-screen keyboard opens.
- **Expected:** The dialog scrolls so the **Save** button remains visible and tappable above the keyboard.
- **Actual:** The **Save** button is pushed below the keyboard and cannot be tapped without dismissing the keyboard first.
- **Notes / Screenshot:** Tested on Pixel 7a, `debug` build, 150% font scale.

---

### Finding #1

- **Title:**
- **Screen / Area:**
- **Type:** `Bug` | `UI/UX` | `Copy` | `Performance` | `Accessibility` | `Feature Idea`
- **Severity:** `Blocker` | `Major` | `Minor` | `Nit`
- **Steps to Reproduce:**
  1.
  2.
- **Expected:**
- **Actual:**
- **Notes / Screenshot:**

---

### Finding #2

- **Title:**
- **Screen / Area:**
- **Type:** `Bug` | `UI/UX` | `Copy` | `Performance` | `Accessibility` | `Feature Idea`
- **Severity:** `Blocker` | `Major` | `Minor` | `Nit`
- **Steps to Reproduce:**
  1.
  2.
- **Expected:**
- **Actual:**
- **Notes / Screenshot:**

---

### Finding #3

- **Title:**
- **Screen / Area:**
- **Type:** `Bug` | `UI/UX` | `Copy` | `Performance` | `Accessibility` | `Feature Idea`
- **Severity:** `Blocker` | `Major` | `Minor` | `Nit`
- **Steps to Reproduce:**
  1.
  2.
- **Expected:**
- **Actual:**
- **Notes / Screenshot:**
