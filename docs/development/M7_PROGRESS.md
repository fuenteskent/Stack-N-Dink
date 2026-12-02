# M7 Fixed Partners progress

All eight existing JUnit tests passed. The standalone development check independently verified matchup uniqueness, cycle rollover, unchanged teams, round conflicts, streaks, runtime results, replanning and Undo. Six teams with two courts achieved 3–4 games each after 10 matches and five each after 15. The corresponding one-court requests were proven infeasible.

| Teams | Matches | Rounds | Maximum play/rest | Final distribution |
| --- | --- | --- | --- | --- |
| 4 | 6 | 4 | 2/1 | 3 each |
| 4 | 12 | 9 | 2/2 | 6 each over two cycles |
| 5 | 10 | 6 | 2/1 | 4 each, with byes |
| 6 | 10 | 5 | 2/1 | 3–4 each |
| 6 | 15 | 8 | 2/2 | 5 each |

All plans in the table used two eligible courts. The JavaFX smoke used synthetic events to form four teams, require explicit guest exclusion, generate and approve a schedule, inspect cycle and team summaries, and finish the games. Physical verification remains open after the Computer Use approval timeout.
