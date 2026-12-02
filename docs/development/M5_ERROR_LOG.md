# M5 development incidents

## M5-01

- Running offline Maven test during the M5 implementation reported `StackAndDinkApp.java:[91,105] illegal forward reference`. It should compile the schedule view action.
- The new button field initializer referenced the later-declared `stage` by simple name. Qualify it with `this` and compile again.
- Regression check. Maven compiled and all eight existing JUnit tests passed after the qualification. Opening View Schedule is covered by the final desktop check.

## M5-02

- Code review found that an interrupted fairness pass could leave chosen edges in `ScheduleSearch.initialUsed`. A subsequent attempt should start with historical edges only.
- The recursive search uses exceptions to stop on budget or cancellation, which can bypass tentative-pair cleanup. `ScheduleSearch.attempt` now gives each attempt a cloned bit set.
- Run an interrupted balanced attempt followed by another pass and check that the produced plan preserves only the actual prefix partnerships. The explicit budget and cancellation checks remain reproducible through the development script.
