# M3 WWLL handoff

Role 2 implemented modulo-four routing and pairing in `WwllScheduling`, state and match commands in `OpenPlaySession`, and the WWLL controls in `StackAndDinkApp` and `PaddleView`. The production random source is replaceable via the session constructor. Manual pins, fixed pairs, pending players, exact ready-match IDs, counters and partnership counts are included in Undo. See [progress](M3_PROGRESS.md) for executed checks.

## QA examples

| Input | Expected |
| --- | --- |
| Eight players on two courts, ABCD then EFGH. AB wins, then GH wins. | First completion buffers AB and CD. Second releases ABGH then CDEF. Court 2 takes the first group and rotates partners. Court 1 stays empty until a separate fill event. |
| Ten players, ABCD vs the queue EFGHIJ, CD wins. | EFGH fills the court. IJCDAB waits. |
| Eleven players, AB wins with equal counts. | EFGH fills. IJKACDB waits for a tie draw below 0.5 and IJKBCDA waits otherwise. With unequal counts the less-played winner leads the return. |
| Four players on one court, no further match possible. | Release the pending winners then losers and refill. A modeled fixed pair remains together. |
| Queue ABCDEFGHIJ with A fixed to H. | A and H play against B and C. DEFGIJ retains queue order. A pair whose other member is on a different court or pending is skipped. |
| Fixed teammates manually pinned on opposite sides of a partial court. | Court waits while both pins conflict. Manual correction or Unfix Pair permits autofill. |
| Pending results plus a same-court swap, invalid drag, or rename. | Buffer remains intact. A valid cross-area drag or structural change releases pending players to the tail before the mutation. Undo restores the buffer and positions. |
| Switch to FIFO during buffering and during an explicitly started WWLL match. | Buffer joins the tail on switching. Existing assignments stay in place. The outstanding match completes under its recorded WWLL policy and releases any new buffer if WWLL is no longer selected. |

History keeps immutable actual match records after player removal. Scheduler references to removed players are cleared and can be restored by Undo. Playing courts still require cancellation before moving or removing occupants. A multi-name registration is one undoable action. Restart persistence is open because the application has no existing storage layer. The original 75-match fixtures and independent QA acceptance are pending.

Suggested commit message `feat(core): implement custom WWLL and partner selection`.
