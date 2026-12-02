# M5 development incidents

## M5-03 — Match-based participation, 2026-12-02

- Reproduce on `b8442d6` by generating a match request without custom targets, or by placing two fixtures in the same round. The report evaluates every fifth round and the final round only. A replan starts its reported game totals at zero.
- The authorized behavior computes participation from each actual fixture count and carries completed games forward. The old search scored a handful of round boundaries and accepted its first hard-valid fallback without comparing intermediate disparities.
- The fix lives in `ScheduleFairness`, `ScheduleRules`, `ScheduleSearch` and `ScheduleDialog`. Retest the ten-player example without manual input, multi-court intra-round prefixes and a continuing roster after replan. See [measured results](M5_PROGRESS.md).

## Baseline verification incident — FIFO assertions, 2026-12-02

- The initial baseline `clean verify` ran 28 tests with one slot-order failure. Final `clean test` and `clean verify` each ran 28 tests with two slot-order failures, zero errors and zero skips. An isolated run of the two unchanged JUnit methods against the compiled `b8442d6` production classes reproduced both failures.
- The failures were `fifoMode_returnsAllFourPlayersToQueueTailInSlotOrder` at line 715 and `matchCompletionAndCancellation_returnPlayersInSlotOrderAndPreserveHistorySnapshots` at line 553. Both expect a single return order after a completed FIFO match. Commit `970c376` introduced the approved shuffle. An unseeded shuffle can occasionally produce the old order, which explains the differing suite counts.
- The legacy `Milestone1Smoke.java:135` also failed on baseline and current code for the same reason. FIFO and formal assertions were left with the responsible owners. The seeded current FIFO check passed. See [QA corrections and reproduction](M5_HANDOFF.md).

## M5-01

- Running offline Maven test during the M5 implementation reported `StackAndDinkApp.java:[91,105] illegal forward reference`. It should compile the schedule view action.
- The new button field initializer referenced the later-declared `stage` by simple name. Qualify it with `this` and compile again.
- Regression check. Maven compiled and all eight existing JUnit tests passed after the qualification. Opening View Schedule is covered by the final desktop check.

## M5-02

- Code review found that an interrupted fairness pass could leave chosen edges in `ScheduleSearch.initialUsed`. A subsequent attempt should start with historical edges only.
- The recursive search uses exceptions to stop on budget or cancellation, which can bypass tentative-pair cleanup. `ScheduleSearch.attempt` now gives each attempt a cloned bit set.
- Run an interrupted balanced attempt followed by another pass and check that the produced plan preserves only the actual prefix partnerships. The explicit budget and cancellation checks remain reproducible through the development script.
