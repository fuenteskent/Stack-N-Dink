# Stack-N-Dink — QA & Documentation Index

This directory contains quality assurance plans, test documentation, bug and fix logs, MantisBT guidelines, Milestone 1 specifications/handoffs, and supporting evidence maintained by the QA / Testing / Documentation Developer (`chore/testing-documentation`).

## Directory Structure

| Path | Purpose |
| :--- | :--- |
| `docs/README.md` | Documentation index and QA workflow overview |
| `docs/TEST_PLAN.md` | Testing scope, environment baseline, test strategy, and JUnit 5 test cases (`TC-001`–`TC-031`) |
| `docs/BUG_LOG.md` | Active, resolved, Milestone 1 (`DEV-M1-001`–`DEV-M1-008`, `M2-01`–`M8-01`, `M6-DEV-01`–`M7-02`), and historical (`HIST-001`–`HIST-007`) issue register |
| `docs/FIX_LOG.md` | Record of verified fixes, Milestone 1 incident verifications, and regression checks |
| `docs/BUG_REPORT_TEMPLATE.md` | Standardized template for reporting new defects |
| `docs/MANTISBT_GUIDE.md` | Guide for reporting, triaging, and tracking issues in MantisBT |
| `docs/MILESTONE_1_REQUIREMENTS.md` | Functional requirements and acceptance criteria for Milestone 1 |
| `docs/MILESTONE_1_PROGRESS.md` | Milestone 1 implementation progress tracker |
| `docs/MILESTONE_1_HANDOFF.md` | Milestone 1 developer-to-QA acceptance checklist and operating rules |
| `docs/development/MILESTONE_1_ERROR_LOG.md` | Detailed Milestone 1 build, environment, and GUI verification incident log (`DEV-M1-001`–`DEV-M1-008`, `M2-01`–`M8-01`, `M6-DEV-01`–`M7-02`) |
| `docs/bugs/` | Individual detailed bug report files |
| `docs/evidence/` | Screenshots, logs, and verification artifacts |

## Running Automated Tests & Application Locally

From the repository root (`Stack-N-Dink/`):

~~~powershell
# Compile main sources and run all JUnit 5 tests cleanly
mvn clean test

# Run the standalone Milestone 1 core verification script
java --class-path target/classes scripts/Milestone1Smoke.java

# Launch the JavaFX desktop application for manual UI verification
mvn clean javafx:run
~~~