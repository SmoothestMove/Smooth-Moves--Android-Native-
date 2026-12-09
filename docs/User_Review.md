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

- [x] **Sign-In / Create Account** — finding 1.
- [x] **Choose Move / Join Move** — finding 1.
- [ ] **Home (Dashboard)** —
- [x] **Boxes & Box Detail** — Upon scanning a label for the first time, the details page should also allow for an image of the box to be taken and used as its new icon/logo, the ability to take a picture of the contents, the ability to add a staging location (where the box is staged for loading) and a destination location when it is taken from the truck. **NOTE** an additional status marker (Unloaded) needs to be added to the sequence. This is used for any boxes that are taken from the truck but not immediately being taken to its final room location (can be used when moving boxes out of the way to access other boxes)
- [x] **QR Scan** —
- [x] **Printable Labels** — labels should be in sets of 9, giving a 2x2 grid. Also, the Members color should be prominent on the labels. Reference docs\shared\labelDesign
- [ ] **Plan (Tasks & Phases)** —
- [x] **Budget (Categories & Expenses)** — when creating overall budget the user should be able to choose a preset of either blank or calculated. If calculated is chosen, then the categories are predefined by a choice of short or long distance move options (calculations are made based on statistical data) reference docs\shared\budgetDesign for calculations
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

- **Title:** Move code entered at sign up does not bring user into the appropriate move
- **Screen / Area:** Sign Up / Create Account
- **Type:** `Bug`
- **Severity:** `Blocker`
- **Steps to Reproduce:**
  1.  Sign up for an account using a valid move code
  2.
- **Expected:** Takes user into the appropriate move and allows confirmation of which Member they are
- **Actual:** Brings user to the create a move screen where it shows the move code entry field again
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
