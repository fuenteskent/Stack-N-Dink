# M4 Winner Stays progress

Development checks passed. Both winning sides retain their exact positions. The optional limit defaults to zero (unlimited), is captured at match start, and releases both teams in slot order when reached. Changing a lineup manually resets that court's streak. The documented small-session default permits a rematch and prioritizes any existing waiter over the returned losing pair.

Offline Maven clean test and clean verify succeeded with zero formal tests. The core checks passed both winning sides, four and five players, cancellation, stale results, cap-at-threshold and Undo of streak and lineup, manual holds, mixed-mode active matches, and 180 seeded multi-court rotations with limit off and on. The JavaFX smoke passed a retained-team win in Viewing Mode, cap-triggered rotation in the organizer view and Undo with History open.
