# Stack-N-Dink — MantisBT Bug Tracking Guide

> **Current Setup Status (Verified `2026-12-01`):** MantisBT is **not yet installed, configured, or connected to GitHub** in this repository. All defects and troubleshooting records are currently tracked locally in `docs/BUG_LOG.md` and `docs/bugs/`. Once the team sets up a local or hosted MantisBT server, follow the workflow below.

---

## 1. Setting Up the MantisBT Project

1. Log in to your team's MantisBT web interface as an **Administrator**.
2. Go to **Manage** -> **Manage Projects** -> **Create New Project**.
3. Enter the project details:
   * **Project Name:** `Stack-N-Dink`
   * **Status:** `development`
   * **View Status:** `public` (or `private` for team-only access)
   * **Description:** `Offline-first JavaFX desktop application for pickleball open-play queue and court management.`
4. Click **Add Project**.
5. Under **Categories**, create component categories matching team ownership:
   * `Core Logic` (`com.stackanddink.core`)
   * `Desktop UI` (`com.stackanddink.desktop` / `app.css`)
   * `Build & CI` (`pom.xml` / GitHub Actions)
   * `Documentation` (`docs/`)

---

## 2. Creating User Accounts and Assigning Roles

1. Navigate to **Manage** -> **Manage Users** -> **Create New Account**.
2. Create accounts for each team member and assign project access levels under **Manage Projects** -> **Stack-N-Dink** -> **Add Users to Project**:
   * **Frontend / UI Developer (`feature/ui-paddle-rack`):** Access Level `Developer`
   * **Core Developer & Integration Coordinator (`feature/core-queue-management`):** Access Level `Developer` (or `Manager`)
   * **QA / Testing / Documentation Developer (`chore/testing-documentation`):** Access Level `Updater` or `Manager` (needed to report, assign, triage, and verify/close issues)

---

## 3. Reporting a Bug

1. Select **Stack-N-Dink** from the top-right project dropdown, then click **Report Issue**.
2. Select the matching **Category** (`Core Logic`, `Desktop UI`, `Build & CI`, or `Documentation`).
3. Fill in the fields using `docs/BUG_REPORT_TEMPLATE.md`:
   * **Summary:** Short, specific title (e.g., `[Core] Removing active court leaves assigned players stranded`).
   * **Description:** Expected result vs. actual result, plus branch/commit, OS, Java version, and Maven version.
   * **Steps to Reproduce:** Numbered steps starting from a clean launch (`mvn javafx:run` or `mvn test`).
   * **Upload Files:** Attach screenshots or terminal logs saved in `docs/evidence/`.
4. Click **Submit Issue** and record the generated MantisBT Ticket ID in `docs/BUG_LOG.md`.

---

## 4. Setting Severity and Priority

Use consistent criteria so developers know which bugs to fix first:

| Severity | Meaning | Example |
| :--- | :--- | :--- |
| **Crash / Block** | App fails to launch, crashes with an unhandled exception, or blocks core testing. | `NullPointerException` when clicking `+ Add Player`. |
| **Major** | Core feature produces wrong results with no workaround. | Court assignment places 5 players on a 4-player court. |
| **Minor** | Visual glitch or minor inconvenience with an easy workaround. | Paddle label text clips slightly on long names. |
| **Trivial** | Typo or cosmetic spacing issue. | Misspelled tooltip text. |

| Priority | When to Use |
| :--- | :--- |
| **Urgent / High** | Blocks other developers, breaks `mvn clean test`, or affects a core demo feature. |
| **Normal** | Standard bug to fix in the current sprint. |
| **Low** | Minor cosmetic polish to address after core features are stable. |

---

## 5. Assigning Bugs to the Responsible Developer

Assign the issue based on which module owns the root cause:
* **UI layout, CSS styling, dialogs, paddle rendering, drag-and-drop** -> Assign to **Frontend / UI Developer**.
* **Player data, waiting queue, court assignments, rotation/stacking rules** -> Assign to **Core Developer**.
* **JUnit test failures caused by test logic, `pom.xml` test config, or CI** -> Assign to **QA / Testing / Documentation Developer**.

---

## 6. Updating Bug Status Workflow

Move issues through these statuses as work progresses:
1. **`new`** — Newly reported by QA; not yet assigned.
2. **`assigned`** — Assigned to the responsible developer for investigation.
3. **`resolved`** — Developer has committed a fix on their branch and marked the resolution (e.g., `fixed`).
4. **`feedback`** — QA needs clarification or the fix failed verification and is returned to the developer.
5. **`closed`** — QA has verified the fix with `mvn clean test` / manual checks and recorded it in `docs/FIX_LOG.md`.

---

## 7. Recording Resolution Details & Linking Commits / Pull Requests

Because MantisBT is not automatically integrated with GitHub in this setup, link code changes manually:
1. When a developer fixes a bug, ask them to include the MantisBT ID and local Bug ID in their commit message or Pull Request description (e.g., `fix(core): prevent duplicate court assignments (BUG-001 / Mantis #0000012)`).
2. In MantisBT, open the issue and add a **Note** containing:
   * **Root cause** of the defect.
   * **Git branch, commit hash, and Pull Request URL** where the fix was implemented.
   * **Verification steps** performed by QA (`mvn clean test` output or UI test confirmation).
3. Update `docs/BUG_LOG.md` (status -> `Verified` / `Closed`) and add a corresponding row in `docs/FIX_LOG.md`.