# M8 Tournament progress

All eight existing JUnit tests passed. The standalone development check ran manual and seeded random brackets for 2, 3, 5 and 8 teams. Each run checked explicit placement or reproducible draws, valid bye allocation, eligibility, court reassignment, reversed finish order, exact championship result, scores, duplicate rejection, no extra fixture after the final, player conservation and final Undo.

| Teams | Byes | Results per run | Peak simultaneous courts |
| --- | --- | --- | --- |
| 2 | 0 | 1 | 1 |
| 3 | 1 | 2 | 1 |
| 5 | 3 | 4 | 2 |
| 8 | 0 | 7 | 3 |

The JavaFX smoke used synthetic events to preview a randomized four-team draw, rearrange and approve a manual draw, inspect the bracket, finish three elimination games in Viewing Mode, verify the champion and restore the final with Undo. The actual application also launched as a Windows window. Physical input remains open after the Computer Use approval timeout.
