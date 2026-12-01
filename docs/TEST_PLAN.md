# Stack-N-Dink — Test Plan

## 1. Purpose & Scope

This Test Plan defines the quality assurance strategy, environment baseline, implemented test coverage, and planned future test cases for **Stack-N-Dink**, an offline-first JavaFX desktop application for managing pickleball open-play sessions.

### In Scope (Current Implementation)
* **Core Session Management (`com.stackanddink.core.OpenPlaySession`):**
  * Unique session ID generation (`getSessionId()`).
  * Player registration (`addPlayer(String)`), whitespace trimming, and empty/`null` name rejection.
  * Court creation (`addCourt()`), sequential numbering, and court removal (`removeCourt(int)`).
  * Immutability of returned player and court lists (`getPlayers()`, `getCourts()`).
* **Desktop UI Smoke Verification (`com.stackanddink.desktop`):**
  * Application startup (`mvn javafx:run`), CSS stylesheet loading (`app.css`), default Court 1 display, `+ Add Player` dialog flow, and `+ Add Court` / `×` removal controls.

### Out of Scope / Deferred Until Implemented
* Drag-and-drop paddle movement onto courts (`PaddleView` / `StackAndDinkApp` — visual placeholder only).
* Player-to-court assignment logic in `OpenPlaySession`.
* Queue ordering and rotation/stacking modes (`Win-Win-Lose-Lose`, `FIFO`, `Winner Stays`, `Rotating Partners`, `Skill-Based`, `Round Robin`, `Tournament` — UI preview dropdown only).
* Match history (`↶`) and offline audio announcements (`♫`) — currently disabled in UI.

---

## 2. Verified Test Environment Baseline

| Component | Verified Value |
| :--- | :--- |
| **Operating System** | Windows 11 (`amd64`) |
| **Java Runtime / Compiler** | Oracle JDK `24.0.2` (compiling with `<maven.compiler.release>21</maven.compiler.release>`) |
| **Build Tool** | Apache Maven `3.9.9` |
| **UI Framework** | OpenJFX (`javafx-controls`) `21.0.13` |
| **Test Framework** | JUnit Jupiter (`junit-jupiter`) `5.11.4` + `maven-surefire-plugin` `3.5.2` |
| **Active QA Branch** | `chore/testing-documentation` |

---

## 3. Testing Levels & Execution Commands

1. **Unit Testing (`src/test/java/com/stackanddink/core/`):**
   * Tests core business rules in isolation without launching JavaFX.
   * Command: `mvn clean test`
2. **Integration Testing (Planned):**
   * Verifies multi-step workflows across session, queue, court assignment, and controller/UI boundaries once queue and court-assignment methods are implemented on `feature/core-queue-management`.
3. **Regression Testing:**
   * Re-runs the full JUnit suite (`mvn clean test`) and manual smoke checks before merging pull requests into `main` to confirm new changes do not break existing player or court management.
4. **Manual UI Smoke Testing:**
   * Command: `mvn javafx:run`

---

## 4. Current Automated Test Cases (`OpenPlaySessionTest.java`)

| Test Case ID | JUnit Method Name | Category | Expected Outcome | Status |
| :--- | :--- | :--- | :--- | :--- |
| `TC-001` | `newSession_startsWithUniqueIdAndEmptyCollections` | Normal | Non-null unique session `UUID`; empty player and court lists. | Automated (Passing) |
| `TC-002` | `addPlayer_validNameWithWhitespace_trimsNameAndAssignsId` | Normal / Edge | Trims leading/trailing spaces (`"  Alice  "` -> `"Alice"`), assigns `UUID`, adds to session. | Automated (Passing) |
| `TC-003` | `addPlayer_duplicateNames_createsDistinctPlayersWithUniqueIds` | Edge | Accepts duplicate names and assigns distinct `UUID`s *(pending Core Dev confirmation)*. | Automated (Passing) |
| `TC-004` | `addPlayer_nullOrBlankName_throwsIllegalArgumentExceptionAndDoesNotModifySession` | Invalid Input | Throws `IllegalArgumentException("Player name cannot be empty.")` for `null`, `""`, and `"   "`; list remains empty. | Automated (Passing) |
| `TC-005` | `getPlayers_returnsUnmodifiableList` | Boundary | Attempting `.add(...)` on returned list throws `UnsupportedOperationException`. | Automated (Passing) |
| `TC-006` | `addCourt_assignsSequentialCourtNumbersStartingAtOne` | Normal | Creates Court `1`, then Court `2`, updating `getCourts().size()`. | Automated (Passing) |
| `TC-007` | `removeCourt_existingAndMissingCourts_updatesListAndContinuesNumbering` | Normal / Invalid | Returns `true` when removing Court `1`, `false` for Court `99`, and numbers next court `3`. | Automated (Passing) |
| `TC-008` | `getCourts_returnsUnmodifiableList` | Boundary | Attempting `.add(...)` on returned court list throws `UnsupportedOperationException`. | Automated (Passing) |

---

## 5. Planned Future Test Cases (Blocked on Feature Implementation)

* **`TC-009` (Queue Ordering):** Verify waiting queue order updates accurately when players join, leave, or re-queue.
* **`TC-010` (Court Assignment):** Verify assigning 4 players to a court removes/marks them from the waiting queue and prevents exceeding court capacity.
* **`TC-011` (Court Removal with Active Players):** Verify behavior when removing a court that currently has assigned players.
* **`TC-012` (Rotation / Stacking Modes):** Verify FIFO and Win-Win-Lose-Lose rotation rules once implemented in `com.stackanddink.core`.