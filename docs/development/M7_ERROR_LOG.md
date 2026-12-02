# M7 development incidents

## M7-01

- The first M7 development simulation expected six fixed teams to play 10 one-court games in the target range of 3–4 games per team. The generator returned `INFEASIBLE` after 4,494 nodes, causing the standalone assertion to fail.
- Reproduce with six teams, one court, ten matches, and a round-ten target of 3–4. Each three-round window has exactly six team slots. The two-round rest limit requires all six teams in every such window. Consecutive windows therefore force the same two teams to replay every third round. Match four repeats before the 15 unique matchups have been used.
- The checkpoint math still gives 3–4 after ten matches and 5 after fifteen. The hard constraints make these one-court examples infeasible. The development check now expects a proof and tests the same match totals with two courts.
- The final standalone check verified the proof for match requests and found valid two-court plans with both match totals. Confirm the explanation for a round request too. The proof is now displayed directly for the affected setup. Development resolved.
