# M5 Rotating Partners handoff

## Automatic fairness, 2026-12-02

Role 2 developed and integrated the change on clean branch `fix/scheduled-mode-fairness` at baseline `b8442d6`. Role 3 owns the independent checks, formal JUnit, CI, MantisBT, and QA documentation. [M5 measurements](M5_PROGRESS.md) · [M7 measurements](M7_PROGRESS.md).

### Contract and search limits

- The organizer selects participants, courts and matches or rounds. Match requests display automatic equality targets immediately. Round requests use the number of fixtures generated. Preview shows target and planned ranges, checkpoint outcomes, and final and peak spreads. The live view counts actual results, distinguishes an in-progress round from its boundary, and never treats a different finish order as rejection.
- `SchedulePlan.Request` has a constructor without a checkpoint map. Existing core callers can still supply hard, segment-relative round targets using the original constructor. `ScheduleRules.Report` adds immutable lists for every planned match and round end, and the largest possible temporary spread during simultaneous rounds. Reported match and round numbers include the completed prefix. `ScheduleFairness` exposes automatic target and participation calculations. Session approval, replan, round barrier and Undo entry points retain their existing signatures.
- The existing off-thread search still observes its 700,000-node and four-second interactive limits and honors cancellation. It compares complete plans by total equality-target deviation, largest planned spread and total deviation across match prefixes. Fixture ordering within a round is heuristic. The search can return a validated plan with missed targets and does not establish a global optimum. On a change in eligibility, past counts of retained entrants set the starting levels for later appearance targets. Read the [M5 specification](../algorithms/M5_ROTATING_PARTNERS.md) and [M7 specification](../algorithms/M7_FIXED_PARTNERS.md) for the formulas and examples.

### Reproduce and verify as QA

1. On Java 21, run Maven `clean compile`, `clean test`, and `clean verify`. The development environment used `-o -B "-Dmaven.repo.local=$PWD/.cache/maven"`. Use `java -Xmx256m --class-path target/classes scripts/ScheduledAlgorithmsSmoke.java` for the independent development scenarios. See the [JavaFX module-path commands](SCHEDULED_ALGORITHMS_PROGRESS.md#reproduction) for the real-stage smoke using synthetic controls.
2. Generate M5 for ten players, one court and 20 matches. Verify equality at 5, 10, 15 and 20 matches, a spread at most one between checkpoints and no repeated partnership. Generate eight players on two courts for two rounds. Finish the second court first, inspect the temporary 0–1 range, finish the first court, inspect the boundary range of 1–1 and undo.
3. Generate M7 for nine teams, two courts and 36 matches. Check equality at matches 9, 18, 27 and 36 and all 36 unique opponents in the first cycle. In a longer four-team schedule, check match order at a cycle boundary and that both players receive their team's count.
4. Check one-court infeasibility, a limited search that returns no plan, and a full-length proposal that has a reported missed equality target. Replan at a completed-round boundary with and without a participant replacement. Check cumulative counts, history, exact Undo, and no prior appearances for a newcomer. Exercise cancellation and window input while generation is pending.
5. The current formal suite contains no assertion that requires manual M5 or M7 checkpoints. Role 3 should correct the fixed FIFO return assertions in `OpenPlaySessionTest.java:715` and `:553`. For the six-player case, verify P5 and P6 keep priority and the court's remaining slots plus the waiting queue contain one permutation of P1–P4. For the scoreless completion case, verify all four original court players return and use the intended player's actual current slot for the later move. Keep cancellation, optional score and historical-name assertions. The legacy `Milestone1Smoke.java:135` has the same order assumption. See the [FIFO contract](../algorithms/M2_FIFO.md) and [previous QA guidance](M6_HANDOFF.md).

### Observed verification

| Check | Result |
| --- | --- |
| Maven `clean compile` | Passed with Java 21. |
| Maven `clean test` and `clean verify` | Each ran 28 tests. Both reported two failures, zero errors and zero skipped. Both failing FIFO methods also failed in an isolated rerun against baseline `b8442d6`. Verify stopped in Surefire. |
| Scheduled and live developer smoke | Passed M5 and M7 fairness, validation, infeasibility, search exhaustion, replan, asynchronous completion and Undo. M8 and the FIFO, WWLL and Winner Stays regression exercises passed. The legacy M1 smoke failed at line 135 on both versions. |
| FIFO, WWLL and M6 focused checks | Passed `FifoShuffleCheck`, `WwllPairingSmoke`, `AdaptiveSessionCheck`, `AdaptiveManualCheck` and `AdaptiveProductionSimulation`. |
| Native JavaFX with synthetic input | `LiveAlgorithmsGuiSmoke` and `AdaptiveGuiCheck` passed. The scheduled smoke observed the busy state, kept approval disabled until generation returned, and exercised read-only target updates, preview, approval, asynchronous results and Undo. Physical pointer and keyboard input remain for independent QA. |

In the last scheduled smoke, measured generation took 0–47 ms across the 14 reference scenarios, excluding process startup. The ten-player M5 and nine-team M7 examples took 1 ms and 2 ms respectively. This is a local measurement for those inputs. Search time for other cases remains bounded by the interactive limits.

### Exact file inventory and suggested commits

| Area | Files |
| --- | --- |
| Core | `src/main/java/com/stackanddink/core/ScheduleFairness.java` (new), `SchedulePlan.java`, `ScheduleRules.java`, `ScheduleSearch.java` |
| Desktop | `src/main/java/com/stackanddink/desktop/ScheduleDialog.java` |
| Development verification | `scripts/ScheduledAlgorithmsSmoke.java`, `scripts/LiveAlgorithmsGuiSmoke.java` |
| Specifications | `docs/algorithms/M5_ROTATING_PARTNERS.md`, `docs/algorithms/M7_FIXED_PARTNERS.md` |
| Development records | `docs/development/M5_ERROR_LOG.md`, `M5_PROGRESS.md`, `M5_HANDOFF.md`, `M7_ERROR_LOG.md`, `M7_PROGRESS.md`, `M7_HANDOFF.md` |

Suggested commits `feat(schedule): optimize automatic M5 and M7 participation targets` and `docs(schedule): record fairness verification and QA handoff`. Keep the developer scenarios in the implementation commit.

## Initial implementation handoff

Core development, `feature/scheduled-algorithms` from `1280e79`. `SchedulePlan`, `ScheduleSearch` and `ScheduleRules` define and validate proposals. `OpenPlaySession` owns approval, round dispatch and results. `ScheduleDialog` handles selection, checkpoint input, cancellable generation, preview and progress through the existing JavaFX controller.

Select any active players and eligible courts and request rounds or matches. The preview shows both numbers, unused selected courts, planned games at checkpoints, and maximum play and rest streaks. Explicit targets are hard constraints. The solver attempts dynamic ideal ranges before falling back to a validated plan with disclosed deviations. Approval releases existing unstarted lineups and preserves court holds. Each court uses Start Game and End Game. A different winner never changes a future fixture.

Replan at a round boundary. A newcomer must be explicitly included. Exclude a departing player from the replan before removal. Completed partnerships and continuing entrants’ play or rest streaks carry forward. Checkpoint counts in a replan refer to the remaining segment. Undo restores the exact previous plan, current lineups and history.

QA cases include the 10-player 20-match example, six versus eight players with two available courts, four-player impossibility, cancel during generation, replan and Undo after one round, and reverse completion order across two courts. See [measured results](M5_PROGRESS.md).

Suggested commit `feat(core): generate unique-partner schedules with fairness constraints`.
