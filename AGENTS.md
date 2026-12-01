# Stack-N-Dink development instructions

## Architecture

- Stack-N-Dink is an offline-first pickleball court and rotation app built with Java 21, JavaFX, and Maven. The current desktop prototype supports in-memory player registration and court management. The mode selector is a preview.
- `src/main/java/com/stackanddink/core` owns business rules and session state. Extend `OpenPlaySession` and the existing model where appropriate. Keep this package plain Java, free of JavaFX imports, properties, collections, and toolkit initialization.
- `src/main/java/com/stackanddink/desktop` owns JavaFX presentation and input. `StackAndDinkApp` renders the session and `PaddleView` renders paddles. Keep CSS and other desktop resources under `src/main/resources`. Render the queue and courts from core state after a successful command.

## Team roles and branch ownership

| Role | Responsibility | Branch ownership convention |
| --- | --- | --- |
| UI Developer | JavaFX interactions, rendering, and desktop resources | UI feature branches. `feature/javafx-bootstrap` is the merged prototype branch. |
| Core Developer / Integration Coordinator | Session state, scheduling, public core contracts, and integration coordination | Core feature branches such as `feature/core-queue-state`. Coordinates review and integration into `main`. |
| QA / Documentation Developer | Acceptance coverage, regression verification, and documentation | QA and documentation branches such as `test/*` and `docs/*`. |

`main` is the shared integration branch. Use the branch assigned to the task. Coordinate cross-role changes through the relevant owners and describe shared API changes in the pull request.

## Coding standards

- Make the smallest readable change that satisfies the task. Reuse existing models and logic. Preserve current registration, court controls, and public API behavior. For a justified API change, identify callers, explain the compatibility impact, and coordinate their updates.
- Use stable player UUIDs and court numbers, even when players have the same name. Keep session mutation in the core and expose immutable views. Preserve offline operation.

## Manual movement rules

These rules describe the intended behavior when manual movement is implemented.

- Registration adds a paddle to the queue tail. Each registered player occupies exactly one location across the ordered queue and court slots. Each doubles court has four stable slots.
- Move a player into an empty slot or return a player from a court to the queue tail. Preserve the relative order of other waiting players. Reordering targets a zero-based final queue index. An occupied destination requires an explicit swap, which exchanges the two occupied positions.
- Validate the player, expected source, destination, and bounds before mutation. A rejected command leaves state intact. Allow removal of empty courts and reject removal of occupied courts.

## Testing and approvals

- Put focused core tests under `src/test/java` and keep them runnable without JavaFX initialization. Cover successful transitions, invalid inputs, unchanged state on rejection, and player conservation across multiple courts. For UI changes, verify that startup, registration, and court controls still work.
- Run relevant Maven checks when the task permits writes. A read-only audit permits inspection of test sources, configuration, and existing evidence. Report what was run, observed, or left unverified.
- Ask before switching branches, committing, pushing, merging, rewriting history, or posting to a pull request unless the user has already authorized the action. Confirm breaking API changes and out-of-scope edits before proceeding. Keep read-only assignments free of writes, builds, and Git ref or index changes.
