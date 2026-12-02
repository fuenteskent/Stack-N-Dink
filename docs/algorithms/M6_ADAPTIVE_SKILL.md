# M6 Adaptive Skill-Based Matchmaking

M6 is live, offline, and session based. Organizers can enter an initial estimate from 2.0 to 7.0, inclusive. Blank and NR both register an unknown player. The organizer can review or correct the estimate through the private player options in M6. The session rejects a correction while the player is playing. Names are the only player identifiers shown on court paddles. Viewing Mode has no skill controls or skill-derived labels.

## Admission and pairing

Add Players accepts one line per player. Use `Name - Rating`, omit the rating, or use `NR` for an unknown estimate. Validate the full batch before registration, then add all manual estimates before deriving NR estimates for the admitted pool. A lineup change invalidates the previous match and captures fresh estimates in the updated slot order. The confirmed match alone changes ratings and participation.

FIFO decides admission before skill is consulted. A non-held partial court can take the first waiting players needed to complete its lineup, keeping every seated player in their slot. Other available courts admit the largest immediate multiple of four from the head, up to available capacity. Sort only that admitted pool by effective skill and group contiguous fours. One court optimizes the four admitted players. There is no delay or skip for better skill matches.

Evaluate the three doubles partitions, restricted to those compatible with manually occupied slots. Keep the partitions within 0.100 of the best opposing-average gap. Prefer the lowest total previous M6 partnership count, then the lowest total previous M6 opponent count, then a uniform seeded tie draw. Fixed WWLL pairs have no influence. Manual rearrangement remains possible within the session lifecycle.

## Rating and rotation

Initialize a numerical NR estimate at its first need using the median from the active roster, excluding uninitialized and still-provisional players. The fallback is 4.0. Keep the provisional estimate and adapt it until the first three M6 results have been recorded. When a player moves between modes, their estimate and calibration count stay in the session.

At match start, capture the four immutable estimates and calibration state. A team's strength is its average estimate. Expected probability for A is 1 / (1 + 10^((RB - RA) / 1.5)). B uses the complement. A winning player receives a residual of 1 minus their team's probability. A losing player receives zero minus their team's probability. Apply the player-specific K times the residual to the original estimate. Clamp the result to 2.0–7.0. Preserve the unrounded number in the rotation state. The first three games of initial NR use K = 0.750. Otherwise, games 1–5 use 0.600, games 6–10 use 0.390, and later games use 0.270. Only completed M6 matches advance these counts. Scores remain optional and do not affect the update.

Record each completed M6 result once, including the actual teammates and opponents. Return all four players to the queue tail with the same unbiased shuffle used by M2 and leave existing waiters in relative order. Reevaluate all available courts while M6 is selected. If a started M6 match finishes after a switch to a different live mode, record its original mode, update estimates, and refill only its court in queue order. Undo restores previous estimates, histories, queue, court slots, and the captured match state from the stored snapshot. It does not generate a new arrangement while restoring state.

## Mathematical limits

The probabilities are from a synthetic logistic model and have no verified real-world calibration. An entirely NR group learns relative differences without an absolute anchor. Outcomes in doubles confound strength with other factors and even calibrated estimates can drift. FIFO admission grants opportunities in queue order. Completed-game equality depends on availability, duration and organizer actions. No global leaderboard, account, external service or persistent rating is involved.
