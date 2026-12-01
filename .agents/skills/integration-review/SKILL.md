---
name: integration-review
description: Perform read-only Stack-N-Dink Git branch audits and pull request reviews. Use to verify merge status, core and JavaFX compatibility, test evidence, or team handoffs.
---

# Integration review

1. Read `AGENTS.md` and identify the requested base and head. Use non-mutating inspection such as `git --no-optional-locks status`, `git branch -avv`, `git log`, `git merge-base --is-ancestor`, `git diff`, and `git show`. Distinguish cached remote-tracking refs from live results. If live remote verification is in scope, use `git ls-remote` to read remote refs without updating local refs.
2. Review the committed diff and inspect local edits separately when relevant. Verify that the core stays JavaFX-independent, desktop callers retain working entry points, and public API changes have a compatibility plan. Trace affected operations from UI input through core validation and back to display. Check for duplicate player locations, stale actions, partial mutations, and occupied-court removal.
3. Inspect test sources, Maven test configuration, and available CI or test reports. Verify the commit associated with any existing result and report what it covers. State when tests were not run or evidence is missing. Keep review read-only, including the working tree, index, branches, and pull request. Use inspection to verify testing evidence because Maven builds and test runs write artifacts.
4. Report the refs and commit IDs inspected, then list actionable findings by severity with file and line references. Distinguish verified facts, assumptions, and unverified behavior. Identify blockers and owners for the Core Developer / Integration Coordinator, UI Developer, and QA / Documentation Developer as applicable.
