# Stack-N-Dink — Test Plan

## 1. Purpose & Scope

This Test Plan defines the quality assurance strategy, verified environment baseline, automated unit test suite, and manual GUI regression checklist for **Stack-N-Dink**, an offline-first JavaFX desktop application for managing pickleball open-play sessions.

### In Scope (Milestone 1 Implementation)
- **Session, Roster & Court Identity (`com.stackanddink.core.OpenPlaySession`):**
  - Unique session ID generation (`getSessionId()`), startup initialization (`withInitialCourt()`), and immutable `Snapshot` / `CourtView` records.
  - Player registration (`addPlayer(String)`), whitespace trimming, duplicate-name distinct `UUID` assignment, and empty/`null` name rejection.
  - Court creation (`addCourt()`), monotonic numbering, and guarded court removal (`removeCourt(int)`).
- **Autofill & Pause Hold:**
  - Automatic filling of empty courts in ascending court-number order once 4+ players wait, partial-court completion, and pause hold on manually vacated `READY` courts until `resumeAutofill(int)` or match completion.
- **Queue & Court Movement Guards:**
  - Front, middle, and tail queue insertions (`insertIntoQueue`), swaps across queue and court slots (`movePlayer`), and rejection of stale revisions, mismatched source `UUID`s, invalid indices, and edits to `PLAYING` courts.
- **Waiting Player Options:**
  - Waiting-queue-only rename (`renameWaitingPlayer`) and removal (`removeWaitingPlayer`) with `UUID` and position restoration on `undo()`.
- **Match Lifecycle, Previews & History (`Match`, `StackingMode`):**
  - Match start (`startMatch`), winner/score validation (`completeMatch`), duplicate completion rejection, match cancellation (`cancelMatch`), slot-order queue return, `StackingMode` preview recording (`Coming Soon` labels), and immutable `Match.Result` history snapshots.
- **Bounded Atomic Undo:**
  - Single-transaction undo (`undo()`) across compound operations (registration + autofill, completion + return + autofill) up to the 32-action limit.
- **Desktop UI Verification (`com.stackanddink.desktop`):**
  - Application startup (`mvn clean javafx:run`), `app.css` styling, native drag-and-drop with edge scrolling, waiting-paddle options menu, Viewing Mode, and the nonmodal Match History window.

### Out of Scope / Planned for Milestone 2
- Mode-specific scheduling algorithms (`Win-Win-Lose-Lose`, `FIFO`, `Winner Stays`, `Rotating Partners`, `Skill-Based Matchmaking`, `Round Robin`, `Tournament` — tracked on `feature/stacking-algorithms`).
- Persistent local storage across application restarts.
- Offline audio announcements.

---

## 2. Verified Test Environment Baseline

| Component | Verified Value |
| :--- | :--- |
| **Operating System** | Windows 11 (`amd64`) |
| **Java Runtime / Compiler** | Oracle JDK `24.0.2` (compiling with `<maven.compiler.release>21</maven.compiler.release>`) |
| **Build Tool** | Apache Maven `3.9.9` |
| **UI Framework** | OpenJFX (`javafx-controls`) `21.0.13` |
| **Test Framework** | JUnit Jupiter (`junit-jupiter`) `5.11.4` + `maven-surefire-plugin` `3.5.2` |
| **CI Pipeline** | GitHub Actions (`.github/workflows/maven-test.yml` running `mvn clean test` on JDK 21) |
| **Bug Tracker** | MantisBT `2.29.0` (local XAMPP `8.3.37` instance + `docs/BUG_LOG.md` mirror) |

---

## 3. Testing Levels & Execution Commands

1. **Automated Unit & Simulation Testing (`src/test/java/com/stackanddink/core/`):**
   - Verifies core session, autofill, movement, match lifecycle, preview metadata, and undo invariants without launching JavaFX.
   - Command: `mvn clean test`
2. **Standalone Development Smoke Check (`scripts/Milestone1Smoke.java`):**
   - Runs the developer scenario script against compiled classes.
   - Command: `java --class-path target/classes scripts/Milestone1Smoke.java`
3. **Regression Testing:**
   - Executes `mvn clean test` automatically via GitHub Actions on every push and pull request targeting `main`, paired with manual UI smoke/regression checks before integration.
4. **Manual Desktop UI Verification:**
   - Command: `mvn clean javafx:run`

---

## 4. Automated JUnit 5 Test Cases (`OpenPlaySessionTest.java`)

| Test Case ID | JUnit Method Name | Category | Expected Outcome | Status |
| :--- | :--- | :--- | :--- | :--- |
| `TC-001` | `newSession_startsWithUniqueIdAndEmptyCollections` | Normal | Non-null unique session `UUID`; empty player and court lists. | Automated (Passing) |
| `TC-002` | `addPlayer_validNameWithWhitespace_trimsNameAndAssignsId` | Normal / Edge | Trims leading/trailing spaces (`"  Alice  "` -> `"Alice"`), assigns `UUID`, adds to session. | Automated (Passing) |
| `TC-003` | `addPlayer_duplicateNames_createsDistinctPlayersWithUniqueIds` | Edge | Accepts duplicate names and assigns distinct `UUID`s. | Automated (Passing) |
| `TC-004` | `addPlayer_nullOrBlankName_throwsIllegalArgumentExceptionAndDoesNotModifySession` | Invalid Input | Throws `IllegalArgumentException("Player name cannot be empty.")` for `null`, `""`, and `"   "`; list remains empty. | Automated (Passing) |
| `TC-005` | `getPlayers_returnsUnmodifiableList` | Boundary | Attempting `.add(...)` on returned list throws `UnsupportedOperationException`. | Automated (Passing) |
| `TC-006` | `addCourt_assignsSequentialCourtNumbersStartingAtOne` | Normal | Creates Court `1`, then Court `2`, updating `getCourts().size()`. | Automated (Passing) |
| `TC-007` | `removeCourt_existingAndMissingCourts_updatesListAndContinuesNumbering` | Normal / Invalid | Returns `true` when removing empty Court `1`, `false` for Court `99`, and numbers next court `3`. | Automated (Passing) |
| `TC-008` | `getCourts_returnsUnmodifiableList` | Boundary | Attempting `.add(...)` on returned court list throws `UnsupportedOperationException`. | Automated (Passing) |
| `TC-009` | `withInitialCourt_opensCourtOneWithoutCreatingUndoHistory` | Normal | Startup session opens Court `1` (`AVAILABLE`) with `canUndo() == false` and `undo() == false`. | Automated (Passing) |
| `TC-010` | `snapshot_isImmutableAndPreservedAcrossMutationsAndUndo` | Boundary / Integrity | Snapshot collections reject mutation and retain original names/slots across renames, moves, and undo. | Automated (Passing) |
| `TC-011` | `autofill_requiresFourPlayersForEmptyCourtAndFillsAscendingCourts` | Normal | Holds fewer than 4 waiting players in queue, fills Court `1` at 4 players, fills Court `2` at 8 players, leaves 9th waiting. | Automated (Passing) |
| `TC-012` | `autofill_fillsOnlyEmptySlotsOfEligiblePartialCourt` | Normal / Edge | Preserves manually placed player in slot 2 and fills only empty slots `0`, `1`, `3` from queue head. | Automated (Passing) |
| `TC-013` | `autofillPauseHold_persistsAcrossRegistrationNewCourtAndOtherCourtResultUntilResumed` | Edge / State | Vacating a `READY` slot sets `autofillPaused` across late arrivals, new courts, and other court completions until `resumeAutofill(1)`; `undo()` restores pause. | Automated (Passing) |
| `TC-014` | `insertIntoQueue_supportsFirstMiddleAndLastGaps` | Normal / Boundary | Accurately reorders waiting queue when inserting at gap `0` (front), middle gap, and tail gap. | Automated (Passing) |
| `TC-015` | `movePlayer_supportsSwapsAcrossQueueAndCourtPositions` | Normal | Exchanges player positions for waiting-pair, same-court, cross-court, and queue-to-occupied-court swaps. | Automated (Passing) |
| `TC-016` | `movementGuards_rejectInvalidOrPlayingCourtMovesWithoutMutatingSnapshot` | Invalid Input / Guard | Rejects stale revisions, wrong source `UUID`s, out-of-bounds queue gaps, and moves touching `PLAYING` courts with zero state mutation. | Automated (Passing) |
| `TC-017` | `waitingPlayerOptions_renameAndRemoveValidateWaitingStatusAndRestoreOnUndo` | Normal / Guard | Rejects rename/remove for on-court players; renames waiting players in place; restores removed player `UUID`, name, and index on `undo()`. | Automated (Passing) |
| `TC-018` | `removeCourt_rejectsOccupiedAndPlayingCourtsAndPreservesMonotonicNumbersAfterUndo` | Guard / Boundary | Returns `false` when removing `READY` or `PLAYING` courts; restores empty court on `undo()` while keeping monotonic numbering. | Automated (Passing) |
| `TC-019` | `matchLifecycle_validatesReadyStateTeamsScoresAndDuplicateCompletion` | Normal / Invalid | Blocks starting non-ready courts; verifies Team A (`0..1`) vs Team B (`2..3`); rejects null winner, negative/tied/contradictory scores, and duplicate completion. | Automated (Passing) |
| `TC-020` | `matchCompletionAndCancellation_returnPlayersInSlotOrderAndPreserveHistorySnapshots` | Normal / Integrity | `cancelMatch` returns court to `READY` without history; `completeMatch` supports scoreless finish, returns players in slot order, and preserves historical names after later rename. | Automated (Passing) |
| `TC-021` | `stackingMode_recordsPreviewAtStartAcrossAllModesWithoutChangingTemporaryReturn` | Normal / Compatibility | Verifies all 7 `StackingMode` labels end with `(Coming Soon)`, records mode at match start across mid-game toggles, and uses slot-order temporary return. | Automated (Passing) |
| `TC-022` | `undo_revertsAtomicTransactionsEnforcesLimitAndInvalidatesStaleRevisions` | Boundary / State | Undoes compound add+autofill and finish+return+autofill as single transactions, caps history at 32 frames, and increments revision. | Automated (Passing) |
| `TC-023` | `simulation_twentyFourGamesAcrossThreeCourtsConservesUniquePlayers` | Simulation / Stress | Executes 24 multi-court games with interleaved completions and verifies exact conservation of all 14 unique player `UUID`s after every step. | Automated (Passing) |

---

## 5. Remaining Manual Device QA & Milestone 2 Test Targets

- **Device & Touch QA (`docs/MILESTONE_1_HANDOFF.md` checklist):**
  - Long stationary edge-hold scrolling across multi-court and long-queue viewports.
  - Touch double-tap waiting-paddle options menu on a touch-capable Windows device.
  - End-to-end native dialog checks for rename, confirmed removal, contradictory score rejection, Viewing Mode toggle during active games, and live Match History window refresh on `undo()`.
- **Milestone 2 Stacking Algorithm Tests (`feature/stacking-algorithms`):**
  - Unit tests verifying mode-specific return and pairing rules once approved requirements and implementations land for `Win-Win-Lose-Lose`, `FIFO`, `Winner Stays`, `Rotating Partners`, `Skill-Based Matchmaking`, `Round Robin`, and `Tournament`.