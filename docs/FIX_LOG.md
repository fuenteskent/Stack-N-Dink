# Stack-N-Dink — Fix & Verification Log

This document records verified fixes for logged defects, QA verification status for Milestone 1 development incidents (`DEV-M1-001` through `DEV-M1-008`), and the verification baseline for historical setup/build records (`HIST-001` through `HIST-007`).

---

## 1. Verified Bug Fixes

*No post-baseline application defects have required separate bug-fix PRs yet.*

| Fix Entry | Related Bug ID | Description of Fix | Files Modified | Responsible Role | Commit / PR Reference | Tests Performed | Verification Result | Remaining Limitations |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| — | — | No post-baseline fixes recorded yet | — | — | — | — | — | — |

---

## 2. Milestone 1 Incident Verification (`DEV-M1-001` – `DEV-M1-008`)

> **Verification Note:** Detailed incident descriptions live in [`docs/development/MILESTONE_1_ERROR_LOG.md`](development/MILESTONE_1_ERROR_LOG.md). The entries below record independent QA verification after Milestone 1 merged into `main` (`d0a8c19`).

| Related ID | Description of Resolution / Current State | Files / Environment Affected | Responsible Role | Commit / PR Reference | Tests Performed | Verification Result | Remaining Limitations |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| `DEV-M1-001` – `DEV-M1-003` | Standard Windows QA workstation uses populated user `.m2` cache and Maven `3.9.9`; full clean lifecycle builds and packages cleanly. | Local `.m2` repository, `pom.xml` | Core / QA | `f694c11`, `7d0d9d2` (PR `#4`) | `mvn clean test` (23 unit tests) | Verified (`BUILD SUCCESS`) | Fresh machines still require initial Maven Central access to populate `.m2`. |
| `DEV-M1-004` – `DEV-M1-005` | GUI smoke driver deferred modal dialogs via `Platform.runLater` and verified native drag transitions on visible desktop window. | `scripts/Milestone1Smoke.java`, `StackAndDinkApp.java` | Core / UI / QA | `f694c11`, `7d0d9d2` (PR `#4`) | `mvn clean javafx:run`, `OpenPlaySessionTest` (`TC-013`–`TC-016`) | Verified working on Windows 11 desktop | Touch-screen double-tap remains pending touch-device QA. |
| `DEV-M1-006` & `DEV-M1-008` | Added edge-triggered drag auto-scrolling and disabled competing `ScrollPane` pointer panning on court and queue viewports. | `StackAndDinkApp.java` | Core / UI | `f694c11`, `7d0d9d2` (PR `#4`) | Manual UI verification (`mvn clean javafx:run`), `TC-014`–`TC-016` | Verified paddle movement and drag/drop work cleanly | Extended stationary edge-hold check remains on device QA checklist. |
| `DEV-M1-007` | Authorized Maven lifecycle verification completed on final Milestone 1 branch prior to merge. | Build / Verification Workflow | Core / QA | `f694c11`, `7d0d9d2` (PR `#4`) | `mvn clean test`, GitHub Actions CI | Verified (`BUILD SUCCESS`) | None |

---

## 3. Live & Scheduled Algorithm Incident Verification (`M2-01` - `M8-01`)

| Related ID | Description of Resolution / Current State | Files / Environment Affected | Responsible Role | Commit / PR Reference | Tests Performed | Verification Result | Remaining Limitations |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| `M2-01`, `M4-01` | Standard Windows QA workstation uses populated user `.m2` cache and Maven `3.9.9`; full clean lifecycle builds cleanly. | Local `.m2` repository, `pom.xml` | Core / QA | `dd0dbb1`, `1280e79` (PR `#5`) | `mvn clean test` (28 unit tests) | Verified (`BUILD SUCCESS`) | Fresh offline machines still require initial cache population. |
| `M2-02` | `StackingMode` distinguishes live, scheduled, and `(Coming Soon)` modes; `OpenPlaySessionTest` (`TC-021`) verifies all three categories. | `StackingMode.java`, `OpenPlaySessionTest.java` | Core / QA | `1280e79`, `b31ac42` (PR `#5`, `#7`) | `mvn clean test` (`TC-021`) | Verified (`BUILD SUCCESS`) | None |
| `M3-01` | `OpenPlaySession.changeAndGet` restores session state, match history, and court numbering when `WwllScheduling.route` throws during tie-break draw. | `OpenPlaySession.java`, `OpenPlaySessionTest.java` | Core / QA | `dd0dbb1`, `1280e79` (PR `#5`) | `OpenPlaySessionTest` (`TC-028`) | Verified (`BUILD SUCCESS`) | None |
| `M5-01`, `M5-02` | Qualified `this.stage` in `StackAndDinkApp.java` and isolated per-attempt bit sets in `ScheduleSearch.java`. | `StackAndDinkApp.java`, `ScheduleSearch.java` | Core / UI | `b31ac42` (PR `#7`) | `mvn clean test`, `ScheduledAlgorithmsSmoke.java` | Verified (`BUILD SUCCESS`) | Dedicated JUnit tests for `SchedulePlan` approval remain queued. |
| `M7-01` | `ScheduleSearch` reports infeasibility proofs for over-constrained one-court setups and schedules valid two-court Round Robin plans. | `ScheduleSearch.java`, `ScheduleRules.java` | Core | `b31ac42` (PR `#7`) | `mvn clean test`, `ScheduledAlgorithmsSmoke.java` | Verified (`BUILD SUCCESS`) | None |
| `M6-DEV-01` – `M6-DEV-07` | Implemented `AdaptiveSkill` ratings/pairing, randomized `FIFO` return order, and immediate `PLAYING` court activation; aligned JUnit suite (`TC-001`–`TC-031`). | `AdaptiveSkill.java`, `OpenPlaySession.java`, `OpenPlaySessionTest.java` | Core / QA | `b8442d6`, `2926ac5` (PR `#9`, `#11`) | `mvn clean test` (31 unit tests) | Verified (`BUILD SUCCESS`) | None |
| `M7-02` | Updated `ScheduleSearch` and `ScheduleFairness` to evaluate intermediate fixture prefixes across multi-court plans. | `ScheduleSearch.java`, `ScheduleFairness.java` | Core | `f59cad2` (PR `#10`) | `mvn clean test` (`TC-030`) | Verified (`BUILD SUCCESS`) | None |
| `M8-01` | `TournamentBracket` and `TournamentDialog` verified via synthetic JavaFX smoke; physical desktop input check queued on QA checklist. | `TournamentBracket.java`, `TournamentDialog.java` | Core / UI / QA | `b31ac42` (PR `#7`) | `mvn clean test` (`TC-021`) | Core guard verified; physical GUI input pending | Physical desktop input verification pending on Windows 11. |

---

## 4. Historical Record Verification Baseline (`HIST-001` – `HIST-007`)

> **Verification Note:** Original fix commits for `HIST-001` through `HIST-007` were not preserved in repository history. The table below records what has been **verified** in the current `chore/testing-documentation` workspace (`d0a8c19`).

| Related ID | Description of Resolution / Current State | Files / Environment Affected | Responsible Role | Commit / PR Reference | Tests Performed | Verification Result | Remaining Limitations |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| `HIST-001` | Local JDK verified (`24.0.2`) with `maven.compiler.release=21` in `pom.xml`. | Local Windows `PATH`, `pom.xml` | QA / Environment | Unverified (original); `babeb4a` (current) | `java -version`, `mvn clean compile` | Verified working locally | Team members should verify JDK 21+ on their own machines. |
| `HIST-002` | Apache Maven `3.9.9` installed and added to Windows User `PATH`. | `%USERPROFILE%\Tools\apache-maven-3.9.9\bin` | QA / Environment | Unverified (original); `babeb4a` (current) | `mvn -version`, `mvn clean test` | Verified working locally | Repository does not include `mvnw.cmd`; each developer must have `mvn` on `PATH`. |
| `HIST-003` | `pom.xml` valid XML structure confirmed and extended with JUnit 5 and Surefire. | `pom.xml` | Project Bootstrap / QA | `1a3b762`, `babeb4a` | `mvn clean test` | Verified (`BUILD SUCCESS`) | None |
| `HIST-004` | `OpenPlaySession` properly packaged in `com.stackanddink.core` and verified across Milestone 1 session, queue, match, and undo features. | `OpenPlaySession.java`, `StackAndDinkApp.java`, `OpenPlaySessionTest.java` | Core / UI / QA | `1a3b762`, `babeb4a`, `7d0d9d2` | `mvn clean test` (23 unit tests) | Verified (`BUILD SUCCESS`) | Mode-specific stacking algorithms remain planned for Milestone 2. |
| `HIST-005` | All class and record declarations compile cleanly under Java 21 target. | `Player.java`, `Court.java`, `Match.java`, `StackingMode.java`, `OpenPlaySession.java`, `PaddleView.java`, `StackAndDinkApp.java` | Core / UI Developers | `1a3b762`, `f694c11` | `mvn clean compile`, `mvn clean test` | Verified (`BUILD SUCCESS`) | None |
| `HIST-006` | `app.css` loads via `getClass().getResource("/com/stackanddink/desktop/app.css")` with missing-file warning fallback. | `StackAndDinkApp.java`, `src/main/resources/com/stackanddink/desktop/app.css` | Frontend / UI Developer | `1a3b762`, `f694c11` | Manual UI smoke test (`mvn clean javafx:run`) | Verified visually (CSS styling applied) | No automated headless UI test verifies CSS loading yet. |
| `HIST-007` | Original patch details unverified; current Milestone 1 UI layout and drag interactions verified via manual smoke test. | `src/main/java/com/stackanddink/desktop/` | Frontend / UI Developer | Unverified (original); `1a3b762`, `f694c11` | Manual UI smoke test (`mvn clean javafx:run`) | Current baseline verified stable | Automated UI/integration regression tests are not yet implemented. |