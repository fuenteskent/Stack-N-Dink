# M4 Winner Stays handoff

Role 2 implemented Winner Stays in `OpenPlaySession`, enabled the mode in `StackingMode`, and added Win Limit to the organizer's mode controls. Start Game captures the mode and limit. The win streak and configured limit are undoable. A lineup edit resets the court's streak. Full court release at the cap uses actual slot order. History records actual teams and the mode at start.

| QA input | Expected |
| --- | --- |
| ABCD on court with EFGH waiting. AB wins. | ABEF on court and GHCD waiting. |
| Same lineup, CD wins. | EFCD on court and GHAB waiting. |
| Four active players, cap disabled. AB wins. | ABCD returns to Ready, so an organizer may start a rematch. |
| Five active players with E waiting. AB wins. | ABEC on court and D waits. |
| Limit two, the same side wins twice. | Both teams rotate at the second win. Undo restores the active match and first win in the streak. |
| Change the win limit after Start Game. | The current match uses the value captured at Start Game. Later matches use the new value. |
| Move a paddle out of a ready court. | The court holds its vacancy until Resume Autofill. A manual lineup change starts a new streak. |

Independent QA should run the cases in both organizer and Viewing Mode, then verify isolated results across two courts. The four-player rematch follows the specification's proposed small-session default. See [progress](M4_PROGRESS.md) for actual development results.

Suggested commit message `feat(core): implement winner-stays rotation`.
