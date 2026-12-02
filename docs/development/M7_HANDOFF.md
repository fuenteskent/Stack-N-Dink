# M7 Fixed Partners handoff

## Automatic fairness, 2026-12-02

On `fix/scheduled-mode-fairness` at `b8442d6`, M7 uses automatic team participation targets without manual input. The two-court nine-team case reached all equality targets and completed the first cycle of 36 unique opposing pairs. Fixed membership, the round barrier, byes, the two-round streak limits, and opponent-cycle constraints still apply. Replanning carries stable team counts and preserves completed opponent history. A newly formed team starts with zero games together.

Role 3 should independently reproduce the nine-team case, check multi-court finishes and Undo, verify the full first cycle with no early rematches, and check a revised roster at a completed-round boundary. See [M7 results](M7_PROGRESS.md) and [shared reproduction, API details, file inventory, and baseline QA correction](M5_HANDOFF.md).

## Initial implementation handoff

Core development, `feature/scheduled-algorithms` from `1280e79`. `DoublesTeam` identifies an unordered pair of player UUIDs. `TeamPicker` creates and selects disjoint teams and requires explicit exclusion of unselected players. `ScheduleDialog` shows fixtures, cycle numbers, resting teams, checkpoints, and each team's completed and upcoming games.

Fixed Partners uses the same round barrier and immutable proposal model as Rotating Partners. Each cycle exhausts the unordered team matchups before a rematch. Play and rest streaks continue across cycle boundaries and at round-boundary replans. With a changed roster, the current unfinished cycle uses the completed edges among the new selected teams and reevaluates which edges remain.

QA cases include four teams with one and two complete cycles, five teams with byes, six teams with two courts reaching 3–4 games at ten and five games at fifteen, and the six-team one-court impossibility. Verify that roster exclusion is explicit, a result cannot change future pairings, an incomplete round prevents replanning, and Undo restores the previous proposal and recorded results. See [measured results](M7_PROGRESS.md).

Suggested commit `feat(core): generate fixed-team round-robin schedules`.
