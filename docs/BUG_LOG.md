# Stack-N-Dink — Bug Log

This document tracks confirmed application defects discovered during QA testing as well as retrospective troubleshooting incidents (`HIST-001` through `HIST-007`) recorded during early environment and project setup.

---

## 1. Active & Resolved Application Bugs

*No confirmed application defects have been logged since the JUnit 5 baseline (`babeb4a`) was established.*

| Bug ID | MantisBT ID | Short Title | Date Reported | Severity | Priority | Status | Assigned Developer |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| — | — | No active bugs logged yet | — | — | — | — | — |

---

## 2. Historical Troubleshooting Records (`HIST-001` – `HIST-007`)

> **Documentation Notice:** The entries below (`HIST-001` through `HIST-007`) are retrospective troubleshooting records reconstructed from early development setup notes and screenshots. They represent historical setup or build incidents—**not** confirmed active application defects and **not** MantisBT ticket IDs. Where exact error messages, dates, or fix commits were not preserved, those fields are explicitly marked as **Unverified**.

### `HIST-001` — Java Version and `PATH` Configuration
* **Category:** Development Environment Configuration
* **Date Reported:** Unverified (early project setup)
* **Environment:** Windows 11 (exact original JDK build unverified)
* **Summary:** Terminal commands failed or resolved to an unexpected Java runtime due to missing or misconfigured `JAVA_HOME` / `PATH` entries.
* **Expected Result:** `java -version` and Maven compilation resolve cleanly to a compatible JDK (target release 21).
* **Actual Result:** Java command resolution or version mismatch prevented building/running until `PATH` was updated. *(Exact original console output: Unverified.)*
* **Severity / Priority:** Environment Setup / High (blocked local compilation)
* **Status:** Resolved locally (current verified local runtime: Oracle JDK `24.0.2` compiling with `<maven.compiler.release>21</maven.compiler.release>`)
* **Assigned Role:** Development Environment / QA Baseline

### `HIST-002` — Maven Installation and `PATH` Configuration
* **Category:** Development Environment Configuration
* **Date Reported:** Unverified (early project setup; reproduced on QA workstation 2026-12-01)
* **Environment:** Windows 11, PowerShell
* **Summary:** Running `mvn` in the terminal failed with `CommandNotFoundException` because Apache Maven was not installed or its `bin` directory was missing from the Windows `PATH`.
* **Expected Result:** `mvn -version` prints the installed Apache Maven version and Java runtime.
* **Actual Result:** `'mvn' is not recognized as the name of a cmdlet, function, script file, or operable program.`
* **Severity / Priority:** Environment Setup / High (blocked Maven builds and tests)
* **Status:** Resolved locally on QA machine (Apache Maven `3.9.9` installed under `%USERPROFILE%\Tools\apache-maven-3.9.9\bin` and added to User `PATH` on 2026-12-01)
* **Assigned Role:** Development Environment / QA Baseline

### `HIST-003` — Invalid Maven `pom.xml` XML Formatting
* **Category:** Build Configuration
* **Date Reported:** Unverified (early bootstrap setup)
* **Environment:** Maven project configuration (`pom.xml`)
* **Summary:** Malformed XML syntax or structure in `pom.xml` prevented Maven from parsing the project object model.
* **Expected Result:** Maven parses `pom.xml` cleanly and executes build lifecycle phases (`compile`, `test`).
* **Actual Result:** Maven reported a POM parsing error. *(Exact line numbers and original stack trace: Unverified.)*
* **Severity / Priority:** Build Configuration / High
* **Status:** Superseded / Verified clean in current `pom.xml` (`mvn clean compile` and `mvn clean test` succeed on branch `chore/testing-documentation`)
* **Assigned Role:** Project Bootstrap / QA Verification

### `HIST-004` — Unresolved `OpenPlaySession` Reference
* **Category:** Java Compilation / Package Import
* **Date Reported:** Unverified (early core/UI integration)
* **Environment:** Java compiler (`javac`)
* **Summary:** A class referencing `OpenPlaySession` failed to compile because the symbol or `com.stackanddink.core.OpenPlaySession` import could not be resolved.
* **Expected Result:** `OpenPlaySession` compiles cleanly and is accessible to `com.stackanddink.desktop` classes.
* **Actual Result:** Compiler reported an unresolved symbol/reference for `OpenPlaySession`. *(Exact original file and error text: Unverified.)*
* **Severity / Priority:** Build / Compilation / High
* **Status:** Superseded / Verified clean in current source tree (`OpenPlaySession.java` exists in `com.stackanddink.core` and compiles cleanly)
* **Assigned Role:** Core / UI Development

### `HIST-005` — Java Compiler Errors Involving Class Declarations
* **Category:** Java Compilation / Syntax
* **Date Reported:** Unverified (early source authoring)
* **Environment:** Java compiler (`javac`)
* **Summary:** Compiler errors occurred around class or record declarations (such as mismatched file/class names or declaration syntax).
* **Expected Result:** All `.java` files declare top-level types matching their filenames and compile without syntax errors.
* **Actual Result:** `javac` rejected class declaration syntax during compilation. *(Exact original source snippet and error output: Unverified.)*
* **Severity / Priority:** Build / Compilation / Medium
* **Status:** Superseded / Verified clean in current source tree (all 5 main classes and 1 test class compile cleanly)
* **Assigned Role:** Core / UI Development

### `HIST-006` — JavaFX Stylesheet Resource Loading
* **Category:** UI Resource Loading
* **Date Reported:** Unverified (early JavaFX UI setup)
* **Environment:** JavaFX `21.0.13`, `StackAndDinkApp.java`, `src/main/resources/com/stackanddink/desktop/app.css`
* **Summary:** Application stylesheet `app.css` failed to load at runtime due to resource path or classpath packaging issues.
* **Expected Result:** `getClass().getResource("/com/stackanddink/desktop/app.css")` locates the stylesheet and applies UI styling without warnings.
* **Actual Result:** Stylesheet was not found on the classpath, leaving UI controls unstyled or logging a missing-resource warning. *(Exact original screenshot/log: Unverified.)*
* **Severity / Priority:** UI / Minor
* **Status:** Verified working in current build (`StackAndDinkApp.java` includes a null check and warning fallback; manual smoke test on 2026-12-01 confirmed `app.css` styling renders properly)
* **Assigned Role:** Frontend / UI Developer

### `HIST-007` — UI Regression After Copying a Patch
* **Category:** UI Regression / Code Integration
* **Date Reported:** Unverified (early UI iteration)
* **Environment:** `src/main/java/com/stackanddink/desktop/`
* **Summary:** Applying a manual code patch introduced a regression in the JavaFX UI layout or behavior.
* **Expected Result:** UI updates preserve existing layout structure and working player/court interactions.
* **Actual Result:** Visual or interactive regression occurred after pasting/merging UI changes. *(Exact original regression details and resolution commit: Unverified.)*
* **Severity / Priority:** UI Regression / Medium
* **Status:** Historical / Unverified original patch details (current UI layout verified via manual smoke test on 2026-12-01)
* **Assigned Role:** Frontend / UI Developer