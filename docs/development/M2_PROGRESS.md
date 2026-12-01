# M2 FIFO progress

Development checks passed on `feature/stacking-algorithms` from baseline `80361d8`. FIFO is live and is the startup selection. JavaFX uses the existing match and viewing flows. Completion refills the completed court only.

Offline Maven clean test succeeded with zero formal tests. The standalone check covered both winners, both court finish orders, a four-player rematch, manual partial fill and hold, late arrivals, duplicate names, queue reorder, stale moves and results, a scoreless completion, undo, and 60 seeded three-court rotations.
