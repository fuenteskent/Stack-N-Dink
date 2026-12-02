# M7 Fixed Partners handoff

Core development, `feature/scheduled-algorithms` from `1280e79`. `DoublesTeam` identifies an unordered pair of player UUIDs. `TeamPicker` creates and selects disjoint teams and requires explicit exclusion of unselected players. `ScheduleDialog` shows fixtures, cycle numbers, resting teams, checkpoints, and each team's completed and upcoming games.

Fixed Partners uses the same round barrier and immutable proposal model as Rotating Partners. Each cycle exhausts the unordered team matchups before a rematch. Play and rest streaks continue across cycle boundaries and at round-boundary replans. With a changed roster, the current unfinished cycle uses the completed edges among the new selected teams and reevaluates which edges remain.

QA cases include four teams with one and two complete cycles, five teams with byes, six teams with two courts reaching 3–4 games at ten and five games at fifteen, and the six-team one-court impossibility. Verify that roster exclusion is explicit, a result cannot change future pairings, an incomplete round prevents replanning, and Undo restores the previous proposal and recorded results. See [measured results](M7_PROGRESS.md).

Suggested commit `feat(core): generate fixed-team round-robin schedules`.
