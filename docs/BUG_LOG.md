# Stack-N-Dink — Bug Log

This document tracks confirmed application defects discovered during QA testing, cross-references Milestone 1 development incidents (`DEV-M1-001` through `DEV-M1-008`), and preserves retrospective troubleshooting records (`HIST-001` through `HIST-007`) from early project setup.

---

## 1. Active & Resolved Application Bugs

*No confirmed open application defects exist on `main` (`d0a8c19`).*

| Bug ID | MantisBT ID | Short Title | Date Reported | Severity | Priority | Status | Assigned Developer |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| — | — | No active bugs logged yet | — | — | — | — | — |

---

## 2. Milestone 1 Development & Environment Incidents (`DEV-M1-001` – `DEV-M1-008`)

Full reproduction steps, root causes, and verification evidence are recorded in [`docs/development/MILESTONE_1_ERROR_LOG.md`](development/MILESTONE_1_ERROR_LOG.md).

| Incident ID | Category | Summary | Status |
| :--- | :--- | :--- | :--- |
| `DEV-M1-001` | Build Environment | Default local Maven repository path (`C:\.m2\repository`) inaccessible in sandboxed shell; resolved by pointing Maven to user cache with process-local resolver locks. | Fixed by developer |
| `DEV-M1-002` | Compilation Environment | Sandboxed `clean compile` hit `AccessDeniedException` closing `javafx-controls-21.0.13-win.jar`; resolved outside sandbox. | Fixed by developer |
| `DEV-M1-003` | Build Environment | Offline `mvn clean verify` lacked `maven-jar-plugin:3.5.1` in cache; resolved via populated local Maven cache. | Fixed by developer |
| `DEV-M1-004` | Verification Harness | Automated GUI smoke driver invoked modal `showAndWait` inside `PauseTransition`; resolved by deferring with `Platform.runLater`. | Fixed by developer |
| `DEV-M1-005` | GUI Verification | Headless `JavaFX Robot` failed to trigger native court-to-queue drag events; verified via visible desktop process and Windows app driver. | Fixed by developer |
| `DEV-M1-006` | GUI Interaction | Fixed-size court cards hid offscreen drop targets during drag; resolved by adding edge-triggered auto-scrolling timers on court and queue viewports. | Fixed by developer |
| `DEV-M1-007` | Tool Approval | Verification command blocked by stale read-only audit check; resolved on authorized retry. | Fixed by developer |
| `DEV-M1-008` | GUI Interaction | `ScrollPane` pointer panning competed with native paddle drag during cross-court swaps; resolved by disabling pointer panning on both scroll panes. | Fixed by developer |

---

## 3. Live & Scheduled Algorithm Development Incidents (`M2-01` - `M8-01`)

Full reproduction steps and root causes are recorded in [`docs/development/M2_ERROR_LOG.md`](development/M2_ERROR_LOG.md) through [`docs/development/M8_ERROR_LOG.md`](development/M8_ERROR_LOG.md).

| Incident ID | Source Log | Category | Summary | Status |
| :--- | :--- | :--- | :--- | :--- |
| `M2-01` | `M2_ERROR_LOG.md` | Build Environment | Restricted host cache paths blocked default `.m2` locks during offline Maven build; resolved via writable `-Dmaven.repo.local` cache. | Fixed by developer |
| `M2-02` | `M2_ERROR_LOG.md` | Verification Script | Legacy `Milestone1Smoke.java` expected `FIFO` to remain labeled `(Coming Soon)` after M2 went live; superseded by `LiveAlgorithmsSmoke.java`. | Fixed by developer |
| `M3-01` | `M3_ERROR_LOG.md` | Core Transaction Rollback | Failed random tie-break draw in 5-player WWLL `completeMatch` left court vacated before commit validation; resolved in `OpenPlaySession.changeAndGet` rollback and verified by `TC-028`. | Verified by QA (`TC-028`) |
| `M4-01` | `M4_ERROR_LOG.md` | Build Environment | Offline `mvn clean verify` lacked `maven-jar-plugin:3.5.1` in copied cache; resolved by populating local Maven cache. | Fixed by developer |
| `M5-01` | `M5_ERROR_LOG.md` | Java Compilation | Unqualified `stage` reference in button field initializer caused `illegal forward reference` in `StackAndDinkApp.java`; resolved by qualifying with `this.stage`. | Fixed by developer |
| `M5-02` | `M5_ERROR_LOG.md` | Search State Isolation | Interrupted fairness search pass could mutate shared `ScheduleSearch.initialUsed` bit set; resolved by cloning bit sets per search attempt. | Fixed by developer |
| `M7-01` | `M7_ERROR_LOG.md` | Scheduling Feasibility | Six fixed teams on one court for 10 matches with a two-round rest constraint is mathematically infeasible; generator returns infeasibility proof and test uses two courts. | Fixed by developer |
| `M6-DEV-01` – `M6-DEV-07` | `M6_ERROR_LOG.md` | Adaptive Skill & FIFO Shuffle | Added `Skill-Based Matchmaking` (`AdaptiveSkill`) and randomized `FIFO` queue returns; aligned `TC-020`, `TC-021`, `TC-024`, and added `TC-029`. | Verified by QA (`TC-029`) |
| `M7-02` | `M7_ERROR_LOG.md` | Multi-Court Checkpoints | Fixed round-checkpoint preview scoring so intermediate multi-court fixtures are evaluated accurately during replanning. | Fixed by developer |
| `M8-01` | `M8_ERROR_LOG.md` | GUI Automation Access | Automated Computer Use input timed out during window control approval; verified via synthetic JavaFX events, with physical input check queued for QA. | Pending physical QA |

---

## 4. Historical Troubleshooting Records (`HIST-001` – `HIST-007`)

> **Documentation Notice:** The entries below (`HIST-001` through `HIST-007`) are retrospective troubleshooting records reconstructed from early development setup notes and screenshots. They represent historical setup or build incidents—**not** confirmed active application defects and **not** MantisBT ticket IDs. Where exact error messages, dates, or fix commits were not preserved, those fields are explicitly marked as **Unverified**.

### `HIST-001` — Java Version and `PATH` Configuration
- **Category:** Development Environment Configuration
- **Date Reported:** Unverified (early project setup)
- **Environment:** Windows 11 (exact original JDK build unverified)
- **Summary:** Terminal commands failed or resolved to an unexpected Java runtime due to missing or misconfigured `JAVA_HOME` / `PATH` entries.
- **Expected Result:** `java -version` and Maven compilation resolve cleanly to a compatible JDK (target release 21).
- **Actual Result:** Java command resolution or version mismatch prevented building/running until `PATH` was updated. *(Exact original console output: Unverified.)*
- **Severity / Priority:** Environment Setup / High (blocked local compilation)
- **Status:** Resolved locally (current verified local runtime: Oracle JDK `24.0.2` compiling with `<maven.compiler.release>21</maven.compiler.release>`)
- **Assigned Role:** Development Environment / QA Baseline

### `HIST-002` — Maven Installation and `PATH` Configuration
- **Category:** Development Environment Configuration
- **Date Reported:** Unverified (early project setup; reproduced on QA workstation 2026-12-01)
- **Environment:** Windows 11, PowerShell
- **Summary:** Running `mvn` in the terminal failed with `CommandNotFoundException` because Apache Maven was not installed or its `bin` directory was missing from the Windows `PATH`.
- **Expected Result:** `mvn -version` prints the installed Apache Maven version and Java runtime.
- **Actual Result:** `'mvn' is not recognized as the name of a cmdlet, function, script file, or operable program.`
- **Severity / Priority:** Environment Setup / High (blocked Maven builds and tests)
- **Status:** Resolved locally on QA machine (Apache Maven `3.9.9` installed under `%USERPROFILE%\Tools\apache-maven-3.9.9\bin` and added to User `PATH` on 2026-12-01)
- **Assigned Role:** Development Environment / QA Baseline

### `HIST-003` — Invalid Maven `pom.xml` XML Formatting
- **Category:** Build Configuration
- **Date Reported:** Unverified (early bootstrap setup)
- **Environment:** Maven project configuration (`pom.xml`)
- **Summary:** Malformed XML syntax or structure in `pom.xml` prevented Maven from parsing the project object model.
- **Expected Result:** Maven parses `pom.xml` cleanly and executes build lifecycle phases (`compile`, `test`).
- **Actual Result:** Maven reported a POM parsing error. *(Exact line numbers and original stack trace: Unverified.)*
- **Severity / Priority:** Build Configuration / High
- **Status:** Superseded / Verified clean in current `pom.xml` (`mvn clean compile` and `mvn clean test` succeed on branch `chore/testing-documentation`)
- **Assigned Role:** Project Bootstrap / QA Verification

### `HIST-004` — Unresolved `OpenPlaySession` Reference
- **Category:** Java Compilation / Package Import
- **Date Reported:** Unverified (early core/UI integration)
- **Environment:** Java compiler (`javac`)
- **Summary:** A class referencing `OpenPlaySession` failed to compile because the symbol or `com.stackanddink.core.OpenPlaySession` import could not be resolved.
- **Expected Result:** `OpenPlaySession` compiles cleanly and is accessible to `com.stackanddink.desktop` classes.
- **Actual Result:** Compiler reported an unresolved symbol/reference for `OpenPlaySession`. *(Exact original file and error text: Unverified.)*
- **Severity / Priority:** Build / Compilation / High
- **Status:** Superseded / Verified clean in current source tree (`OpenPlaySession.java` exists in `com.stackanddink.core` and compiles cleanly)
- **Assigned Role:** Core / UI Development

### `HIST-005` — Java Compiler Errors Involving Class Declarations
- **Category:** Java Compilation / Syntax
- **Date Reported:** Unverified (early source authoring)
- **Environment:** Java compiler (`javac`)
- **Summary:** Compiler errors occurred around class or record declarations (such as mismatched file/class names or declaration syntax).
- **Expected Result:** All `.java` files declare top-level types matching their filenames and compile without syntax errors.
- **Actual Result:** `javac` rejected class declaration syntax during compilation. *(Exact original source snippet and error output: Unverified.)*
- **Severity / Priority:** Build / Compilation / Medium
- **Status:** Superseded / Verified clean in current source tree (all 7 main classes and 1 test class compile cleanly)
- **Assigned Role:** Core / UI Development

### `HIST-006` — JavaFX Stylesheet Resource Loading
- **Category:** UI Resource Loading
- **Date Reported:** Unverified (early JavaFX UI setup)
- **Environment:** JavaFX `21.0.13`, `StackAndDinkApp.java`, `src/main/resources/com/stackanddink/desktop/app.css`
- **Summary:** Application stylesheet `app.css` failed to load at runtime due to resource path or classpath packaging issues.
- **Expected Result:** `getClass().getResource("/com/stackanddink/desktop/app.css")` locates the stylesheet and applies UI styling without warnings.
- **Actual Result:** Stylesheet was not found on the classpath, leaving UI controls unstyled or logging a missing-resource warning. *(Exact original screenshot/log: Unverified.)*
- **Severity / Priority:** UI / Minor
- **Status:** Verified working in current build (`StackAndDinkApp.java` includes a null check and warning fallback; manual smoke test on 2026-12-01 confirmed `app.css` styling renders properly)
- **Assigned Role:** Frontend / UI Developer

### `HIST-007` — UI Regression After Copying a Patch
- **Category:** UI Regression / Code Integration
- **Date Reported:** Unverified (early UI iteration)
- **Environment:** `src/main/java/com/stackanddink/desktop/`
- **Summary:** Applying a manual code patch introduced a regression in the JavaFX UI layout or behavior.
- **Expected Result:** UI updates preserve existing layout structure and working player/court interactions.
- **Actual Result:** Visual or interactive regression occurred after pasting/merging UI changes. *(Exact original regression details and resolution commit: Unverified.)*
- **Severity / Priority:** UI Regression / Medium
- **Status:** Historical / Unverified original patch details (current UI layout verified via manual smoke test on 2026-12-01)
- **Assigned Role:** Frontend / UI Developer