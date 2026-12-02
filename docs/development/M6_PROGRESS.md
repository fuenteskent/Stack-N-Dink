# M6 developer evidence

The shared working tree was clean at `b31ac42` before the organizer authorized checkout of `feature/adaptive-skill-matchmaking`. The isolated draft was applied there and integrated with the existing session and organizer controls.

The comparison model in AdaptiveRatingStudy.js uses eight roster sizes, eight seeds, 14 player profiles, and an independent outcome sensitivity of 1, 1.5 or 2.25. It mixes single and multiple courts and independent and simultaneous completions. Each combination of sensitivity and algorithm or K scale completed 40,768 results. At outcome sensitivity 1.5, team strength gaps were 0.823 for FIFO, 0.921 for shuffled FIFO, 0.583 for M6 using full K, and 0.546 for M6 using 60% K. M6 mean absolute errors were 0.615, 0.497 and 0.469 at 100%, 60% and 50% K. All-NR relative errors were 0.603, 0.555 and 0.581 respectively. This supports 60% as a candidate balancing all-NR correction with lower volatility. The modeled pool can differ from a real club. The comparative script uses deterministic secondary ties and focuses on steady-state sessions.

The Java source checks use the actual session rather than the comparison model. FifoShuffleCheck exercises all 24 permutations, both winner inputs, five roster sizes and exact Undo. AdaptiveSkillProbe checks arithmetic, boundary clamps, the third-game transition and reference selection. AdaptiveSessionCheck covers FIFO admission across two courts, mixed ratings, mode switches, NR initialization, rejection of active edits and exact Undo. AdaptiveProductionSimulation checks 128 seeded asynchronous sessions with eight roster sizes.

The comparison covers 733,824 modeled results. At sensitivity 1.5 the selected configuration had aggregate absolute errors of 0.434, 0.497, 0.539 and 0.528 after a player's first, third, fifth and tenth games. Corresponding centered errors were 0.421, 0.472, 0.503 and 0.486. These aggregate errors include sessions whose initial ratings were already accurate.

| Measured at sensitivity 1.5 | FIFO | Shuffled FIFO | M6 at full K | M6 at selected K |
| --- | --- | --- | --- | --- |
| Individual strength spread | 2.400 | 2.368 | 2.189 | 2.171 |
| True opposing team gap | 0.823 | 0.921 | 0.583 | 0.546 |
| Estimated opposing team gap | 0.734 | 0.857 | 0.609 | 0.499 |
| Signed estimate error | -0.039 | -0.039 | 0.026 | -0.013 |
| Absolute change per result across four players | 0 | 0 | 1.252 | 0.771 |
| Boundary estimates per result | 0 | 0 | 0.240 | 0.124 |
| Repeated partnerships per result | 1.775 | 1.356 | 1.278 | 1.319 |
| Repeated opponent relationships per result | 3.459 | 3.179 | 3.091 | 3.128 |
| Mean lowest and highest player game counts | 16.063 / 16.953 | 15.781 / 17.328 | 15.193 / 18.801 | 15.174 / 18.858 |

All four configurations kept the available courts occupied in this steady-state model. The modeled mean queue size was 8.25. The scenario model batches selected simultaneous completions before refilling. The application processes each confirmation and refills immediately. The production replay checks admission for that real lifecycle.

The isolated production replay passed 10,240 results across 128 runs. Mean true and estimated team gaps were 0.650 and 0.550. The largest observed game-count difference was 15 under independently selected completion courts. No FIFO head admission or relative waiting order violation was detected. The focused manual check also passed for held courts, exact occupied slots, late arrival and removal, adding and removing courts, duplicate matches and player conservation.

On the authorized branch the timed production replay again passed all 10,240 results in 8.655 seconds, including session setup and per-match invariant checks. Mean true and estimated opposing team gaps were 0.650 and 0.550. The focused arithmetic check passed repeated wins against stronger teams, repeated losses against weaker teams, alternating outcomes, partner priority, opponent diversity and protection of the balance tolerance.

AdaptiveGuiCheck launched JavaFX and exercised the existing controls with synthetic events. Known, blank and NR input, invalid values, private editing, scoreless finish, Viewing Mode privacy and Undo passed. The native Computer Use and formal QA results are in [the handoff](M6_HANDOFF.md).
