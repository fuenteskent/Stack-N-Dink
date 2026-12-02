# M6 development incidents

## M6-DEV-01

Running repeated clean lifecycle phases in the Windows Temp copy returned Access is denied from Maven Clean. Fresh Temp copies built production classes but could not resolve those classes during test compilation. The workspace ignored-cache copy passed compile and ran all 26 formal tests, resolving the environment issue.

## M6-DEV-02

The first stochastic Java run asserted FIFO order directly against the four chosen court slots. Pairing may reorder occupants within the admitted pool. The checker now verifies the admitted members and exact relative order of remaining waiters. Keep an assertion for queue identity rather than slot position.

## M6-DEV-03

On the isolated build, clean test returned 26 tests, three failures, zero errors, zero skipped. Clean verify returned 26 tests, two failures, zero errors, zero skipped. At line 595 the Coming Soon assertion failed as on the baseline. At line 701 the FIFO test expected the returned group in slot order. At line 550 the lifecycle test also expected a particular permutation, which failed on the test run and happened to pass on the verify run. The shuffle permits every permutation, so these two expectations are nondeterministic under the refined contract. Role 3 owns updating the original tests. Keep assertions for incumbent priority, return membership, cancellation, History and Undo, and exercise reproducibly injected shuffle choices.

## M6-DEV-04

Automatic approval refused a native JavaFX launch because it interpreted the earlier read-only investigation and M6 exclusion as current scope. No native interaction was performed. The isolated build passed synthetic input through the real JavaFX application class. Repeat the manual checklist after interactive authorization is available.

## M6-DEV-05

On December 2 the organizer authorized checkout and native launch. The normal checkout command returned `fatal: Unable to create '.git/index.lock': Permission denied`. The writable workspace profile protects Git metadata. The escalated, explicitly authorized checkout succeeded after another clean-state check. The patch applied on the new branch. A whitespace warning in the development probe was corrected and `git diff --check` passed. Native launch was subsequently approved and the JavaFX window appeared in Computer Use.

## M6-DEV-06

On the authorized branch, offline Maven clean compile exited 0. Both clean test and clean verify ran 26 tests with three failures, zero errors and zero skipped. Verify stopped at Surefire. The checkout still has the original formal tests. Reproduce using the cache and commands in the handoff. Preserve the incumbent priority assertion and player identity when QA updates the fixed-order expected outcomes.

| Assertion | Expected by the current test | Actual on the authorized branch |
| --- | --- | --- |
| OpenPlaySessionTest.java line 550 | The next court is occupied by Player5, Player6, Player7, Player8 in that order. | The same four players occupied the court in a shuffled order. The exact order can coincide with the old assertion. |
| OpenPlaySessionTest.java line 595 | Every mode outside `isLive()` displays Coming Soon. | Rotating Partners is scheduled and available. With M6 enabled, all seven modes are available. |
| OpenPlaySessionTest.java line 701 | P5, P6, P1, P2 occupy the court in that order. | P5 and P6 retained the first two slots, followed by two members of the shuffled queue return. |

Role 3 owns the formal test corrections. The developer checks verify all return permutations, waiting order, history and Undo, and the distinct live and scheduled flows.

## M6-DEV-07

After the authorized launch on December 2, Computer Use could select M6 and open the Add Player modal. The modal was visible in the parent snapshot and its transient screenshot. Assigning text by accessibility index reported `element 97 is not available in cached app state for javaw.exe`. Native keyboard entry left the focused name field empty, including after a coordinate click. The mouse could dismiss the modal. The synthetic JavaFX tests confirmed entry and validation, so the observed failure was isolated to the native automation surface. Keep physical registration, editing and match completion in the device checklist.
