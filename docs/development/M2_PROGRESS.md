# M2 FIFO progress

Development checks passed on `feature/stacking-algorithms` from baseline `80361d8`. FIFO is live and is the startup selection. JavaFX uses the existing match and viewing flows. Completion refills the completed court only.

Offline Maven clean test succeeded with zero formal tests. The standalone check covered both winners, both court finish orders, a four-player rematch, manual partial fill and hold, late arrivals, duplicate names, queue reorder, stale moves and results, a scoreless completion, undo, and 60 seeded three-court rotations.

## Randomized return refinement

On `feature/adaptive-skill-matchmaking`, FIFO shuffles only the four players who finished. A standalone check exercised all 24 permutations for both winners, preserved the incumbent queue prefix, checked five roster sizes and unrelated courts, and verified exact Undo. The earlier evidence above describes the initial M2 behavior. The formal QA slot-order assertions are listed in [the refinement handoff](M6_HANDOFF.md).
