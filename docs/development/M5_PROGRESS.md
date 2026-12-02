# M5 Rotating Partners progress

## Automatic fairness, 2026-12-02

Baseline `b8442d6`, branch `fix/scheduled-mode-fairness`. Empty checkpoint input is implicit in the development scenarios. Each row achieved the floor/ceiling distribution after every planned fixture and every round boundary. The smoke verifies every count, the equality interval, unique partnerships, court and player use, and both round streak limits.

| Players | Courts selected | Requested | Generated matches / rounds | Exact match = games each | Final range |
| --- | ---: | --- | --- | --- | --- |
| 5 | 1 | 2 rounds | 2 / 2 | None | 1–2 |
| 6 | 2 | 5 rounds | 5 / 5 | 3 = 2 | 3–4 |
| 8 | 2 | 5 rounds | 7 / 5 | 2 = 1, 4 = 2, 6 = 3 | 3–4 |
| 10 | 1 | 20 matches | 20 / 20 | 5 = 2, 10 = 4, 15 = 6, 20 = 8 | 8 |
| 12 | 2 | 5 rounds | 10 / 5 | 3 = 1, 6 = 2, 9 = 3 | 3–4 |
| 17 | 3 | 6 rounds | 16 / 6 | None | 3–4 |
| 20 | 3 | 6 rounds | 18 / 6 | 5 = 1, 10 = 2, 15 = 3 | 3–4 |

The comparison used the same ordered synthetic UUIDs and independently counted each fixture on the clean baseline and the updated branch. For 12 players, five rounds and two courts, the maximum planned spread went from 2 to 1. The baseline missed matches 3 and 9 even though its round-end spread was at most 1. At 20 players and three courts for six rounds, the maximum spread also went from 2 to 1 and missed equality checkpoints fell from two to zero. The one-court ten-player result already met all the targets on the baseline and continues to do so without manual input.

Four one-court rounds for five players were rejected as infeasible. At a 40,000-node budget, a 12-player, two-court, 15-match request returned a valid full-length plan with a missed checkpoint at match 9 and a spread of 2. The budget did not establish whether that deviation was avoidable. A one-node request returned exhaustion without a plan, and cancellation returned its own status.

The first round of the ten-player, two-court runtime case was completed in reverse order. Actual participation was 0–1 after the first result, the round stayed active, and replanning was rejected until both results were recorded. With the same participants, the next target after two completed matches remained cumulative match 5. A replacement after a player had already played carried forward seven appearances among the eligible roster. Four new appearances per match could never make that count divisible by ten in the replacement segment. The newcomer started at zero and Undo restored the previous schedule and history. Standalone verification enumerated all nonempty, proper completion subsets of the measured rounds and agreed with the reported temporary spreads.

Run `java -Xmx256m --class-path target/classes scripts/ScheduledAlgorithmsSmoke.java` to reproduce the cases. [Shared verification and QA handoff](M5_HANDOFF.md).

## Initial implementation history

The core generated and independently validated one-court schedules of 5, 10, 15 and 20 matches with 10 players. In the 20-match run, every player had 2, 4, 6 and 8 matches at checkpoints 5, 10, 15 and 20 respectively. Play and rest maxima were 1 and 2 in those runs.

Five-round requests with two courts offered yielded 5, 7, 10 and 10 matches for 6, 8, 12 and 16 players respectively. The development script checked distinct participants, one fixture per player and court per round, unique teammate pairs and both streak limits. It also checked proven infeasibility for four players over three rounds, one-node exhaustion, mid-search cancellation, round-barrier dispatch, optional score, stale completion, roster changes, a validated replan preserving completed partnerships, exact Undo and conservation.

Maven test passed all eight existing JUnit tests. The JavaFX smoke used synthetic events to select players and courts, request an infeasible schedule and a valid shorter alternative, approve a two-court schedule, finish in reverse order, review checkpoints, switch views and undo a result. Physical verification remains open after the Computer Use approval timeout.
