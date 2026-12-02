# Stack-N-Dink — Test Plan

## 1. Purpose & Scope

This Test Plan defines the quality assurance strategy, verified environment baseline, automated unit test suite, and manual GUI regression checklist for **Stack-N-Dink**, an offline-first JavaFX desktop application for managing pickleball open-play sessions.

### In Scope (Current `main` Implementation — Milestone 1, Live Algorithms & Scheduled Modes)
- **Session, Roster & Court Identity (`com.stackanddink.core.OpenPlaySession`):**
  - Unique session ID generation (`getSessionId()`), startup initialization (`withInitialCourt()`), and immutable `Snapshot` / `CourtView` records.
  - Player registration (`addPlayer(String)`, `addPlayers(List<String>)`), whitespace trimming, duplicate-name distinct `UUID` assignment, and empty/`null` name rejection.
  - Court creation (`addCourt()`), monotonic numbering, and guarded court removal (`removeCourt(int)`).
- **Autofill & Pause Hold:**
  - Automatic filling of empty courts in ascending court-number order once 4+ players wait, partial-court completion, and pause hold on manually vacated `READY` courts until `resumeAutofill(int)` or match completion.
- **Queue & Court Movement Guards:**
  - Front, middle, and tail queue insertions (`insertIntoQueue`), swaps across queue and court slots (`movePlayer`), and rejection of stale revisions, mismatched source `UUID`s, invalid indices, and edits to `PLAYING` courts.
- **Waiting Player Options:**
  - Waiting-queue-only rename (`renameWaitingPlayer`) and removal (`removeWaitingPlayer`) with `UUID` and position restoration on `undo()`.
- **Match Lifecycle, Live Algorithms & Scheduled Modes (`Match`, `StackingMode`, `WwllScheduling`, `SchedulePlan`, `ScheduleSearch`, `TournamentBracket`):**
  - Match start (`startMatch`), winner/score validation (`completeMatch`), duplicate completion rejection, match cancellation (`cancelMatch`), and immutable `Match.Result` history snapshots.
  - Live modes (`FIFO`, `Win-Win-Lose-Lose` with pending buffers, $N \bmod 4$ routing, fixed partner pairs, and atomic rollback on failure, and `Winner Stays` with configurable win limits).
  - Scheduled modes (`Rotating Partners`, `Fixed Partners / Round Robin`, and `Tournament`) requiring approved fixtures/brackets before starting a court, vs. `(Coming Soon)` mode guard (`Skill-Based Matchmaking`).
- **Bounded Atomic Undo:**
  - Single-transaction undo (`undo()`) across compound operations up to the 32-action limit.
- **Desktop UI Verification (`com.stackanddink.desktop`):**
  - Application startup (`mvn clean javafx:run`), `app.css` styling, native drag-and-drop with edge scrolling, waiting-paddle options menu, Viewing Mode, Schedule/Tournament dialogs, and the nonmodal Match History window.

### Out of Scope / Upcoming Modes
- All seven scheduling modes in `StackingMode` are now implemented and live/scheduled.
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
   - Verifies core session, autofill, movement, match lifecycle, live/scheduled mode guards, WWLL routing/rollback, and undo invariants without launching JavaFX.
   - Command: `mvn clean test`
2. **Standalone Development Smoke Checks (`scripts/`):**
   - Runs developer scenario scripts (`Milestone1Smoke.java`, `LiveAlgorithmsSmoke.java`, `WwllPairingSmoke.java`, `ScheduledAlgorithmsSmoke.java`) against compiled classes.
   - Command: `java --class-path target/classes scripts/ScheduledAlgorithmsSmoke.java`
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
| `TC-021` | `stackingMode_validatesLiveScheduledAndComingSoonModesAndRecordsModeAtMatchStart` | Normal / Guard | Verifies live modes (`FIFO`, `WIN_WIN_LOSE_LOSE`, `WINNER_STAYS`) start immediately; scheduled modes (`ROTATING_PARTNERS`, `ROUND_ROBIN`, `TOURNAMENT`) omit `(Coming Soon)` and require an approved fixture; all 7 modes are available without `(Coming Soon)`. | Automated (Passing) |
| `TC-022` | `undo_revertsAtomicTransactionsEnforcesLimitAndInvalidatesStaleRevisions` | Boundary / State | Undoes compound add+autofill and finish+return+autofill as single transactions, caps history at 32 frames, and increments revision. | Automated (Passing) |
| `TC-023` | `simulation_twentyFourGamesAcrossThreeCourtsConservesUniquePlayers` | Simulation / Stress | Executes 24 multi-court games rotating across all 3 live modes (`FIFO`, `WINNER_STAYS`, `WIN_WIN_LOSE_LOSE`) and verifies exact conservation of all 14 unique player `UUID`s across courts, queue, and pending buffer. | Automated (Passing) |
| `TC-024` | `fifoMode_returnsAllFourPlayersToQueueTailInSlotOrder` | Algorithm (`FIFO`) | Preserves incumbent waiter priority in slots 0-1 and returns all 4 completed-match players to the session via randomized queue tail return. | Automated (Passing) |
| `TC-025` | `winnerStaysMode_keepsWinnersUntilWinLimitReached` | Algorithm (`Winner Stays`) | Retains winning pair on court while rotating losers out until the configured `winnerStaysLimit` is reached, then rotates all 4 players off. | Automated (Passing) |
| `TC-026` | `wwllMode_holdsPendingGroupsAndRespectsFixedPartners` | Algorithm (`WWLL`) | Buffers first result for $N \bmod 4 = 0$, merges winners and losers after the second result, and pairs fixed partners on the same team. | Automated (Passing) |
| `TC-027` | `wwllMode_nMod4EqualsTwoAndOddRoster_routeImmediatelyWithoutPendingBuffer` | Algorithm (`WWLL`) | Verifies $N \bmod 4 = 2$ (6 players) and odd $N$ (5 players) route returning players immediately without holding a pending buffer. | Automated (Passing) |
| `TC-028` | `completeMatch_rollsBackStateAndHistoryWhenWwllRandomDrawThrows` | Regression (`M3-01`) | Injects an exception during WWLL odd-$N$ random tie-break draw and verifies full rollback of snapshot, history, pending buffer, and games-played counters. | Automated (Passing) |
| `TC-029` | `skillBasedMode_parsesRatingsAndUpdatesEstimatesAfterMatchResult` | Algorithm (`Skill-Based`) | Parses `Name - Rating` and `NR` lines via `registerPlayerLines`, initializes `NR` to session median, and updates ratings after `completeMatch`. | Automated (Passing) |
| `TC-030` | `scheduledAndTournamentModes_assignApprovedFixturesAndAdvanceChampion` | Scheduled / Tournament | Approves a `Rotating Partners` schedule and a `Tournament` bracket, locks lineups, and crowns the champion on completion. | Automated (Passing) |
| `TC-031` | `resetSession_clearsPlayersHistoryUndoAndRestoresDefaultCourt` | Session Reset | Resets players, match history, undo stack, and mode back to `FIFO` with Court 1 `AVAILABLE`. | Automated (Passing) |

---

## 5. Remaining Manual Device QA & Upcoming Mode Test Targets

- **Device & Touch QA (`docs/MILESTONE_1_HANDOFF.md` & `docs/development/M8_ERROR_LOG.md`):**
  - Long stationary edge-hold scrolling across multi-court and long-queue viewports.
  - Touch double-tap waiting-paddle options menu on a touch-capable Windows device.
  - Physical desktop interaction checks for `ScheduleDialog` (`Rotating Partners`, `Fixed Partners / Round Robin`) and `TournamentDialog` (`Tournament`).
- **Scheduled Mode & Remaining Mode Unit Tests:**
  - Dedicated JUnit 5 approval/dispatch tests for `SchedulePlan` (`Rotating Partners`, `Fixed Partners / Round Robin`) and `TournamentBracket` (`Tournament`), plus `Skill-Based Matchmaking` once implemented.