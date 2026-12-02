# Milestone 1 development and QA handoff

Development branch `feature/milestone-1-functional-system`, based on `9a55892`. The [corrected requirements](MILESTONE_1_REQUIREMENTS.md) defer full stacking algorithms and reserve formal JUnit, CI, and MantisBT for QA.

## Acceptance checklist

| Milestone | Delivered behavior | Development evidence |
| --- | --- | --- |
| M1.1 | Registered roster and ordered wait queue. Four fixed slots per court, stable player UUIDs, and immutable views. | The standalone check compared the roster with unique player locations and verified snapshot isolation. |
| M1.2 | Fill in court-number order. Fill an empty court with at least four waiting players and eligible partial courts from the queue head. Keep a manually vacated ready court paused until resume or match completion. | Standalone partial fill, hold, resume, and undo checks. The native desktop drag displayed the paused court and left its vacated slot open. |
| M1.3 | Queue insert, reorder, and swap. Assign, return, and swap across position types. Stale and active-match moves are guarded. | Native Windows verified court-to-queue, queue-to-court, same-court, cross-court, waiting-to-occupied-court, and waiting-pair swaps, front-gap insertion, and edge scrolling on both axes. |
| M1.4 | Double-click waiting-paddle options with rename, confirmed removal, and cancel. Undo restores the previous UUID, name, and queue position. | Core rename, removal, validation, and undo passed. Native double-click opened the options menu. A native waiting-pair swap did not open it. |
| M1.5 | Ready and playing states, fixed teams, start, optional-score finish, and confirmed cancellation. | Core checked score agreement, scoreless finish, duplicate completion rejection, and cancel undo. Desktop smoke started, finished, and canceled a game. |
| M1.6 | Seven Coming Soon options. One temporary slot-order match return followed by autofill. | Core checked every preview's label and state preservation, including a choice change during an active match. GUI driver checked all seven labels. |
| M1.7 | Viewing Mode renders the same session, hides the queue and player-management controls, and offers Start Game and End Game. | GUI driver entered viewing, completed a game, and returned to the same queue and court. |
| M1.8 | Bounded last-action undo groups a command with its automatic assignments. | Core checked registration with partial autofill, rename, removal, adding and removing courts, swapping, autofill resumption, cancellation, and match completion. GUI smoke verified that Undo updated an open history window. |
| M1.9 | A separate nonmodal history window lists completed games with IDs, court, teams, result, time, optional score, and preview selection. | Core verified old names survive rename and removal and undo removes the correct result. GUI driver verified the winner row and history refresh. |
| M1.10 | Build, development verification, errors, and independent QA cases. | See verification and remaining checks below. |

## Operating rules and integration

Registration appends to the queue and can trigger autofill. When a game ends, the temporary return step moves all four players to the queue tail in original slot order. A separate autofill step assigns from the queue head. Later results cannot displace assigned players. Preview choices are recorded at match start and never change the result order. The first development pass contained working provisional FIFO and winner-priority rules. Their mode-specific behavior was removed from execution after the scope correction. Shared manual movement, queue operations, match metadata, return, and autofill are retained.

The position contract uses zero-based slot and queue indices. A drop on a paddle exchanges occupied positions. A drop in a queue gap inserts before the following paddle or appends at the tail. Queue gaps are indexed in the displayed queue before a move. The core checks the captured revision and exact source before changing locations. On a playing court, confirm Cancel Game before changing the lineup.

Undo keeps up to 32 organizer actions. Starting and finishing a game, toggling a preview choice, and resuming autofill are undoable. A completed-game undo restores the playing lineup, queue, court pause flags, and previous history. Court identifiers remain monotonic across undo. Match participants are immutable snapshots, so names in completed history stay as recorded at start. Player statistics can be derived from stored results by UUID.

### UI Developer

- `StackAndDinkApp` consumes one `OpenPlaySession.Snapshot` per refresh and owns only view state, JavaFX dialogs, and drag state. Preserve the mapping of slots 0–1 to Team A and slots 2–3 to Team B.
- Test input capture and scrolling at the supported window size and during native drag. Keep the Coming Soon labels until each mode has approved requirements and implementation.

### Core Developer / Integration Coordinator

- Existing public methods remain available. `getPlayers()` returns the roster and `getCourts()` returns the court identities. `snapshot()` returns the waiting queue and court views. `withInitialCourt()` creates startup Court 1 without creating an undo action.
- Player and court commands include `renameWaitingPlayer`, `removeWaitingPlayer`, `resumeAutofill`, `movePlayer`, and `insertIntoQueue`. Existing `removeCourt` returns false for occupied or unknown courts.
- Match and session commands include `setStackingMode`, `startMatch`, `cancelMatch`, `completeMatch`, `getMatchHistory`, and `undo`. Match completion and cancellation require the current match ID. The `Match` result and team records carry historical player snapshots. `StackingMode` identifies preview choices.
- Future scheduling work should replace the isolated temporary `returnPlayers` decision once the owner approves an algorithm. Keep court filling independently testable.

### QA / Documentation Engineer

Use Java 21 and Maven. Run `mvn clean compile`, `mvn clean test`, and `mvn clean verify`. Run the standalone development check separately with `java --class-path target/classes scripts/Milestone1Smoke.java`. Launch the application with `mvn javafx:run`. Maven needs a populated dependency cache or approved network access for an initial setup. On the development host an approved temporary cache resolved a missing default JAR plugin. See [the incident log](development/MILESTONE_1_ERROR_LOG.md) for cache and verification details.

Suggested JUnit cases and expected results:

| Area | Cases |
| --- | --- |
| Identity and snapshots | Null and blank names fail unchanged. Equal names get distinct UUIDs. Earlier snapshots stay immutable after rename, relocation, and undo. |
| Autofill | Reject assigning fewer than four to an empty court. Fill ascending courts with 8+ waiting players. Fill only the empty slots of an eligible partial court. Manually vacate a ready slot and verify the hold across late registration, court creation, and another court's result. Resume explicitly and undo it. |
| Movement | Cover first, middle, and last queue gaps, queue swaps, queuing a court player, empty-slot moves within and between courts, swaps across all position pairs, stale revisions, false source UUIDs, invalid indexes, and attempts to move from or into a playing court. Rejections preserve the entire snapshot and history. |
| Options and courts | Rename by UUID with unchanged order and historical names. Remove only waiting players, then restore the UUID on undo. Remove an empty court, reject occupied and unknown courts, and check monotonic numbers after undo. |
| Results and preview | Team order is independent of the winning team. Check no score, valid score, a score with the wrong winner, repeated finish, cancel, and two courts finishing in reverse order. Switch through all previews during a game. The old match preserves its recorded preview and every choice uses the same temporary return. |
| Undo and history | Undo every command, including add-player/autofill and finish/return/autofill as single transactions. Verify empty undo, bounded history, a stale drag after undo, chronological results, and unchanged match names and IDs after later roster changes. |
| Simulation | Complete at least 20 games over multiple courts. Vary arrivals and finish order. Check uniqueness and player conservation after each action. |

Use the [development error log](development/MILESTONE_1_ERROR_LOG.md) for the reproduction and regression check associated with each confirmed incident. The formal test suite, CI, MantisBT, and official QA acceptance remain with QA.

## GUI verification checklist

Use this checklist for independent QA. Long stationary edge scrolling, touch or double-tap behavior, and full native rename, removal, and scored-result dialog flows remain pending device QA. Core verification covered their state transitions.

- Verify startup, panel scrolling, window resizing, and the cream, sage, and terracotta theme. With several courts and a queue longer than the visible row, check both scroll bars.
- In a ready court, drag a paddle into the waiting queue. Confirm the ready status changes, the queue gains exactly one, and Resume Autofill appears. Register a late player, click Resume Autofill, and verify the next eligible player fills only the vacancy.
- Drop one waiting paddle on another, then between paddles, at the front, and at the tail. Swap within a court, across courts, and between the queue and an occupied court slot. Drag to an empty slot and back. While playing, verify blocked paddle moves and use confirmed cancellation to unlock the court.
- Check edge scrolling by holding a paddle within the bottom court viewport edge until another court appears. Reposition the pointer over a visible slot and drop. Repeat at a horizontal queue edge to reach an offscreen gap. Confirm that skipping an invalid drop leaves the source, queue, and locations intact.
- Double-click or double-tap a waiting paddle. Verify rename, cancellation, and confirmed removal with Undo. Drag a waiting paddle and verify the options dialog stays closed. Double-tap needs a touch-capable device.
- With two playing courts, finish one with a valid score and one without. Try submitting an incomplete or contradictory score. Test viewing mode and its exit with matches active. Verify open history, undo results, and check the optional score and preview labels.

## Final development verification

- Java 21 compiled all seven main Java sources during each clean Maven phase. `clean compile`, `clean test`, and `clean verify` exited 0 on the final source. Surefire reported no tests to run, so the formal test count is zero. Verify produced `target/stack-n-dink-0.1.0-SNAPSHOT.jar`.
- The plain-Java development check passed five focused scenarios and 48 completed games over three courts per run with varied arrivals. Player UUIDs remained accounted for and unique across the queue and slots. Both simulated preview selections used the same return behavior.
- The Windows smoke driver verified startup and the seven Coming Soon options, registration, ready and playing status, Viewing Mode, scoreless completion, History, Undo, and cancellation. Native mouse checks verified both edge-entry scroll directions, player options and the placements listed in M1.3. The panning fix was confirmed with a cross-court swap that retained the organizer's scroll position apart from the expected edge step.
- The final read-only integration review compared the worktree against local `main` at `9a55892`, inspected the branch state, traced the JavaFX commands to the core, and checked the public API, temporary return, immutable snapshots, undo and history paths, and Maven scope. The core has no JavaFX imports and the application still builds with the existing POM. Formal QA acceptance and the device checks above remain open.

## Files and delivery

Modified existing application files are `src/main/java/com/stackanddink/core/OpenPlaySession.java`, `src/main/java/com/stackanddink/desktop/StackAndDinkApp.java`, `src/main/java/com/stackanddink/desktop/PaddleView.java`, and `src/main/resources/com/stackanddink/desktop/app.css`. Modified the supplied `docs/MILESTONE_1_REQUIREMENTS.md`.

Created `src/main/java/com/stackanddink/core/Match.java`, `src/main/java/com/stackanddink/core/StackingMode.java`, `scripts/Milestone1Smoke.java`, `docs/MILESTONE_1_PROGRESS.md`, `docs/MILESTONE_1_HANDOFF.md`, and `docs/development/MILESTONE_1_ERROR_LOG.md`. Maven configuration and formal QA infrastructure were preserved.

Suggested commits are `feat: implement milestone 1 open-play session and court mechanics` and `docs: record milestone 1 verification and QA handoff`. Obtain the project owner's requirements for the first stacking algorithm before the next scheduling milestone. Restart persistence is still pending, including completed-game history.
# Core usability follow-up

Role 2 developed this refinement on `fix/core-system-usability` from clean baseline `f59cad2`. The [requirements amendment](MILESTONE_1_REQUIREMENTS.md#core-usability-amendment-december-2-2026) governs lifecycle changes. Role 3 owns the formal suite and QA records.

- Full eligible courts now have active match IDs and timestamps immediately. `readyMatch` exposes the active match and the compatibility method `startMatch` returns that same match. Live mode selection affects new activations. A match already active at selection retains the mode captured then. A lineup change invalidates the old result ID. Match completion uses the verified lineup and existing algorithm rotation. Actual movement, activation, ratings, and schedule progress are included in Undo.
- Manual fixture edits leave the arrangement visible. The existing schedule or bracket retains its fixture ID. Restoring the scheduled team composition enables Finish Game. Organizers can replan between complete rounds. Tournament advances the winner identified by the confirmed match's actual team.
- `registerPlayerLines` validates all rows, then applies a single registration. M6 ratings use a spaced hyphen separator. Enter an omitted or NR estimate for the existing calibration flow. `resetSession` clears state, results and Undo and opens court 1 under FIFO.

## Verification and QA changes

Baseline `mvn clean verify` ran 28 tests with 26 passing, two failures, zero errors and zero skipped. Both fixed order expectations reproduced at `OpenPlaySessionTest.java:553` and `:715`. The first full implementation run passed Maven compile. Both Maven test and verify reported 28 tests, 18 passing, ten failing, zero errors and zero skipped. The exact first failing assertions were:

| Lines | QA correction |
| --- | --- |
| 190, 225, 262, 626, 763, 830 | A full eligible court is PLAYING. Keep the original filling, hold, Undo and WWLL routing assertions. |
| 403 | Allow moves on active courts. Keep invalid source, bounds and stale revision checks. Assert both affected lineups and rejection of obsolete result IDs. |
| 546 | Dismissing the result dialog leaves the active match and history unchanged. The compatibility cancellation helper renews the identity for the same full lineup. The baseline FIFO shuffle assertion later in this method still needs its own correction. |
| 591 | Select the exercise mode before completing the lineup to test attribution. Verify that an already active match retains its captured mode across live mode changes. |
| 715 | Keep incumbent FIFO priority and assert one permutation of the finishers across court and waiting queue. |

Run `java -Xmx256m --class-path target/classes scripts/CoreUsabilitySmoke.java` and the same command with `scripts/ScheduledAlgorithmsSmoke.java` to reproduce developer evidence. Run `LiveAlgorithmsGuiSmoke core-usability` with the [existing JavaFX module path setup](development/SCHEDULED_ALGORITHMS_PROGRESS.md#reproduction) for synthetic UI verification. The native application launched and Windows reported a titled Stack-N-Dink window. The Computer Use app and window inventories did not expose it as a target. Verify physical drag, double-click, Enter, and reset confirmation independently. A full Maven verify has not passed.

## Changed files and suggested commits

- Production — `OpenPlaySession.java`, `Match.java`, `TournamentBracket.java`, `StackAndDinkApp.java`, `ScheduleDialog.java`, `TournamentDialog.java`
- Developer checks — `scripts/CoreUsabilitySmoke.java`, `scripts/ScheduledAlgorithmsSmoke.java`, `scripts/LiveAlgorithmsGuiSmoke.java`, `scripts/AdaptiveSessionCheck.java`, `scripts/AdaptiveManualCheck.java`
- Requirements and records — `docs/MILESTONE_1_REQUIREMENTS.md`, `docs/MILESTONE_1_PROGRESS.md`, `docs/MILESTONE_1_HANDOFF.md`, `docs/development/MILESTONE_1_ERROR_LOG.md`
- Algorithm specifications in `docs/algorithms` — `M2_FIFO.md`, `M3_WWLL.md`, `M4_WINNER_STAYS.md`, `M5_ROTATING_PARTNERS.md`, `M6_ADAPTIVE_SKILL.md`, `M7_FIXED_PARTNERS.md`, `M8_TOURNAMENT.md`

Suggested commits are `feat(core): activate courts and reconcile organizer edits`, followed by `feat(desktop): add batch registration and session reset` and verification and documentation with the corresponding feature commits.
