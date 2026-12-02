# M8 Tournament handoff

Core development, `feature/scheduled-algorithms` from `1280e79`. `TournamentBracket` stores the immutable opening draw and stable fixture identities. `OpenPlaySession` owns court assignment, game results and Undo. Later bracket slots resolve from the winner of each feeder fixture. `TournamentDialog` supports manual slot placement, randomized preview and bracket progress.

Create and select disjoint teams, then arrange the opening slots or preview a randomized draw. Every selected team appears once. A bye advances without creating a result. Ready matches are assigned to eligible courts in bracket order. The organizer can move or swap a ready unstarted fixture through Assign Court. Started games require a current match ID. After the final, the champion is shown and no additional fixtures are dispatched.

Late arrivals stay outside the locked draw. To change a participating team, finish or end the tournament and approve a new bracket. Completed History is retained. Undo is chronological and restores the exact prior assignments and bracket. There is no out-of-order result edit.

QA cases include each roster size in [measured results](M8_PROGRESS.md), rejected duplicate slots and double byes, independent completion while another court is playing, manual ready-fixture assignment, an attempted bracket change during a game, and Undo after the championship result.

Suggested commit `feat(core): implement single-elimination tournament brackets`.
