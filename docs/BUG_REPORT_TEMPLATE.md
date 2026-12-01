# Bug Report Template

Save individual bug reports in `docs/bugs/BUG-XXX-short-slug.md` using the structure below, and log a summary entry in `docs/BUG_LOG.md`.

---

## Bug Metadata

* **Bug ID:** `BUG-XXX` *(use local sequential IDs; record MantisBT ID separately once logged)*
* **MantisBT Ticket ID:** `Unassigned` *(do not invent ticket IDs)*
* **Short Title:** `[Component] Concise summary of the defect`
* **Date Reported:** `YYYY-MM-DD`
* **Reporter:** `QA / Testing / Documentation Developer`
* **Assigned Developer:** `Frontend / UI Developer` | `Core Developer` | `QA / Testing / Documentation Developer` | `Unassigned`
* **Severity:** `Critical` | `Major` | `Minor` | `Trivial`
* **Priority:** `High` | `Medium` | `Low`
* **Status:** `Open` | `In Progress` | `Fixed - Pending Verification` | `Verified` | `Closed`

---

## Environment

* **Branch / Commit:** `<branch-name> (<commit-hash-if-known>)`
* **Operating System:** `Windows 11`
* **Java Version:** `<output of java -version>`
* **Maven Version:** `<output of mvn -version>`

---

## Steps to Reproduce

1. Launch the application (`mvn javafx:run`) or execute the relevant JUnit test (`mvn test`).
2. Perform action A...
3. Perform action B...

---

## Expected Result

Describe clearly what should happen according to implemented requirements or specifications.

---

## Actual Result

Describe what actually happened, including exact error messages, stack traces, or unexpected UI behavior.

---

## Supporting Evidence

* Screenshot or log path in `docs/evidence/` (e.g., `docs/evidence/BUG-001-error.png`)
* Related JUnit test class/method (if applicable)