# M2 and M6 development handoff

The development branch is `feature/adaptive-skill-matchmaking` from `b31ac42`. The working tree was clean before the authorized checkout and patch application.

## Changed files

| Directory | Files |
| --- | --- |
| `src/main/java/com/stackanddink/core` | `OpenPlaySession.java`, `StackingMode.java`, `AdaptiveSkill.java` (new) |
| `src/main/java/com/stackanddink/desktop` | `StackAndDinkApp.java` |
| `docs/algorithms` | `00_SHARED_RULES.md`, `M2_FIFO.md`, `README.md`, `M6_ADAPTIVE_SKILL.md` (new) |
| `docs/development` | `M2_HANDOFF.md`, `M2_PROGRESS.md`, `M6_HANDOFF.md` (new), `M6_ERROR_LOG.md` (new), `M6_PROGRESS.md` (new) |
| `scripts` | `LiveAlgorithmsSmoke.java`, `LiveAlgorithmsGuiSmoke.java`, `AdaptiveGuiCheck.java` (new), `AdaptiveManualCheck.java` (new), `AdaptiveProductionSimulation.java` (new), `AdaptiveRatingStudy.js` (new), `AdaptiveSessionCheck.java` (new), `AdaptiveSkillProbe.java` (new), `FifoShuffleCheck.java` (new) |

Public session additions are `addPlayer(String, Double)`, `skillEstimate(UUID)` and `setSkillEstimate(UUID, double)`. `AdaptiveSkill` implements bounded Elo-style updates, NR reference selection and fixture pairing. `OpenPlaySession` owns the shared return shuffle, private rating state, and independent M6 pairing history. It stores immutable estimates at match start and restores prior placements and private state on Undo. Match history and display snapshots carry no skill fields. The existing desktop controls read estimates only from the private M6 organizer dialog. The standalone scripts use the existing Java and JavaFX dependencies.

## QA reconciliation

The baseline clean verify ran 26 tests with line 595 failing. Review lines 550, 595 and 701 of OpenPlaySessionTest. The exact FIFO order assertions should become seeded cases or prefix and membership assertions, with cancellation and History retained. Verify all seven modes are available and preserve separate lifecycle assertions for the four live and three scheduled modes. The formal test sources are unchanged.

The scheduler smoke, WWLL exhaustive pairing and amended development live smoke passed against the branch. The live smoke covered 60 FIFO rotations, 7,200 WWLL rotations and 180 Winner Stays rotations. The amended JavaFX developer suite passed across all seven modes. The synthetic M6 UI check passed for known, blank and NR registration, invalid input, private editing, completion from Viewing Mode and Undo. See [the evidence ledger](M6_PROGRESS.md) for the rating comparison and replay.

## Reproduction

On the authorized branch, offline Maven `clean compile` succeeded. Both `clean test` and `clean verify` stopped at Surefire with 26 tests, three failures, zero errors, and zero skipped. Repeat with Java 21 and a populated Maven cache. The fixture and shuffle developer checks are independent of JUnit.

```powershell
$Repo = "-Dmaven.repo.local=$PWD/.cache/maven"
mvn -o $Repo clean compile
mvn -o $Repo clean test
mvn -o $Repo clean verify
javac -encoding UTF-8 -cp target/classes -d target/development scripts/AdaptiveSkillProbe.java scripts/AdaptiveSessionCheck.java scripts/AdaptiveManualCheck.java scripts/AdaptiveProductionSimulation.java scripts/FifoShuffleCheck.java
java -cp 'target/classes;target/development' com.stackanddink.core.AdaptiveSkillProbe
java -cp 'target/classes;target/development' AdaptiveSessionCheck
java -cp 'target/classes;target/development' AdaptiveManualCheck
java -cp 'target/classes;target/development' AdaptiveProductionSimulation
java -cp 'target/classes;target/development' FifoShuffleCheck
```

The comparison model runs under a JavaScript runtime with `node scripts/AdaptiveRatingStudy.js`. The application requires Java and JavaFX only. To run the two GUI developer checks, compile AdaptiveGuiCheck.java and LiveAlgorithmsGuiSmoke.java with JavaFX Base, Controls and Graphics 21.0.13 on the module path and run with `--add-modules javafx.controls`.

## Native verification

The native app launched on the authorized branch. Computer Use selected Skill-Based Matchmaking, verified all seven labels, opened the Add Player dialog, inspected its layout, and clicked Cancel. It toggled Viewing Mode and confirmed that the waiting queue and Add Player button disappeared. The JavaFX modal appeared as a transient overlay, but its indexed input was unavailable to Computer Use and keyboard text failed to reach the field. Use the remaining checklist for physical registration and match flow. The synthetic desktop run covers the private estimate entry and edits.

1. Select M6 in a fresh session. Register a decimal estimate, a blank estimate and NR. Reject 1.9, 7.01, NaN and infinity. Confirm private editing, active edit rejection, and Undo.
2. Open two courts and set up interleaved known ratings with eight players entitled to play and later waiters. Check exact FIFO admission and within-group balance. Finish different courts out of order. Compare per-mode admission rather than demanding equal game counts.
3. Try a one-court short roster, a held partial court, drag-and-drop, late arrival, player removal, and court addition/removal. Confirm another playing court is untouched, and existing waiters precede returnees. Use optional score and a scoreless result.
4. Switch to Viewing Mode during a match. Confirm no skill fields, NR status, estimates, team averages, or calibration details appear. Finish from Viewing Mode, return to the organizer, and inspect the updated private estimate. Resize and scroll both organizer and viewing layouts.
5. Switch modes during a started M6 match and finish it. Check the recorded mode, private skill update and Undo. Return to M6 and confirm retained estimates. Start a different live mode and confirm its match does not update those estimates.

Suggested commits are `feat(core): shuffle FIFO returnees` and `feat: add private adaptive skill matchmaking`. The study measures synthetic conditions, including 14 steady-state player profiles. Independent QA should assess real play.
