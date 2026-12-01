# Live stacking algorithms development ledger

Development is on `feature/stacking-algorithms` at baseline `80361d8b356516339955fd906d0e290de6708c33` with a clean initial working tree. Java 21.0.13 and Maven 3.10.0 compiled the baseline and ran the Maven test phase, which found zero tests. The baseline standalone M1 script passed five checks and 48 rotations. Changes are local to the working tree.

| Phase | Development status |
| --- | --- |
| M2 FIFO | The queue head fills eligible vacancies. Completed players return in actual slot order and only the completed court refills. FIFO is the startup choice. [Progress](M2_PROGRESS.md) · [Incidents](M2_ERROR_LOG.md) · [QA handoff](M2_HANDOFF.md) |
| M3 WWLL | Modulo-four routing with a global pending result and individual games-played priority for odd rosters. Selects the earliest feasible four, then minimizes total and worst partnership repeats. Supports fixed pairs, manual overrides, deadlock recovery, and direct Finish Game. [Progress](M3_PROGRESS.md) · [Incidents](M3_ERROR_LOG.md) · [QA handoff](M3_HANDOFF.md) |
| M4 Winner Stays | The actual winner stays in the same slots, with challengers drawn from the queue head. The optional limit defaults to unlimited and uses the value at Start Game. [Progress](M4_PROGRESS.md) · [Incidents](M4_ERROR_LOG.md) · [QA handoff](M4_HANDOFF.md) |
| Integration | Final developer verification passed. Independent QA remains open. |

## Architecture and API changes

The core owns queue membership, court state, fixed pairs, participation and undoable mode settings. `WwllScheduling` has separate queue routing, feasible-group selection and partnership scoring. Fixed pairs occupy two places in the queue. For each feasible combination of single players and pairs, the selector checks the earliest corresponding queue units and honors manually pinned court slots. It uses randomness only for tied odd-roster priority or tied best partnerships. Completed-game counters and actual partnership history accumulate across the three live modes.

`OpenPlaySession` keeps the existing snapshot, start, finish, cancel, and movement method signatures. New entry points provide ready-match tokens for WWLL, atomic batch registration, general rename and WWLL removal, pending-player and statistics reads, fixed-pair controls, an explicit eligible fill action, and Winner Stays limit settings. Seeded checks use the additional `RandomGenerator` constructor. `PendingPosition` joins the sealed `Location` hierarchy for queue and court drags involving pending players. The only exhaustive switches in this repository were updated. Any downstream exhaustive switch over `Location` would also need a pending case.

`setStackingMode` now accepts the three live modes, with the remaining choices displayed as Coming Soon. Switching releases any WWLL buffer to the queue tail in winners-then-losers order and preserves existing assignments. An explicitly started match uses its recorded mode and, for Winner Stays, its captured limit. A WWLL match completed after switching away still uses WWLL routing and releases any newly buffered players so they remain eligible. Viewing Mode changes presentation and calls the same session commands. JavaFX renders the pending group and fixed-pair links through session reads. The existing stylesheet and court artwork remain in place.

## Verifying the work

`mvn clean compile`, `mvn clean test`, and `mvn clean verify` succeeded in offline mode using the populated workspace cache. Eight production Java files compiled. Surefire found zero formal tests. Verify created `target/stack-n-dink-0.1.0-SNAPSHOT.jar`. Packaging initially required the Maven Central download described in M4-01.

| Check | Actual result |
| --- | --- |
| FIFO core | Focused checks and 60 multi-court rotations passed. |
| WWLL core | Focused routing, fixed-pair, pending, roster, failure rollback and Undo checks passed. All 7,200 completions passed in 72 seeded sessions spanning 18 roster sizes and one to five courts. |
| WWLL pairing | All 729 histories passed, with 399 scripted tie selections. A high-repeat fixed pair and a split-vacancy lineup constraint also passed. |
| Winner Stays core | Focused team retention and cap checks passed, plus 180 multi-court rotations with caps off and on. |
| Cross-mode core | Preserved active matches, actual history, pending players, and Undo across mode changes. |
| JavaFX | Startup, live/deferred modes, player and court controls, fixed-pair search and removal of the link, both score paths and score rejection, cap controls, Viewing Mode, History, and Undo passed. WWLL completed 75 games per view pattern for 225 total. Physical drag, touch and edge scroll remain manual QA checks. |

The read-only integration audit inspected local `main` at `9a55892`, the M1 development commit `f694c11`, branch HEAD `80361d8`, and the working-tree edits. M1 is in the branch ancestry. The remote-tracking refs were read locally. The audit traced the desktop actions to the plain Java session, checked for JavaFX imports in core, verified the change inventory and inspected the Maven evidence. The failed-draw rollback incident was fixed and reverified. The original M1 smoke still describes its historical preview baseline, and its preview-label assertion is superseded on this branch by the live-mode checks.

Run these standalone development checks after compiling with Java 21. The GUI check uses actual JavaFX scenes, controls and dialogs through synthetic events. On Windows set `$StackFxPath` to the semicolon-delimited JavaFX Controls, Graphics, and Base 21.0.13 Windows JAR paths.

```powershell
java -Xmx256m --class-path target/classes scripts/LiveAlgorithmsSmoke.java
javac --class-path target/classes -d target/development scripts/WwllPairingSmoke.java
java --class-path 'target/classes;target/development' com.stackanddink.core.WwllPairingSmoke
javac -encoding UTF-8 --module-path $StackFxPath --add-modules javafx.controls --class-path target/classes -d target/gui-development scripts/LiveAlgorithmsGuiSmoke.java
java -Xmx512m --module-path $StackFxPath --add-modules javafx.controls --class-path 'target/classes;target/gui-development' LiveAlgorithmsGuiSmoke
```

On restricted Windows hosts, the build used `mvn -o "-Dmaven.repo.local=$PWD/.cache/maven" clean verify` and analogous compile and test commands. The JavaFX smoke used `"-Duser.home=$PWD/.cache"` for writable native library extraction.

## Independent QA

1. Launch with `mvn javafx:run`. Check the three live choices and four Coming Soon entries. Resize to the supported minimum and scroll through several courts and a long queue.
2. In FIFO, fill ABCD and register EFGHIJ. Finish with either winner and verify EFGH on the court and IJABCD waiting. Reject an inconsistent score, then finish with a valid score or both scores blank. Repeat in Viewing Mode and use Undo with History open.
3. In WWLL, fill two courts with eight players. Finish one and check the separate pending winners and losers. Finish the second. Check that the completed court gets the earliest feasible four and that the first court remains empty until Fill Courts or another eligible fill event. Switch modes during a pending result and undo the switch.
4. Double-click or double-tap paddles on a court and in the queue. Search for a partner case-insensitively, including a duplicate display name. Confirm both link marks and test Manage Fixed Pair and Unfix Pair. Attempt conflicting fixed pairs and remove one member. Verify that Undo restores the relationship and that existing History still shows removed participants.
5. Physically drag a paddle within a court, between courts, into the queue head and tail, and from pending to an empty slot. Check edge scrolling and rejected stale drops. Confirm a same-court swap preserves the pending result and a valid cross-area move releases it. A manually vacated ready court should retain its hold until Resume Autofill.
6. In Winner Stays, complete a bottom-team win with existing waiters and confirm Team B stays in the bottom slots. Try four-player and five-player sessions. Set Win Limit to two, win twice with the same pair, and undo the second result. Start a match, switch algorithms or change the cap, then verify its original behavior and History entry.
7. Convert the [FIFO](M2_HANDOFF.md), [WWLL](M3_HANDOFF.md), and [Winner Stays](M4_HANDOFF.md) examples to JUnit. Include WWLL fault injection using a random source that fails once, partnership count cleanup on removal, bounds and stale-token rejections, and conservation across queue, courts and the buffer. Repeat with independently supplied original WWLL fixtures if available.

Core integration should review the state transition and API changes above. The UI owner should execute the physical drag, touch and viewport checks. QA owns formal tests, CI, MantisBT and independent acceptance. WWLL restart persistence remains open because the current application has no storage layer. The original 75-match fixture package is absent.

## Working-tree files

Modified production files

- `src/main/java/com/stackanddink/core/Match.java`
- `src/main/java/com/stackanddink/core/OpenPlaySession.java`
- `src/main/java/com/stackanddink/core/StackingMode.java`
- `src/main/java/com/stackanddink/desktop/PaddleView.java`
- `src/main/java/com/stackanddink/desktop/StackAndDinkApp.java`

Created production and development-check files

- `src/main/java/com/stackanddink/core/WwllScheduling.java`
- `scripts/LiveAlgorithmsSmoke.java`
- `scripts/LiveAlgorithmsGuiSmoke.java`
- `scripts/WwllPairingSmoke.java`

Created documentation

- `docs/development/LIVE_ALGORITHMS_PROGRESS.md`
- `docs/development/M2_PROGRESS.md`
- `docs/development/M2_ERROR_LOG.md`
- `docs/development/M2_HANDOFF.md`
- `docs/development/M3_PROGRESS.md`
- `docs/development/M3_ERROR_LOG.md`
- `docs/development/M3_HANDOFF.md`
- `docs/development/M4_PROGRESS.md`
- `docs/development/M4_ERROR_LOG.md`
- `docs/development/M4_HANDOFF.md`

Suggested commit messages

- M2 `feat(core): implement FIFO court rotation`
- M3 `feat(core): implement custom WWLL and partner selection`
- M4 `feat(core): implement winner-stays rotation`
