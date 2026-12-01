# M7 — Fixed Partners / pre-generated Round Robin

Read 00_SHARED_RULES.md. This is distinct from WWLL's optional player-pair locks and from pure Rotating Partners. Teams are stable pairs for the generated plan; the unit of scheduling and fairness is a TEAM. Do not implement Skill-Based Matchmaking (M6 is on hold).

## Inputs
- Organizer defines fixed two-player teams from active UUIDs; optionally use existing valid reciprocal fixed pairs if the organizer selects them. Reject overlapping teams, self-pairs and incomplete teams; unpaired players are not silently dropped — show them and require team setup/explicit exclusion before generation. Team identity is stable. Support multiple courts, user-chosen total matches or rounds, odd team counts/byes. One round = simultaneous fixtures; one match = a single court game. Show both quantities.
- Generate whole schedule before play. No winners, ratings, or live queue priority affect fixture selection. Every match is between two distinct teams; no team appears in more than one match in a round. Use existing M5 fixture/validation components if appropriate, not its unique-individual-partner rules.

## Hard constraints
1. Unique unordered opposing team pairs until all eligible unique matchups for the selected fixed roster have been exhausted. Do not repeat simply because a greedy approach hits a dead end. Search for a schedule satisfying the rules. Proposed policy for longer requests: after all pairings in the current round-robin cycle have been scheduled, allow a new cycle of unique opposing pairs. Do not repeat a pair within a cycle. Preserve streak and checkpoint constraints across cycles. Show cycle boundary and rematches clearly. If the requested total cannot be reached without an early rematch or streak violation, report infeasible or search exhaustion rather than silently relaxing constraints.
2. No team plays more than two consecutive rounds or sits out more than two consecutive rounds (including beginning and end within the plan; proposed same convention as M5). For single-court events a round is one match; use rounds for multiple courts. Byes count as rest. Multiple courts cannot double-book teams.
3. Preserve fixed partnerships during generated and dispatched matches. Manual edits must not silently change the team identity or invalidate plan; use explicit repair/replan preserving played results. No ordinary live queue autofill while this mode owns scheduling.

## Fairness and checkpoints
- Distribute games evenly across teams. At cumulative m matches and T teams, target floor(2m/T) to ceil(2m/T) games each. The user examples of round 10 = 3–4 and round 15 = 5–6 depend on number of teams/courts; don't hard-code. Allow explicit checkpoint targets, validate total slots, and report counts and streaks. For six teams, ten one-court matches yield 3–4 games/team, and fifteen yield five each. Prefer difference at most one at checkpoints and end where feasible; disclose deviations rather than falsely claim fairness. No silent hard-rule violations.
- One complete unique round robin has T(T−1)/2 total matches and T−1 matches per team. These are upper bounds for unique games, not a guarantee the streak/court requirements permit every requested schedule. Handle odd team counts with byes. Use bounded search/validation as appropriate; distinguish proof of infeasibility from timeout. Offer alternate valid counts only for user approval. No new dependencies without approval.

## Runtime integration
- Provide team setup, fixture preview, schedule approval, round/match progress. The planned schedule determines assignments; winners are recorded but do not change future fixtures. Proposed common round barrier: finish all fixtures in round before dispatching next. Idle courts may wait. Undo restores fixtures, history and statistics exactly. Viewing Mode uses same session. Late arrivals/departing teams require explicit replan of remaining matches, respecting completed matchups and streaks; do not silently rewrite history or enable early repeats. Keep mode selector honest.

## Verification / QA handoff
Four teams: six unique matches (e.g. AB vs CD notation means team IDs A vs B, C vs D; use unambiguous labels), every team meets all others once if feasible under chosen round/court limits. Test odd team byes, multiple courts, six-team checkpoints, rematch cycle boundary, infeasible requests, no team double bookings, streaks across cycles, manual edits, undo and replan. Validate actual generated schedule independently and report counts. QA owns formal test suite.

Stop after Fixed Partners. Suggested commit: `feat(core): generate fixed-team round-robin schedules`.
