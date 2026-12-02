# Milestone 1 progress

## Baseline

- Branch `feature/milestone-1-functional-system`, starting at `9a55892`. The untracked requirements file is the supplied specification.
- The prototype has JavaFX registration and court controls backed by an in-memory session. There is no existing test suite or compatible persistence.
- The final amendment reserves formal JUnit, CI, and MantisBT for QA. Development verification includes plain-Java checks, the rotation simulation, Maven lifecycle commands, and bounded GUI checks.

## Milestones

| Milestone | Status |
| --- | --- |
| M1.1–M1.2 Session state and autofill | Implemented. Standalone checks covered the roster, stable slots, state snapshots, automatic assignment, manual hold, and resume. |
| M1.3–M1.4 Paddle movement and player options | Implemented. Core movement and options checks passed. Windows desktop verified cross-court and queue swaps, edge scrolling on both axes, insertion, and double-click options. |
| M1.5–M1.6 Match lifecycle and temporary return | Implemented. Scoped to player return in court slot order and a Coming Soon selector. All seven full algorithms are deferred. |
| M1.7–M1.9 Viewing Mode, undo, and history | Implemented. The GUI driver exercised viewing, lifecycle actions, and live history changes after undo. |
| M1.10 Integration and verification | Final clean compile, test, and verify passed. Maven found zero formal tests. The standalone check passed five focused scenarios and 48 rotations. Formal acceptance and remaining device checks are tracked in the handoff. |

## Scope correction

- The first development pass had provisional FIFO tail return and winner-priority groups with preserved teammate and completion order. Both ran successfully in the initial development simulation before the scope correction.
- The temporary rule now owns all match returns. It appends every match participant in slot order and then invokes independent court autofill. Preview selection and match outcome do not affect rotation. The shared queue, match, and court code remains usable for future rules.
- The source, build, API, and QA details are in [the handoff](MILESTONE_1_HANDOFF.md).

See [development incidents](development/MILESTONE_1_ERROR_LOG.md) for confirmed errors and fixes.
# Core usability follow-up

On December 2, 2026, development began on `fix/core-system-usability` at `f59cad2`. The branch matched both the local `origin/main` reference and the live GitHub `main` commit returned by the GitHub connector.

The current implementation activates full eligible courts in the originating transaction, reconciles edited lineups, and prevents completion of mismatched planned fixtures. It adds shared multiline registration, court player options, and session reset. A new session uses default FIFO and one empty court. Match records now carry activation time. Existing historical results are preserved during edits and replans.

The targeted developer smoke passed 5,120 seeded live results across four algorithms and eight population sizes. It checked reset in every mode, including a partially completed round and a tournament after advancement. The scheduled regression passed M5 and M7 fairness and progression cases, M8 bracket cases, and edited fixture checks. Synthetic JavaFX checks passed for Finish Game, multiline input, Enter, line validation, court player options, presentation privacy, reset and Undo. The current Maven failures and native input limitation are in the [handoff](MILESTONE_1_HANDOFF.md).
