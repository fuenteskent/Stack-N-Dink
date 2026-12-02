# M2 — First In, First Out (FIFO)

Read 00_SHARED_RULES.md first. Implement only FIFO. This spec delegates FIFO details to the prompter: waiting order determines admission, and the four returning players are shuffled.

## Rules
- Add Players accepts ordered, newline-separated names. Admit the existing queue head before later names in the batch. A full court activates automatically. Finish Game confirms the actual displayed lineup before applying the existing randomized return.
- The ordered queue is authoritative for priority. New players join the tail. Leftmost eligible players are first. For a fresh empty court assign the first four eligible players in order, slots 0–3; slots 0/1 are Team A, 2/3 Team B. Retain manual placement and fill eligible partial courts using existing M1 rules, including suppression after a full court is manually emptied. No winner priority, random pairing, balancing or fixed-pair constraint imported from WWLL.
- A match completion records the actual teams and winner (optional scores), increments existing completed-game counters once if available, clears the completed court, and appends the four participants to queue tail after shuffling them uniformly with the session random source. Either winning side yields the same distribution. The original court-slot order remains possible. Existing waiting players and their relative order are unchanged. Refill and activate the completed court when eligible. Normal M1 registration, add-court and fill events may fill other courts.
- Multiple courts finish in actual confirmation order. Manual reordering, swapping, late arrivals, renaming, removal and undo must remain compatible. Match history reflects actual participants and selected mode; rejected or duplicate finish changes nothing.
- Viewing Mode uses the same Finish Game transition and rotation.

## Required examples for developer verification / QA handoff
1. Court ABCD; queue EFGHIJ; A/B win or lose. Before refill, EFGHIJ precede a permutation of ABCD. After refill, court EFGH plays EF vs GH, and queue IJ precedes that same permutation. Repeat with identical scripted draws and the opposite winner to verify winner independence.
2. Two courts, different finish orders; show queue transitions and prove unaffected courts unchanged.
3. With four players, finish returns all and fills same court; no deadlock.
4. With a deliberately held partial court, arrival does not undo manual hold. With a normally eligible partial court, preserve assigned players and fill vacancies in queue order.
5. Manual reorder, duplicate names, late arrival, invalid move, stale result, optional score, undo of finish including autofill. Verify player conservation after each.
6. Run existing tests and a reproducible multi-court development simulation if practical. QA owns the formal tests.

Stop after FIFO; produce the M2 handoff. Suggested commit: `feat(core): implement FIFO court rotation`.
