# STACK-N-DINK — AUTONOMOUS DEVELOPMENT MILESTONE 1

## Core usability amendment, December 2, 2026

This amendment supersedes the manual start, game cancellation, active-court editing locks, queue-only player options, and single-entry registration requirements in the original milestone below.

- A full eligible court activates automatically in the same session transaction that filled it. Finish Game opens winner and optional score entry. Dismissing that dialog leaves the match and session intact. Only confirmed, valid results update history or invoke an algorithm.
- Organizers can move and swap paddles in the queue and on courts. A lineup edit invalidates the prior result identity. A full, valid replacement lineup becomes active. Moving a paddle out of a full court preserves the manual hold and disables Finish Game until the lineup is complete again.
- Scheduled and tournament fixtures retain their official identity independently of the organizer's arrangement. A mismatched court shows a repair instruction and cannot complete the fixture. Restoring the correct teams enables Finish Game. Scheduled play retains replan and round barriers, and tournament progression uses the verified winning team.
- Double-clicking a paddle in the queue or on a court opens the organizer's player options. Player IDs survive rename and determine removal, history and skill attribution. Viewing Mode keeps its existing presentation access rules and excludes private player options and ratings.
- Add Players accepts one name per line and submits the batch explicitly. In M6, enter `Name - Rating` or omit a rating for NR. Validate every line before mutating the session. One Undo restores every player and court assignment made by the batch.
- A confirmed Reset Session creates a new session ID, clears all session data and Undo, and recreates the fresh application state of FIFO and one empty court. Dismissing the confirmation preserves the current session.

## 1. PRIMARY OBJECTIVE

Extend the existing Stack-N-Dink JavaFX prototype into a functional offline pickleball open-play main system. Milestone 1 focuses on player, court, and match mechanics.

This is a long-horizon autonomous development assignment.

Do not stop after completing an individual feature. Progress through every milestone in this specification, continuously implementing, testing, debugging, reviewing, and improving the application until the completion criteria are satisfied or a genuine blocker prevents further progress.

The deliverable is working, tested software, not merely a development plan.

## 2. PROJECT CONTEXT

- Project: Stack-N-Dink
- Programming language: Java 21
- GUI: JavaFX
- Build system: Maven
- Version control: Git and GitHub
- Testing framework: JUnit
- Primary platform: Windows desktop
- Future platforms: Android and iOS
- Design: Offline-first, no accounts or internet required during normal operation.

The existing application contains a working visual prototype with player registration, paddle graphics, dynamic court creation, court cards, and scrolling.

Preserve and extend this implementation.

Read AGENTS.md and applicable repository documentation before beginning.

Use the following installed skills when appropriate:

- $core-development
- $integration-review
- $ponytail

If a skill is unavailable, continue using the repository instructions. Do not fabricate or install additional skills.

Ponytail's simplicity principles must not override correctness, validation, testing, or explicit product requirements.

## 3. ARCHITECTURAL REQUIREMENTS

Maintain the separation between the reusable Java core and the JavaFX desktop interface.

- Core owns all authoritative application state.
- JavaFX renders state and sends user commands to the core.
- Never maintain conflicting player assignments in separate UI collections.
- Identify players using stable UUIDs.
- Preserve the existing repository, technology stack, and working functionality.
- Avoid unnecessary dependencies, abstractions, and architectural rewrites.
- Keep the temporary match return and court autofill independently verifiable.
- Make future scheduling modes easy to introduce.
- Preserve the existing cream, sage-green, and terracotta visual design.
- Preserve fixed-size court cards with vertical scrolling.
- Preserve horizontally scrolling waiting paddles.
- Keep the application title as Stack-N-Dink.

## 4. AUTONOMOUS EXECUTION RULES

Work only on the approved feature/milestone-1-functional-system branch.

Verify the current branch and working tree before editing.

This assignment authorizes implementation within the repository's core, desktop, resources, tests, and necessary Maven testing configuration, provided the team has approved this integration scope.

Do not overwrite unrelated teammate changes.

You are authorized to perform routine repository operations needed for this assignment, including:

- Reading existing files.
- Creating necessary source and test files.
- Editing relevant Java, CSS, and project documentation files.
- Running Maven builds and tests.
- Downloading necessary declared Maven dependencies through approved network access.
- Inspecting Git status, history, and diffs.
- Debugging compilation and runtime failures.
- Refactoring affected code when genuinely necessary.
- Running bounded application smoke tests.

Do not request confirmation for ordinary implementation decisions already covered by this specification.

Do not bypass sandbox restrictions or approval controls.

Do not modify unrelated repositories, global system settings, credentials, installed plugins, or personal files.

Do not commit, push, merge, force-push, reset, or discard existing changes without separate authorization.

## 5. DEVELOPMENT LOOP

For every milestone:

1. Inspect the relevant existing implementation.
2. Establish the required behavior and acceptance tests.
3. Implement the smallest complete solution.
4. Add or update automated tests.
5. Compile the application.
6. Execute applicable tests.
7. Investigate failures.
8. Correct the underlying cause.
9. Repeat verification.
10. Review the implementation against the requirements.
11. Document the completed milestone.
12. Continue automatically to the next milestone.

Do not pause between successful milestones merely to ask whether to continue.

Do not disable, weaken, skip, or delete legitimate failing tests to obtain a passing build.

If a particular approach fails repeatedly, change the approach after investigating the cause rather than repeating the same unsuccessful operation.

Maintain a progress ledger in docs/MILESTONE_1_PROGRESS.md containing completed tasks, pending tasks, files modified, actual test results, decisions, and known limitations.

Use the ledger to recover context after interruptions or context compaction.

# MILESTONE M1.1 — CORE SESSION AND PLAYER LOCATION SYSTEM

Implement a reliable authoritative session state.

Requirements:

- Maintain the complete registered-player roster.
- Maintain a separate ordered waiting queue.
- Maintain exactly four stable player slots for every court.
- Support multiple dynamic courts.
- Maintain distinct player identities even when names are identical.
- Prevent duplicate player assignments.
- Prevent lost players.
- Prevent invalid court and queue positions.
- Expose immutable state snapshots for UI rendering.
- Support late arrivals.
- Preserve manually established arrangements.

A registered active player must appear in exactly one location:

- Waiting queue; or
- One specific court slot.

All rejected operations must leave application state unchanged.

# MILESTONE M1.2 — AUTOMATIC COURT FILLING

Implement automatic player assignment.

The first four eligible waiting players must automatically fill an available empty court.

Rules:

1. Players nearest the left side of the waiting queue have priority.
2. Process available courts deterministically, preferably in ascending court-number order.
3. An empty court should receive four players when at least four eligible players are available.
4. A partially filled court that has not yet reached four players may automatically receive additional waiting players.
5. When multiple courts are available, continue assigning players while sufficient eligible players remain.
6. Automatically fill courts after applicable events, including player registration, court creation, and completed matches.
7. Automatic filling must not automatically start a match. The organizer confirms the match using Start Game.

IMPORTANT MANUAL OVERRIDE EXCEPTION:

If a court already contained four players and the organizer manually removes one or more players, do not automatically fill the newly empty positions.

Those empty positions must remain available for intentional manual arrangement.

New player arrivals, queue refreshes, and automatic court filling must not immediately reverse that manual decision.

Provide an explicit way to resume automatic filling for that court.

After a match is completed and its court is cleared, normal automatic filling may resume.

Track the distinction between:

- A court that has not yet been filled.
- A court deliberately left incomplete by the organizer.
- A ready court containing four players.
- A court currently playing.

# MILESTONE M1.3 — COMPLETE MANUAL PADDLE MOVEMENT

Implement working JavaFX drag-and-drop interactions.

The organizer must be able to:

- Reorder players within the waiting queue.
- Move players to the front or back of the queue.
- Insert players between other waiting players.
- Drag waiting players into empty court slots.
- Remove players from courts by dragging them into the waiting queue.
- Swap two waiting players.
- Swap players within the same court.
- Swap players between different courts.
- Swap a waiting player with a player occupying a court slot.

Dragging onto an occupied player position should perform an intentional swap.

Dragging between waiting paddles should insert or reorder the player at the indicated queue position.

Requirements:

- Use player UUIDs rather than names or visual positions as identities.
- Provide clear drop-target feedback.
- Update authoritative core state before refreshing the UI.
- Preserve the relative order of unaffected players.
- Reject invalid and stale drag operations safely.
- Do not lose or duplicate players.
- Do not reverse manual changes through automatic recalculation.
- Preserve scrolling when practical.
- Prevent drag interactions from unintentionally triggering player-option dialogs.

For this milestone, protect active matches from ordinary paddle reassignment. If an organizer needs to rearrange a currently playing court, provide an explicit confirmed match-cancellation or correction action before rearranging players.

# MILESTONE M1.4 — PLAYER OPTIONS

Double-clicking or double-tapping a waiting player paddle must display a simple options menu.

Required options:

- Rename Player
- Remove Player
- Cancel

Rename Player:

- Preserve the player's UUID.
- Update the name throughout current session views.
- Reject blank names.
- Do not reset queue position or statistics.
- Preserve historical match identities and recorded names.

Remove Player:

- Remove the player from the active session and waiting queue.
- Require confirmation where appropriate.
- Preserve completed match history.
- Support undo.

Cancel:

- Close the options menu without modifying anything.

The menu must not open unintentionally while dragging a paddle.

# MILESTONE M1.5 — MATCH LIFECYCLE

Implement a complete match lifecycle.

Court statuses should include:

- AVAILABLE
- WAITING FOR PLAYERS
- READY
- PLAYING

A court becomes READY when four players are assigned.

Team arrangement:

- Top two players constitute Team A.
- Bottom two players constitute Team B.

Start Game:

- Requires four valid and distinct players.
- Records the participating players and teams.
- Records the stacking mode preview selected at match start.
- Changes the court status to PLAYING.

End Game:

- Allows the organizer to select Team A Wins or Team B Wins.
- Scores are optional.
- A match must be completable without entering scores.
- Records the result in match history.
- Returns the players using the temporary rule in M1.6.
- Allows the court to receive its next assignment.
- Prevents the same match from being completed twice.

Multiple courts must operate independently and finish games at different times.

# MILESTONE M1.6 — STACKING MODE PREVIEW AND TEMPORARY MATCH RETURN

Milestone 1 establishes the functional main system and court mechanics. Full stacking algorithms are deferred. The project owner will provide rules for FIFO, Win-Win-Lose-Lose, Winner Stays, Rotating Partners, skill-based matchmaking, Round Robin, and tournament scheduling individually in later milestones.

- Preserve the stacking mode selector and clearly label all algorithms Coming Soon. The preview selection can be changed and recorded with new matches for reference. It does not change scheduling or an already-started match.
- Temporarily return all four players to the queue tail in court slot order, regardless of the winner, optional score, or preview selection. Existing waiting players keep their queue positions ahead of returning players. No automatic return reprioritization occurs.
- Apply normal court autofill after the return. Keep the two operations separate so a future approved post-match rule can change how players return independently of how courts fill.
- Keep the extension point small and plain Java. Preserve shared queue, court, and match functionality when adapting provisional implementations.

# MILESTONE M1.7 — INTERACTIVE VIEWING MODE

Implement a Viewing Mode accessible from the main interface.

Viewing Mode must:

- Hide the waiting queue.
- Hide unnecessary player-management controls.
- Display court numbers prominently.
- Display player names and team arrangements.
- Display match status.
- Allow ready matches to be started.
- Allow the organizer to select the winning team of a completed match.
- Continue applying temporary match return and automatic court filling.
- Automatically update court assignments after results are recorded.
- Provide a clear Exit Viewing Mode button.

Viewing Mode is not a separate session.

It must use exactly the same underlying state as the normal organizer interface.

Entering and exiting Viewing Mode must never reset the queue, players, court assignments, match history, or stacking mode preview selection.

Optimize the display for visibility at actual pickleball events.

# MILESTONE M1.8 — UNDO SYSTEM

Implement a clearly accessible Undo button.

Undo must restore the previous valid session state after an organizer action.

At minimum, support undoing:

- Player registration.
- Player removal.
- Player renaming.
- Queue reordering.
- Paddle movement.
- Player swapping.
- Court creation.
- Court removal.
- Automatic assignments caused by an organizer action.
- Match completion and its resulting queue changes, where safely reversible.

Treat related changes as one transaction.

Example:

If adding a player causes an automatic court assignment, undoing that action must restore the state before both registration and automatic assignment.

Undo must restore:

- Player identities.
- Queue order.
- Court assignments.
- Court statuses.
- Manual autofill suppression state.
- Relevant match history.
- Relevant player statistics.
- Autofill and stacking mode preview state.

Maintain a reasonable undo history without unnecessarily consuming memory.

Do not allow undo to produce duplicate assignments, invalid matches, or partial state restoration.

Disable Undo when no reversible action exists.

Any action that cannot safely be undone must be clearly identified rather than silently producing inconsistent state.

# MILESTONE M1.9 — MATCH HISTORY

Implement a functional History button and match-history interface.

Display completed games, including:

- Unique match ID.
- Court number.
- Team A players.
- Team B players.
- Winning team.
- Losing team.
- Match completion time.
- Temporary rotation and the preview selection recorded at match start.
- Optional score.

Provide a chronological list of previously completed games.

The organizer must be able to inspect previous results without interrupting the active session.

Player renaming and removal must not destroy historical match records.

History must remain consistent after undoing a completed match.

At minimum, preserve history throughout the current session.

If a compatible local persistence implementation already exists, integrate history with it. Otherwise, document restart persistence as a pending requirement for the next milestone rather than introducing an unnecessarily large storage subsystem.

# MILESTONE M1.10 — TESTING AND FINAL INTEGRATION

Configure JUnit and Maven Surefire if they are not already available and the testing changes are within the approved integration scope.

Preserve existing JavaFX configuration.

Create meaningful automated tests covering at least:

- Player registration and validation.
- Duplicate display names with distinct identities.
- Automatic assignment of the first four waiting players.
- Automatic filling across multiple courts.
- Filling eligible partially occupied courts.
- Preservation of manually created empty court slots.
- Explicit resumption of automatic filling.
- All supported player movement and swapping combinations.
- Invalid and stale movements.
- Player removal and renaming.
- Court addition and removal.
- Prevention of unsafe occupied-court removal.
- Match starting and completion.
- Completion without scores.
- Duplicate match completion prevention.
- Temporary return in slot order regardless of winner, score, or preview selection.
- Matches completing in different orders across courts.
- Preview switching without affecting assignments, history, or rotation behavior.
- Undo of each supported operation.
- Match history consistency.
- Player-location invariants after every mutation.

Create an automated simulation or regression test covering at least 20 completed game rotations with multiple courts and varying player arrival patterns.

Verify that no registered active player is lost, duplicated, or assigned to multiple locations.

Test core logic without initializing JavaFX.

Run the complete verification suite using Maven:

- mvn clean compile
- mvn clean test
- mvn clean verify

Perform JavaFX smoke testing where the environment permits it.

If graphical testing cannot be performed autonomously, create a precise manual verification checklist and identify those checks as pending.

Never claim that a GUI test passed merely because compilation succeeded.

## BUG AND FIX DOCUMENTATION

Record significant confirmed development bugs and regressions using the existing project documentation conventions.

If applicable documentation does not exist, create docs/MILESTONE_1_BUG_LOG.md.

Include:

- Bug identifier.
- Affected feature.
- Expected behavior.
- Actual behavior.
- Reproduction steps.
- Root cause.
- Actual fix.
- Verification evidence.
- Remaining limitations.

Do not fabricate bug reports, root causes, MantisBT ticket numbers, commit hashes, or test results.

# FINAL AUTONOMOUS REVIEW

After implementing all milestones, conduct a final independent code-review pass using the integration-review skill.

Inspect:

- Player-state consistency.
- Queue correctness.
- Court assignment correctness.
- Temporary match return behavior and separation from court autofill.
- Undo transaction correctness.
- Match history integrity.
- JavaFX and core separation.
- Existing functionality regressions.
- Unnecessary complexity.
- Potential runtime crashes.
- Unused or misleading UI controls.
- Test completeness.

Fix confirmed issues within the approved scope and repeat the verification suite.

# DEFINITION OF DONE

The milestone is complete only when:

1. The application compiles successfully.
2. All required automated tests pass.
3. Every implemented feature satisfies its acceptance criteria.
4. Manual arrangements are respected.
5. The 20-rotation simulation passes without lost or duplicated players.
6. The temporary match return is functional and all deferred modes are clearly labeled Coming Soon.
7. Viewing Mode uses the same session state.
8. Undo restores valid previous states.
9. Match history accurately reflects completed matches.
10. Existing visual design and scrolling remain intact.
11. All incomplete or manually unverified requirements are explicitly documented.

Do not declare the entire milestone complete if required acceptance checks remain unverified.

# STOPPING CONDITIONS

Continue independently through the development milestones while progress is possible.

Stop only when:

- The completion criteria are satisfied.
- A permission or environment restriction prevents further work.
- The available execution or usage budget is exhausted.
- Continuing requires a substantial product decision not covered by this specification.
- Existing teammate changes make safe implementation impossible without coordination.

If one feature is blocked but other independent work can continue safely, document the blocker and proceed with that independent work.

Do not work indefinitely after satisfying the objective.

# FINAL DELIVERABLES

Provide:

1. Milestone completion checklist.
2. Exact modified and created files.
3. Architecture and API changes.
4. Automatic court-filling rules, temporary match return, and deferred modes.
5. Actual test counts and results.
6. Confirmed bugs and fixes.
7. Remaining issues and limitations.
8. Manual GUI verification checklist.
9. UI, Core, and QA developer handoff reports.
10. Suggested Git commit messages.
11. Recommended next development milestone.

Begin implementation immediately after verifying the branch, existing instructions, scope, and baseline project state.

Continue through the entire milestone without waiting for routine approval between individual implementation tasks.






# TEAM RESPONSIBILITY AND DEVELOPMENT ERROR TRACKING AMENDMENT

This assignment belongs primarily to Role 2 — Core Developer and Integration Coordinator, with authorized UI integration for Milestone 1.

## Testing Responsibilities

Role 3 — QA and Documentation Engineer owns the formal unit-testing infrastructure, JUnit test suite, GitHub Actions configuration, official bug documentation, and MantisBT integration.

- Do not independently configure JUnit or modify the formal QA test suite without coordination.
- Run all existing applicable tests.
- Compile and verify implemented functionality.
- Perform development smoke tests and invariant checks.
- Investigate and fix all confirmed implementation errors.
- Provide detailed suggested unit-test cases and expected results for the QA engineer.
- Do not claim that unexecuted unit tests have passed.

This amendment supersedes any conflicting testing responsibilities in the original milestone prompt. Formal QA acceptance remains required before final integration.

## Continuous Error Recording

Create and continuously maintain:

`docs/development/MILESTONE_1_ERROR_LOG.md`

Record significant compilation errors, runtime errors, logical bugs, regressions, failed verification checks, and their fixes as they occur.

For every distinct incident, record:

- Unique development incident ID
- Date and affected milestone
- Error category and actual error message
- Expected and actual behavior
- Steps to reproduce
- Affected classes and methods
- Root cause, if established
- Fix applied
- Verification performed and actual results
- Suggested regression test
- Remaining risks
- Status: unresolved, fixed by developer, or awaiting QA verification

Record errors before fixing them whenever possible. Consolidate repeated occurrences of the same underlying issue.

Do not fabricate errors, fixes, test results, or MantisBT ticket numbers. Exclude credentials, secrets, and unrelated personal information.

## QA Handoff

At the end of the autonomous assignment, produce:

1. Summary of implemented features.
2. Complete development error and fix log.
3. List of modified files and public methods.
4. Actual compilation and verification results.
5. Suggested JUnit test cases for each implemented feature.
6. Regression tests needed for each confirmed bug.
7. Unresolved bugs and limitations.
8. Instructions for reproducing and independently verifying the fixes.

The QA engineer will convert these development records into formal bug reports and MantisBT tickets, write independent unit tests, and verify the completed implementation.

Continue autonomous development between milestones without waiting for QA unless a dependency genuinely prevents further progress.

# MILESTONE 1 SCOPE CORRECTION

Milestone 1 covers the authoritative player, queue, and court state, automatic filling, manual holds and paddle moves, player options, match start and completion with optional scores, Viewing Mode, the stacking mode preview, undo, history, and development validation and documentation. M1.6 defines the temporary match return and defers all seven algorithms. This scope supersedes any earlier algorithm-specific assignment or acceptance criteria. The team responsibility and development error tracking amendment still applies.
