# M3 development incidents

Maven used the workspace cache workaround recorded as M2-01.

## M3-01, December 2, 2026

- In a five-player WWLL session, inject a random source whose `nextDouble` throws `IllegalStateException: Scripted random draw failure` and finish a game with tied winners.
- The failed completion should leave the pre-result state, counters and history intact. The development assertion found the target court `status=AVAILABLE` with four empty slots where it expected the original four players and `status=READY`.
- `OpenPlaySession.completeMatch` mutated the history and vacated the court before `WwllScheduling.route` made its tie draw. The commit-time validator never ran after the exception.
- `OpenPlaySession.changeAndGet` now restores session state, the history boundary, and court numbering on a failed mutation. It records Undo only after the mutation passes validation.
- The final core check passed the injected failure, unchanged snapshot and ready token, intact counters and history, successful retry, and Undo. The full 7,200 WWLL rotations and 225 GUI finishes passed again.
- Role 3 can reproduce the regression with a random source that throws once. Fixed in development, with independent QA pending.
