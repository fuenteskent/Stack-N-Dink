# M2 FIFO handoff

Role 2 implemented FIFO in `OpenPlaySession`, enabled its display in `StackingMode`, clarified `Match` mode metadata, and connected the picker and history in `StackAndDinkApp`. `scripts/LiveAlgorithmsSmoke.java` reproduces the development checks. The result preserves actual slot order when returning participants. The head of the queue fills the completed court from slot 0 through slot 3. Registration and court creation retain their normal fill behavior.

QA should confirm an ABCD match with EFGHIJ waiting always yields EFGH on court and IJABCD waiting, for either winner. Confirm matching behavior in Viewing Mode, use Undo to restore the prior active match, and verify an independently held court does not change. See [progress](M2_PROGRESS.md) and [incidents](M2_ERROR_LOG.md).

Suggested commit message `feat(core): implement FIFO court rotation`.

## Randomized return refinement

The revised QA case still assigns EFGH from the head. The remaining queue begins IJ and ends with one permutation of ABCD. Compare opposite winners using identical scripted shuffle draws. The original order remains a legitimate result. See [the M2 and M6 handoff](M6_HANDOFF.md) for reproduction and remaining QA.
