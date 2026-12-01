---
name: core-development
description: Implement Stack-N-Dink scheduling in plain Java. Use for waiting queues, court assignments, stacking strategies, match lifecycle, and session state validation.
---

# Core development

1. Read `AGENTS.md`, the task acceptance criteria, and the current `OpenPlaySession`, model records, and desktop callers. Keep public APIs compatible where possible. Explain any required contract change and identify every affected caller.
2. Extend the existing session with the smallest reusable change. Keep scheduling, validation, and state transitions free of JavaFX. Expose ordered queue and court occupancy through immutable snapshots for desktop consumers. Keep the registered roster distinct from the waiting queue.
3. Apply the manual movement rules in `AGENTS.md`. Validate all affected players, expected locations, court slots, and queue positions before mutating. Preserve player uniqueness and queue order across assignment, return, reordering, explicit swaps, and rejected court removals.
4. For a stacking strategy, derive the proposed selection and return order from core state using the requested policy. Specify tie-breaking and what happens when there are too few eligible players. Apply a complete valid transition atomically. Implement only the requested strategy and keep manual and automatic flows on the same validation path where their rules match.
5. For match work, distinguish court assignment from an active match. Verify eligible occupants at start and reject invalid or repeated finishes. When results are in scope, treat an omitted score as absent and record the completed result once before applying the specified rotation as part of the same transition.
6. Add focused plain-Java tests for the behavior being changed. Cover ordering and occupancy, duplicate display names, invalid or stale moves, and unchanged state on failure. For strategy and match changes, include deterministic multi-court sequences that check for missing or duplicated players. Run authorized tests and report the observed results and any remaining gaps.
