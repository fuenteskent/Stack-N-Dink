# Scheduled algorithms development ledger

The initial working tree was clean on `feature/scheduled-algorithms` at `1280e795c52f4f68dbe8d5d2da5ab6277115ffbb`. This baseline includes merged live scheduling and the QA-owned `OpenPlaySessionTest`. Baseline clean compile and clean verify succeeded. The offline cache initially lacked Surefire 3.5.2. An approved dependency download into the workspace cache enabled baseline verification with eight tests, zero failures, zero errors and zero skipped. The implementation is local to this working tree.

| Milestone | Status |
| --- | --- |
| M5 Rotating Partners | Full pre-generated schedule, unique partners, two-round play/rest limits, checkpoint reporting and a round-boundary replan. [Progress](M5_PROGRESS.md) · [Incidents](M5_ERROR_LOG.md) · [Handoff](M5_HANDOFF.md) |
| M7 Fixed Partners | Disjoint fixed teams, full opponent cycles, odd-team byes, team summaries and replanning. [Progress](M7_PROGRESS.md) · [Incidents](M7_ERROR_LOG.md) · [Handoff](M7_HANDOFF.md) |
| M8 Tournament | Manual or random single-elimination draws, byes, asynchronous court dispatch and a champion. [Progress](M8_PROGRESS.md) · [Incidents](M8_ERROR_LOG.md) · [Handoff](M8_HANDOFF.md) |
| Integration | Developer verification passed. Physical input and independent QA remain open. |

## Implementation and feasibility

- `ScheduleSearch` searches for the requested number of matches or rounds. For a round request it tries more matches first within the selected court capacity. It selects participants using games played and streak urgency, checks upcoming custom targets, then backtracks over permitted pairings. Rotating Partners consumes teammate edges and Fixed Partners consumes opponent edges within each cycle. In a replan, completed partners, relevant opponent edges, and continuing play/rest streaks carry forward. An independent `ScheduleRules.validate` walks the fixtures at preview and approval. Replan checkpoint counts cover the remaining segment.
- The interactive search has a 700,000-node and four-second budget per request, with cancellation from the setup dialog. Requests over 64 entrants or 120 rounds can reach the search limits. Exhaustion reports unknown feasibility. The solver first requests dynamic ideal checkpoint ranges and can report a valid plan with measured deviations if the ideal pass produces no plan. Explicit checkpoint targets and all uniqueness, eligibility and streak constraints remain hard. A shorter candidate requires separate generation and approval.
- The six-fixed-team, one-court example is infeasible from round four onward. Every three-round window must include all six teams to satisfy the rest limit. Two adjacent windows force the matchup three rounds later to repeat before a full opponent cycle. Two courts allow the ten- and fifteen-match examples to meet their checkpoint ranges. See [M7 incident details](M7_ERROR_LOG.md).
- `TournamentBracket` stores each team's opening position and a stable fixture ID per bracket node. The session resolves later positions from feeder winners. Matching a bye resolves a node without a played result. The organizer may assign an eligible ready matchup to another free court or swap two unstarted assignments. After the final, the application displays the champion and stops tournament dispatch.
- Existing `Snapshot`, `Match`, and movement signatures remain. `StackingMode.isScheduled`, `isRoundSchedule`, and `isAvailable` distinguish the new choices while `isLive` keeps its original meaning. New session commands include `approveSchedule`, `scheduleHistoryForReplan`, `approveTournament`, `assignTournamentGame` and `endScheduledPlay`. Read-only progress and fixture identifiers let JavaFX render the authoritative state. Approval is revision-checked and uses the existing transactional Undo frame. The state validator checks player conservation and scheduled assignment identity after each command.
- Selecting a scheduled mode preserves existing unstarted assignments until explicit approval. Ordinary autofill is disabled in the scheduled modes. Approval releases unstarted lineups and preserves court holds. Switching out of an active event requires finishing it or ending it explicitly. Entering a scheduled mode with a playing live match requires finishing or canceling the match first. A WWLL buffer is released to the ordinary queue in winners-then-losers order when switching. Fill Courts lets the organizer resume normal assignment after selecting a live mode.

## Reproduction

Use Java 21. On Windows the workspace dependency cache is `.cache/maven`. The JavaFX module path is the semicolon-delimited list of the JavaFX Controls, Graphics and Base 21.0.13 Windows JARs.

```powershell
mvn -o "-Dmaven.repo.local=$PWD/.cache/maven" clean compile
mvn -o "-Dmaven.repo.local=$PWD/.cache/maven" clean test
mvn -o "-Dmaven.repo.local=$PWD/.cache/maven" clean verify
java -Xmx256m --class-path target/classes scripts/ScheduledAlgorithmsSmoke.java
java -Xmx256m --class-path target/classes scripts/LiveAlgorithmsSmoke.java
javac --class-path target/classes -d target/development scripts/WwllPairingSmoke.java
java --class-path 'target/classes;target/development' com.stackanddink.core.WwllPairingSmoke
javac -encoding UTF-8 --module-path $Fx --add-modules javafx.controls --class-path target/classes -d target/gui-development scripts/LiveAlgorithmsGuiSmoke.java
java -Xmx512m "-Duser.home=$PWD/.cache" --module-path $Fx --add-modules javafx.controls --class-path 'target/classes;target/gui-development' LiveAlgorithmsGuiSmoke
```

For a physical smoke, launch with `mvn javafx:run` or run `com.stackanddink.desktop.StackAndDinkApp` as the Java entry point with the same class and module paths. Development launched the actual application as a Windows window. Computer Use found it, then twice returned `Computer Use app approval timed out` while acquiring access. The JavaFX developer script uses built controls and dialogs through synthetic events. Physical input and visual responsiveness are still independent QA checks.

## Build, simulation and integration evidence

| Check | Actual result |
| --- | --- |
| Maven clean compile, clean test and clean verify | All exited zero using the offline workspace cache. Sixteen production files compiled. Test and verify each ran eight tests with zero failures, errors or skipped. Verify built `target/stack-n-dink-0.1.0-SNAPSHOT.jar`. |
| Rotating Partners | Eight measured generated requests passed. For ten players on one court, counts at 5, 10, 15 and 20 matches were exactly 2, 4, 6 and 8 per player. Multi-court, constraint-conflict, node exhaustion, cancellation and roster-changing replan checks passed. |
| Fixed Partners | Five measured generated requests passed. The four-team two-cycle plan recorded all twelve fixtures without an early repeat. The six-team two-court plans reached 3–4 games per team at ten matches and five per team at fifteen. Odd-team byes and a team-changing replan passed. |
| Tournament | Eight completed simulations covered manual and seeded random draws for 2, 3, 5 and 8 teams. Each draw recorded exactly 1, 2, 4 or 7 results respectively, with bye counts of 0, 1, 3 or 0. Peak concurrent courts were 1, 1, 2 and 3. Bracket and court state restored exactly on final Undo. |
| Cross-mode protections | The development smoke passed live-playing and scheduled-event switch guards, WWLL buffer release and Undo, held-court rejection, protected fixture movement and return to live fill. Core conservation checks ran during completed games. |
| Live-mode regressions | The core script passed 60 FIFO, 7,200 WWLL and 180 Winner Stays rotations. All 729 WWLL partnership-history cases and 399 scripted tie selections passed. |
| JavaFX controls with synthetic input | Startup, mode menu, scheduled player and court selection, infeasible and shorter proposals, preview and approval, explicit team exclusion, manual and randomized bracket preview, round progress, results, optional scores, Viewing Mode, History and Undo passed. Horizontal and vertical scroll values and overflow were checked at 820 by 690. The same run passed 225 WWLL finishes across organizer, Viewing and alternating mode. |

The read-only audit compared local `main` and the feature branch baseline at `1280e79` with the working tree. M1 commit `f694c11` and M2–M4 commit `dd0dbb1` are in the branch ancestry. Core has no JavaFX imports. The POM, formal test suite, CI, stylesheet and prior milestone documents had no working-tree changes. The desktop smoke now expects these three scheduled choices and exactly one Coming Soon choice. The formal QA suite still covers the baseline session API. The standalone scripts provide the new-mode evidence.

## Manual QA checklist

1. At the default and minimum window sizes, use the mode picker. Check six supported choices and Skill-Based Matchmaking shown as Coming Soon. With multiple courts and at least eight players, scroll both panes by wheel or trackpad, including when dragging and resizing.
2. In Rotating Partners, register eight players and add a second court. Select all eight and both courts, choose two rounds, generate and inspect four games plus player checkpoint counts. Approve. Start both courts, finish them in reverse order, and confirm the next round appears only after the second result. Try a score, a scoreless result, Viewing Mode, and Undo with History open.
3. Generate three rounds for four players. Confirm infeasibility and generate the two-round alternative. Check that generation and viewing leave the session unchanged until approval. Try a longer request and cancel the dialog while generation is pending.
4. Replan after a complete round. Add a newcomer, exclude a departing player or team, and request a replacement suffix. Verify previous history, completed fixtures, and the scheduled checkpoint counts. Approve, remove the departing player, and use Undo to restore the prior plan. Replanning is blocked once any fixture of the current round has finished until the round ends.
5. In Fixed Partners, create four teams using the two selectors. Confirm that a roster member outside the selected teams requires explicit exclusion. Generate a six-match cycle and a two-cycle plan. Compare resting teams, cycle boundaries and team summaries. Try five teams and observe byes. Repeat the six-team example on one and two courts.
6. In Tournament, create three or five teams and manually pick first-round slots, including a bye. Reject a repeated team or a double bye. Preview a randomized draw, then make and approve a manual draw. Inspect the feeder paths, reassign ready fixtures and finish two independent games out of order. Verify eliminated teams stay out, the final shows a champion, and Undo restores the exact final assignment.
7. Try moving a scheduled player or removing a reserved court. Verify the assignment stays intact. End the event explicitly and check that completed games remain in History. Switch from WWLL with pending players and verify that none disappear. Repeat FIFO, WWLL and Winner Stays spot checks.

Role 3 owns JUnit, independent device and acceptance tests, CI and MantisBT. Suggested coverage includes stale proposal revisions, duplicate pairs and fixtures, checkpoint infeasibility versus search exhaustion, a cycle closing within a multi-court round, protected tournament feeders, and exact Undo after an asynchronous finish. The core developer should review the scheduling bounds and state contracts. The UI owner should cover the physical input and visual checks above. Restart persistence remains outside this milestone.

## Exact file inventory

Modified files

- `src/main/java/com/stackanddink/core/OpenPlaySession.java`
- `src/main/java/com/stackanddink/core/StackingMode.java`
- `src/main/java/com/stackanddink/desktop/StackAndDinkApp.java`
- `scripts/LiveAlgorithmsGuiSmoke.java`

Created files

- `src/main/java/com/stackanddink/core/DoublesTeam.java`
- `src/main/java/com/stackanddink/core/SchedulePlan.java`
- `src/main/java/com/stackanddink/core/ScheduleRules.java`
- `src/main/java/com/stackanddink/core/ScheduleSearch.java`
- `src/main/java/com/stackanddink/core/TournamentBracket.java`
- `src/main/java/com/stackanddink/desktop/ScheduleDialog.java`
- `src/main/java/com/stackanddink/desktop/TeamPicker.java`
- `src/main/java/com/stackanddink/desktop/TournamentDialog.java`
- `scripts/ScheduledAlgorithmsSmoke.java`
- `docs/development/M5_PROGRESS.md`
- `docs/development/M5_ERROR_LOG.md`
- `docs/development/M5_HANDOFF.md`
- `docs/development/M7_PROGRESS.md`
- `docs/development/M7_ERROR_LOG.md`
- `docs/development/M7_HANDOFF.md`
- `docs/development/M8_PROGRESS.md`
- `docs/development/M8_ERROR_LOG.md`
- `docs/development/M8_HANDOFF.md`
- `docs/development/SCHEDULED_ALGORITHMS_PROGRESS.md`

Suggested commits

- M5 `feat(core): generate unique-partner schedules with fairness constraints`
- M7 `feat(core): generate fixed-team round-robin schedules`
- M8 `feat(core): implement single-elimination tournament brackets`
