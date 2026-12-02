# M5 Rotating Partners handoff

Core development, `feature/scheduled-algorithms` from `1280e79`. `SchedulePlan`, `ScheduleSearch` and `ScheduleRules` define and validate proposals. `OpenPlaySession` owns approval, round dispatch and results. `ScheduleDialog` handles selection, checkpoint input, cancellable generation, preview and progress through the existing JavaFX controller.

Select any active players and eligible courts and request rounds or matches. The preview shows both numbers, unused selected courts, planned games at checkpoints, and maximum play and rest streaks. Explicit targets are hard constraints. The solver attempts dynamic ideal ranges before falling back to a validated plan with disclosed deviations. Approval releases existing unstarted lineups and preserves court holds. Each court uses Start Game and End Game. A different winner never changes a future fixture.

Replan at a round boundary. A newcomer must be explicitly included. Exclude a departing player from the replan before removal. Completed partnerships and continuing entrants’ play or rest streaks carry forward. Checkpoint counts in a replan refer to the remaining segment. Undo restores the exact previous plan, current lineups and history.

QA cases include the 10-player 20-match example, six versus eight players with two available courts, four-player impossibility, cancel during generation, replan and Undo after one round, and reverse completion order across two courts. See [measured results](M5_PROGRESS.md).

Suggested commit `feat(core): generate unique-partner schedules with fairness constraints`.
