# M7 Fixed Partners progress

## Automatic fairness, 2026-12-02

Baseline `b8442d6`, branch `fix/scheduled-mode-fairness`. The smoke reproduced each schedule with stable synthetic UUIDs and no manual checkpoints. Each row achieved the floor/ceiling distribution after every planned match and at every round boundary. It checked team membership, opponent-cycle edges, court and team use, phase rollover, and streaks.

| Teams | Courts selected | Requested matches | Generated rounds | Exact match = games each | Final range |
| --- | ---: | ---: | ---: | --- | --- |
| 3 | 1 | 3 | 3 | 3 = 2 | 2 |
| 4 | 2 | 12 | 9 | 2 = 1, 4 = 2, 6 = 3, 8 = 4, 10 = 5, 12 = 6 | 6 |
| 5 | 2 | 10 | 6 | 5 = 2, 10 = 4 | 4 |
| 6 | 2 | 15 | 9 | 3 = 1, 6 = 2, 9 = 3, 12 = 4, 15 = 5 | 5 |
| 7 | 3 | 21 | 9 | 7 = 2, 14 = 4, 21 = 6 | 6 |
| 9 | 2 | 36 | 18 | 9 = 2, 18 = 4, 27 = 6, 36 = 8 | 8 |
| 10 | 3 | 15 | 5 | 5 = 1, 10 = 2, 15 = 3 | 3 |

Nine teams scheduled all 36 opposing pairs exactly once. With the same request on the baseline, matches 9 and 27 had 1–3 and 5–7 games per team respectively. Across the fixture prefixes, maximum spread fell from 2 to 1 and the sum of deficits and excesses relative to target ranges fell from 7 to 0. The baseline and updated schedules had round-end spread at most 1. Three- and four-court trials also reached all four equality targets and a maximum planned spread of 1.

The six-team, one-court, ten- and fifteen-match requests remained proven infeasible. Two courts supported both requests. The two-cycle four-team case kept the same teams and repeated opponents only after the first six unordered matchups were complete. The roster-changing replan preserved prior result counts for stable teams and used no prior credit for a newly paired team. The smoke verified preservation of eligible opponent history, exact Undo, and the final result count.

Run `java -Xmx256m --class-path target/classes scripts/ScheduledAlgorithmsSmoke.java` to reproduce the cases. [Shared verification and QA handoff](M5_HANDOFF.md).

## Initial implementation history

All eight existing JUnit tests passed. The standalone development check independently verified matchup uniqueness, cycle rollover, unchanged teams, round conflicts, streaks, runtime results, replanning and Undo. Six teams with two courts achieved 3–4 games each after 10 matches and five each after 15. The corresponding one-court requests were proven infeasible.

| Teams | Matches | Rounds | Maximum play/rest | Final distribution |
| --- | --- | --- | --- | --- |
| 4 | 6 | 4 | 2/1 | 3 each |
| 4 | 12 | 9 | 2/2 | 6 each over two cycles |
| 5 | 10 | 6 | 2/1 | 4 each, with byes |
| 6 | 10 | 5 | 2/1 | 3–4 each |
| 6 | 15 | 8 | 2/2 | 5 each |

All plans in the table used two eligible courts. The JavaFX smoke used synthetic events to form four teams, require explicit guest exclusion, generate and approve a schedule, inspect cycle and team summaries, and finish the games. Physical verification remains open after the Computer Use approval timeout.
