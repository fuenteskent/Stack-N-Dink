# M5 Rotating Partners progress

The core generated and independently validated one-court schedules of 5, 10, 15 and 20 matches with 10 players. In the 20-match run, every player had 2, 4, 6 and 8 matches at checkpoints 5, 10, 15 and 20 respectively. Play and rest maxima were 1 and 2 in those runs.

Five-round requests with two courts offered yielded 5, 7, 10 and 10 matches for 6, 8, 12 and 16 players respectively. The development script checked distinct participants, one fixture per player and court per round, unique teammate pairs and both streak limits. It also checked proven infeasibility for four players over three rounds, one-node exhaustion, mid-search cancellation, round-barrier dispatch, optional score, stale completion, roster changes, a validated replan preserving completed partnerships, exact Undo and conservation.

Maven test passed all eight existing JUnit tests. The JavaFX smoke used synthetic events to select players and courts, request an infeasible schedule and a valid shorter alternative, approve a two-court schedule, finish in reverse order, review checkpoints, switch views and undo a result. Physical verification remains open after the Computer Use approval timeout.
