# Stack-N-Dink — Fix & Verification Log

This document records verified fixes for logged defects and documents the current verification status of historical setup/build records (`HIST-001` through `HIST-007`).

---

## 1. Verified Bug Fixes

*No post-baseline application bugs have been fixed or verified yet.*

| Fix Entry | Related Bug ID | Description of Fix | Files Modified | Responsible Role | Commit / PR Reference | Tests Performed | Verification Result | Remaining Limitations |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| — | — | No post-baseline fixes recorded yet | — | — | — | — | — | — |

---

## 2. Historical Record Verification Baseline (`HIST-001` – `HIST-007`)

> **Verification Note:** Original fix commits for `HIST-001` through `HIST-007` were not preserved in repository history. The table below records what has been **verified** in the current `chore/testing-documentation` workspace as of `2026-12-01`.

| Related ID | Description of Resolution / Current State | Files / Environment Affected | Responsible Role | Commit / PR Reference | Tests Performed | Verification Result | Remaining Limitations |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| `HIST-001` | Local JDK verified (`24.0.2`) with `maven.compiler.release=21` in `pom.xml`. | Local Windows `PATH`, `pom.xml` | QA / Environment | Unverified (original); `babeb4a` (current) | `java -version`, `mvn clean compile` | Verified working locally | Team members should verify JDK 21+ on their own machines. |
| `HIST-002` | Apache Maven `3.9.9` installed and added to Windows User `PATH`. | `%USERPROFILE%\Tools\apache-maven-3.9.9\bin` | QA / Environment | Unverified (original); `babeb4a` (current) | `mvn -version`, `mvn clean test` | Verified working locally | Repository does not include `mvnw.cmd`; each developer must have `mvn` on `PATH`. |
| `HIST-003` | `pom.xml` valid XML structure confirmed and extended with JUnit 5 and Surefire. | `pom.xml` | Project Bootstrap / QA | `1a3b762`, `babeb4a` | `mvn clean test` | Verified (`BUILD SUCCESS`) | None |
| `HIST-004` | `OpenPlaySession` properly packaged in `com.stackanddink.core` and imported by desktop UI and tests. | `OpenPlaySession.java`, `StackAndDinkApp.java`, `OpenPlaySessionTest.java` | Core / UI / QA | `1a3b762`, `babeb4a` | `mvn clean test` (8 unit tests) | Verified (`BUILD SUCCESS`) | Core queue assignment and stacking methods are not yet implemented. |
| `HIST-005` | All class and record declarations compile cleanly under Java 21 target. | `Player.java`, `Court.java`, `OpenPlaySession.java`, `PaddleView.java`, `StackAndDinkApp.java` | Core / UI Developers | `1a3b762` | `mvn clean compile`, `mvn clean test` | Verified (`BUILD SUCCESS`) | None |
| `HIST-006` | `app.css` loads via `getClass().getResource("/com/stackanddink/desktop/app.css")` with missing-file warning fallback. | `StackAndDinkApp.java`, `src/main/resources/com/stackanddink/desktop/app.css` | Frontend / UI Developer | `1a3b762` | Manual UI smoke test (`mvn javafx:run` on 2026-12-01) | Verified visually (CSS styling applied) | No automated headless UI test verifies CSS loading yet. |
| `HIST-007` | Original patch details unverified; current UI layout baseline verified via manual smoke test. | `src/main/java/com/stackanddink/desktop/` | Frontend / UI Developer | Unverified (original); `1a3b762` (current) | Manual UI smoke test (`mvn javafx:run` on 2026-12-01) | Current baseline verified stable | Automated UI/integration regression tests are not yet implemented. |