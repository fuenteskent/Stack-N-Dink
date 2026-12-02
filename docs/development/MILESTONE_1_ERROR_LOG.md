# Milestone 1 development error log

## DEV-M1-001 — Maven default local repository unavailable

- Date and milestone — December 1, 2026, baseline and M1.10.
- Category and message — Build environment. `Could not create local repository at C:\.m2\repository`.
- Reproduction — Run `mvn -B -o compile` in the workspace shell. Expected Maven to compile the baseline. Maven exited 1 before loading the project.
- Affected classes and methods — None. Maven failed during repository initialization.
- Root cause — The launcher resolves the default repository to an inaccessible root-level profile path in this shell.
- Fix and verification — Pointed Maven at the existing user cache and selected the process-local resolver lock factory and static mapper. The user cache otherwise failed on its read-only `.locks` directory with `Could not open file channel for 'NamedLockKey…'`. Offline `compile` exited 0 with the override.
- Suggested regression check — Run the Maven lifecycle using the documented repository path on the development host.
- Remaining risk — A new environment still needs a usable local Maven repository.
- Status — Fixed by developer.

## DEV-M1-003 — Maven verify could not resolve the packaging plugin offline

- Date and milestone — December 1, 2026, M1.10.
- Category and message — Build environment. `Plugin org.apache.maven.plugins:maven-jar-plugin:jar:3.5.1 or one of its dependencies could not be resolved`.
- Reproduction — Run the Maven 3.10.0 lifecycle offline using the existing local cache. `clean test` exited 0 with no tests, while `clean verify` stopped during packaging plugin resolution.
- Affected classes and methods — None. Maven failed before executing verification.
- Root cause — The lifecycle's default JAR plugin was missing from the offline cache.
- Fix and verification — Used an approved Maven Central run with a temporary local repository. `clean verify` exited 0 and wrote `target/stack-n-dink-0.1.0-SNAPSHOT.jar`.
- Suggested regression check — Run `mvn clean verify` with the complete cache.
- Remaining risk — A fresh cache requires Maven Central for the first build.
- Status — Fixed by developer.

## DEV-M1-002 — Sandboxed clean compilation could not close a JavaFX archive

- Date and milestone — December 1, 2026, M1.1 and M1.10.
- Category and message — Compilation environment. `Fatal error compiling: …javafx-controls-21.0.13-win.jar`.
- Reproduction — Run offline `clean compile -e` with the alternate cache and process-local resolver locks. Expected successful compilation. The clean compile consistently failed in the sandbox even when an incremental compile subsequently reported classes up to date.
- Affected classes and methods — No source location or method was identified.
- Root cause — The stack trace shows `AccessDeniedException` in Windows path resolution while javac closes its archive filesystem under the sandbox.
- Fix and verification — Ran the same offline clean command with approval outside the sandbox. Maven recompiled all seven sources and exited 0.
- Suggested regression check — Run clean compilation and verification from the alternate cache to rule out incremental-build artifacts.
- Remaining risk — The temporary cache also triggered sandboxed ZIP path cleanup errors. The final clean build ran with approval outside the sandbox.
- Status — Fixed by developer.

## DEV-M1-004 — GUI smoke driver fired a modal command during a JavaFX pulse

- Date and milestone — December 1, 2026, M1.10.
- Category and message — Verification harness. `IllegalStateException: showAndWait is not allowed during animation or layout processing`.
- Reproduction — Run the temporary JavaFX driver and invoke Add Player directly inside a `PauseTransition` callback. Expected the driver to open the registration dialog. JavaFX rejected the nested event loop.
- Affected classes and methods — Temporary `Milestone1FxSmoke.later` and `dialogWhile`, reaching `StackAndDinkApp.promptAddPlayer`.
- Root cause — The driver fires a control action from animation processing, unlike a regular input event.
- Fix and verification — Deferred driver actions with `Platform.runLater`. Registration, autofill, Viewing Mode, start, scoreless finish, History, Undo, and cancellation passed in the next GUI run.
- Suggested regression check — Exercise registration through the real control action on the application event queue.
- Remaining risk — Native drag verification is tracked separately.
- Status — Fixed by developer.

## DEV-M1-005 — Native court-to-queue drag smoke check failed

- Date and milestone — December 1, 2026, M1.3 and M1.10.
- Category and message — GUI verification. `AssertionError: native court-to-queue drag`.
- Reproduction — Start the desktop smoke session, register six players, cancel a match so its court is ready, and drag the first court paddle into the trailing waiting-queue gap with JavaFX Robot.
- Expected and actual — Expected the waiting count to increment from two to three and the court to pause autofill. The driver did not observe this transition.
- Affected classes and methods — `StackAndDinkApp.wireDrag`, `wireDrop`, and the temporary GUI driver's `dragToWaiting` check are under investigation.
- Root cause — JavaFX Robot produced no mouse press or drag event in the first launch context. The exact OS input restriction was not verified.
- Fix and verification — Switched to a visible desktop Java process and the Windows app driver. A native drop from Court 1 to the queue produced a vacant slot, `WAITING FOR PLAYERS`, `WAITING QUEUE (3)`, and Resume Autofill. Dragging the player back restored `READY` and a waiting count of two.
- Suggested regression check — Drag from a ready court to the queue tail and confirm the count, vacancy, and Resume Autofill command.
- Remaining risk — Touch gestures still need device QA.
- Status — Fixed by developer.

## DEV-M1-006 — Fixed-size cards could make cross-court drag destinations unreachable

- Date and milestone — December 1, 2026, M1.3 and M1.10.
- Category and message — GUI interaction gap. No exception. The seeded window showed a vertical scrollbar and only part of the first fixed-size court card.
- Reproduction — Open an organizer window at roughly 950 × 840 with multiple courts. The next court is below the visible court viewport. Inspect the drag handlers and scroll configuration.
- Expected and actual — Dragging a paddle should let the organizer reach another court or a queue gap outside the viewport. The drag implementation could only pick visible targets and owned no edge scrolling.
- Affected classes and methods — `StackAndDinkApp.start`, `buildQueuePanel`, `wireDrag`, and `wireDrop`.
- Root cause — Static scroll panes offered normal navigation but had no drag-aware scrolling.
- Fix and verification — Added a drag-driven scroll timer and an immediate step when the pointer enters either viewport edge. Native drags advanced both viewports. The observed vertical value moved from 0 to 0.02198 and the horizontal value moved to 0.03419. Screenshots confirmed both offsets.
- Suggested regression check — Hold a dragged paddle at a viewport edge until an offscreen court or queue gap becomes visible, then drop and verify one authoritative move.
- Remaining risk — Holding the pointer stationary through a long scroll still needs a QA check. The first cross-court gesture exposed a separate panning conflict.
- Status — Fixed by developer.

## DEV-M1-008 — Pointer panning competed with a native paddle drag

- Date and milestone — December 1, 2026, M1.3 and M1.10.
- Category and message — GUI interaction. No exception. A cross-court drag shifted the court viewport back near the first court and failed to swap the selected players.
- Reproduction — Ready two courts, scroll to show Court 1's bottom team and Court 2's top team at once, then drag from Court 1's bottom-left paddle down onto Court 2's top-left paddle.
- Expected and actual — Both identities should exchange slots. Instead, the view moved approximately the distance of the gesture in the opposite direction, and the native drop no longer hit a court slot.
- Affected classes and methods — `StackAndDinkApp.start` and `buildQueuePanel`.
- Root cause — The existing scroll panes had pointer panning enabled while the same pointer gesture was also eligible for native paddle drag.
- Fix and verification — Removed pointer panning from both scroll panes. The final clean build passed. A native wheel scroll put adjacent slots in view, and the subsequent drag exchanged Cam and Eli. Court snapshots showed Court 1 `[Ari, Bea, Eli, Dee]` and Court 2 `[Cam, Flo, Gia, Hana]`. A native waiting-to-court swap and a waiting-pair swap also succeeded.
- Suggested regression check — Repeat the adjacent-court swap with both destination and source visible, then verify positions and ordinary scrolling.
- Remaining risk — Extended edge-hold and touch checks remain with device QA.
- Status — Fixed by developer.

## DEV-M1-007 — Final verification command rejected by automatic approval review

- Date and milestone — December 1, 2026, M1.10.
- Category and message — Tool approval. The automatic reviewer rejected the Maven command because it treated the earlier read-only audit restriction as active for the current development assignment.
- Reproduction — Request the three offline Maven lifecycle phases and the development smoke on the updated drag-scrolling build.
- Expected and actual — The current development specification authorizes builds and names all three Maven commands. This attempt did not launch a process.
- Affected classes and methods — None. The latest JavaFX build was not verified by this attempt.
- Root cause — Approval review reported a conflict with the earlier audit instructions.
- Fix and verification — Rechecked the approved branch and supplied the current build authorization on the reviewed retry. The retry was allowed. The last clean compile, test, and verify and the standalone smoke completed successfully after the panning fix.
- Suggested regression check — Rerun all three phases on the final source and verify the standalone smoke output.
- Remaining risk — None observed for the final development build.
- Status — Fixed by developer.
# Core usability evidence from December 2, 2026

## Baseline FIFO slot-order failures

- Role 2 ran `mvn clean verify` on clean commit `f59cad2`. Of 28 tests, 26 passed and two failed, with zero errors and zero skipped.
- Failures occurred at `OpenPlaySessionTest.java:553` and `:715`. Both assertions expect a particular return slot order after FIFO completion. The approved M2 shuffle can produce any permutation of the finishers. The existing [FIFO incident and QA correction](M5_ERROR_LOG.md#baseline-verification-incident--fifo-assertions-2026-12-02) still apply.
- Role 3 owns formal test changes. Preserve queue priority, returned player membership, scoring, and history assertions. Production FIFO behavior follows the approved shuffle.

## DEV-M1-009 — Full courts require a manual lifecycle transition

- Reproduce on `f59cad2` by adding a court and registering four FIFO players. The court reports `READY`, the organizer must press Start Game, and its paddles become unavailable for editing. WWLL has a separate ready-match shortcut.
- The session should expose an active match with the current lineup as soon as the court fills. The root cause was that `OpenPlaySession.startMatch` owned match creation, while the desktop drag and status controls relied on the manually started state.
- Role 2 moved activation into the session transaction and clears the previous match when its lineup changes. `StackAndDinkApp` now renders Finish Game and wires organizer paddle movement regardless of active match status. For planned modes, the core checks that the two displayed teams still match the fixture before creating an official match.
- Status — Fixed in development. The baseline required Start Game for four FIFO players. `CoreUsabilitySmoke.java` verified immediate activation at four players, stale result rejection after swaps, manual holds, Undo, and an edited scheduled fixture. Synthetic JavaFX verified Finish Game and active-court player options. The physical Windows interactions remain unverified.

## DEV-M1-010 — Older lifecycle expectations in formal verification

- Reproduce with `mvn clean test` or `mvn clean verify` on this refinement. Both ran 28 tests, with 18 passing, ten failing, zero errors and zero skipped. `clean compile` passed. The two original FIFO test methods remain affected, and the lifecycle test now stops earlier at its expected READY state.
- Root cause — The first failing assertions still require READY on a full court, explicit start before capturing a mode, cancellation returning to READY, a playing-court movement restriction, or fixed FIFO return slots.
- Role 2 verified current behavior through the core and JavaFX developer checks. Role 3 owns the formal updates. The [handoff](../MILESTONE_1_HANDOFF.md#verification-and-qa-changes) lists the exact assertion locations and replacements. Maven verify remains red.
