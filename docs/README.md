# Stack-N-Dink — QA & Documentation Index

This directory contains quality assurance plans, test documentation, bug and fix logs, MantisBT guidelines, and supporting evidence maintained by the QA / Testing / Documentation Developer (`chore/testing-documentation`).

## Directory Structure

| Path | Purpose |
| :--- | :--- |
| `docs/README.md` | Documentation index and QA workflow overview |
| `docs/TEST_PLAN.md` | Testing scope, environment baseline, test strategy, and test cases |
| `docs/BUG_LOG.md` | Active, resolved, and historical (`HIST-001`–`HIST-007`) issue register |
| `docs/FIX_LOG.md` | Record of verified fixes, modified files, and regression checks |
| `docs/BUG_REPORT_TEMPLATE.md` | Standardized template for reporting new defects |
| `docs/MANTISBT_GUIDE.md` | Guide for reporting, triaging, and tracking issues in MantisBT |
| `docs/bugs/` | Individual detailed bug report files |
| `docs/evidence/` | Screenshots, logs, and verification artifacts |

## Running Automated Tests Locally

From the repository root (`Stack-N-Dink/`):

```powershell
# Compile main sources and run all JUnit 5 tests cleanly
mvn clean test

# Launch the JavaFX desktop application for manual UI verification
mvn javafx:run