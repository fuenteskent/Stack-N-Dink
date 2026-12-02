# M4 — Winner Stays

Read 00_SHARED_RULES.md. Implement only Winner Stays. Preserve M1 Start Game, manual overrides, undo, and history.

## Rules
- On a valid completed match, identify the actual winning pair regardless of side. Keep both winners together in their existing team slots. Append the losing pair to the queue tail in relative slot order. The next two eligible waiting players fill the vacated slots and activate the next game when the court is full. Other courts keep their assignments.
- Do not invoke WWLL pending buffers, partner-repeat optimization, or a random shuffle. No mandatory skill or fixed-partner rule is imported. Manual changes and holds remain available. If insufficient eligible challengers exist, court remains waiting; the winner pair stays unless manually moved.
- The optional consecutive-win limit defaults to unlimited. When enabled, reaching the limit releases both teams to the queue tail in actual slot order and resets the streak. Replacing a member of the retained pair ends its streak. Changing challengers or swapping the same retained partners within their side preserves it. Undo restores the streak and queue.
- Proposed default for small sessions: the returned losing players are eligible like others, so if no other challengers exist the same two may return for a rematch; when an existing waiter is available, they retain precedence. Do not present this as a user-confirmed special rule. The organizer may hold or manually rearrange. Do not impose a waiting timeout or force another match.
- Mode selector shows Winner Stays only when functional; record actual mode, winner, and optional score; protect against duplicate completions and preserve Viewing Mode.

## Developer verification / QA handoff
1. ABCD on court, AB wins; queue EFGH -> AB stays, EF joins, queue GHCD. CD wins instead -> CD stays in bottom slots, EF fills top, queue GHAB.
2. One waiting player or none, optional limit off/on, multiple courts finishing asynchronously, late arrivals, manual lineup changes, cancellation, repeated finishes, undo and mode switching. Verify no lost/duplicated players and no unexpected changes elsewhere.
3. Verify optional cap handling if implemented, including exactly at limit and undo. List remaining ambiguities and QA checks. Run applicable existing tests and developer checks; no formal test authoring.

Stop after Winner Stays. Suggested commit: `feat(core): implement winner-stays rotation`.
