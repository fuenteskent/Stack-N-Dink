# STACK N DINK — MASTER IMPLEMENTATION PROMPT: WWLL WITH INTELLIGENT PARTNER ROTATION AND FIXED PAIRS

## 1. PROJECT OBJECTIVE

Implement the following custom Win-Win-Lose-Lose (WWLL) stacking algorithm in my existing Stack N Dink Java application.

This algorithm is based on the working Stack N Dink v1.5.0 implementation.

The system must support:

- Automatic WWLL paddle stacking.
- Intelligent partner rotation.
- Minimization of repeated partnerships.
- Random selection between equally optimal pairings.
- Optional fixed partners.
- Multiple courts.
- Dynamic player counts.
- Manual paddle rearrangement.
- Automatic court assignment.
- Individual games-played tracking.
- Undo and state restoration.

Inspect the existing Java project, architecture, classes, data models, controllers, and tests before implementing anything.

Reuse existing functionality wherever possible. If a partner-selection algorithm already exists, inspect and adapt it to satisfy the specifications below.

Do not unnecessarily rebuild the application, redesign its interface, or introduce unrelated functionality.

Most importantly, understand that WWLL stacking and partner selection are TWO SEPARATE ALGORITHMS that must cooperate.

**WWLL determines WHICH FOUR PLAYERS should play together. Partner selection determines HOW those four players are divided into two teams.**

Do not confuse these responsibilities.

---

## 2. FUNDAMENTAL DEFINITIONS

Each letter represents ONE individual player or paddle.

Examples:

- A = one player.
- AB = two players forming a doubles team.
- AB CD = four players forming a complete match.
- ABEF = four individual players belonging to one eligible stack.

A stack contains up to four individual paddles.

A complete stack contains exactly four players.

A complete court has four player positions:

```
TOP TEAM:       Position 0, Position 1
BOTTOM TEAM:    Position 2, Position 3
```

N represents the total number of active players in the session, including:

- Players currently assigned to courts.
- Players in the waiting queue.
- Players temporarily held in the pending WWLL result buffer.

Do not calculate N using only the waiting queue.

Every active player must exist in exactly one location.

A player must never simultaneously exist in a court, the waiting queue, or the pending buffer.

---

## 3. UNIVERSAL WWLL RULES

The following rules apply regardless of player count:

1. All four players leave their court after every completed match.
2. Winning does not mean staying on the court.
3. Existing waiting players retain their queue priority.
4. Returning players are placed behind existing waiting players according to the applicable WWLL rules.
5. Winners do not automatically jump to the front of the entire queue.
6. Courts automatically refill using eligible waiting players.
7. Different courts may finish in any order.
8. Results are processed in the actual order they are confirmed.
9. Completing a match must not rearrange players on other courts.
10. Match counters increase only when a match is completed.
11. Partners are not permanently fixed by default.
12. Partner selection occurs only when a complete four-player court assignment can be formed.
13. Incomplete waiting stacks must not be prematurely randomized.
14. Fixed partners are an explicit user-controlled exception to normal partner rotation.

Never replace this algorithm with conventional winner-stays-on-court pickleball.

---

## 4. REQUIRED DATA MODELS

### Player

Every player must have:

```java
Player {
    playerId
    name
    gamesPlayed
    partnerCounts
    fixedPartnerId
}
```

Suggested Java types:

```java
UUID playerId;
String name;
int gamesPlayed;
Map<UUID, Integer> partnerCounts;
UUID fixedPartnerId;
```

Adapt these types to the existing project rather than replacing its established player IDs unnecessarily.

Requirements:

- Every player ID is unique and stable.
- Duplicate player names must not cause identity conflicts.
- gamesPlayed starts at zero.
- partnerCounts records the number of completed games played alongside each other player.
- Missing partnership history means zero previous partnerships.
- fixedPartnerId is null when the player has no fixed partner.
- Partnership history is based on player IDs, not names.

### Court

Each court must contain:

```java
Court {
    courtId
    fourPlayerSlots
    roundId
}
```

The four slots represent the current individual player positions.

Positions 0 and 1 form the top team.

Positions 2 and 3 form the bottom team.

roundId or an equivalent match identifier must prevent stale winner-selection dialogs from completing a different match.

### Waiting queue

Maintain an ordered collection of individual player IDs.

```java
List<UUID> waitingQueue;
```

Do not permanently represent the waiting queue as fixed Team objects.

The interface may visually group consecutive players into stacks of four, but these visual groups are not permanent partnerships.

### Pending WWLL result

Maintain one GLOBAL pending-result buffer for the entire session:

```java
PendingResult {
    twoWinningPlayerIds
    twoLosingPlayerIds
}
```

This buffer must not belong to a specific court.

Results from different courts can be combined.

Pending players must not also appear inside the match-eligible waiting queue.

### Session state

The complete gameplay state must include:

- All active players.
- All courts and their player positions.
- Waiting queue.
- Pending WWLL result.
- Individual games-played counters.
- Partnership-history counters.
- Fixed-partner relationships.
- Current match identifiers.

Undo must restore all of these together.

---

## 5. WWLL RESULT ROUTING

First implement or preserve the existing WWLL result-routing algorithm.

This algorithm must remain independent from the partner-selection algorithm.

Determine the applicable rule using:

```java
int remainder = activePlayerCount % 4;
```

There are three cases.

### CASE A — N % 4 == 0

Examples: 4, 8, 12, 16, 20, 24 players.

Combine the winning pairs and losing pairs from two completed matches.

The first result is temporarily buffered.

Example:

```
Match 1:
AB vs CD

Winner: AB
Loser: CD
```

All four players leave the court.

Store:

```
Pending winners: AB
Pending losers: CD
```

Do not immediately place ABCD into the eligible waiting queue.

Existing waiting players may continue playing while this result remains pending.

Next:

```
Match 2:
EF vs GH

Winner: EF
Loser: GH
```

Combine the two results:

```
Winner stack: ABEF
Loser stack: CDGH
```

Append the players to the END of the existing waiting queue in this exact order:

```
Previous waiting players
A B E F
C D G H
```

Then clear the pending buffer.

The two matches may have been completed on the same court or on different courts.

Pseudocode:

```text
IF pendingResult does not exist:

    pendingResult.winners = currentWinners
    pendingResult.losers = currentLosers

    Do not add those four players
    to the eligible waiting queue yet.

ELSE:

    Append pendingResult.winners
    Append currentWinners
    Append pendingResult.losers
    Append currentLosers

    Clear pendingResult
```

The order of the four players within each new group is the raw WWLL queue order.

It is NOT their final team assignment.

When ABEF eventually becomes eligible for a court, the partner-selection algorithm may produce:

```
AB vs EF
AE vs BF
AF vs BE
```

All three combinations retain the same four winner-stack members.

The same process independently applies to CDGH.

Do not randomly exchange players between the winner stack and loser stack.

The only exception is an explicit fixed-partner constraint that requires reuniting partners across queue boundaries.

### CASE B — N % 4 == 2

Examples: 6, 10, 14, 18, 22 players.

Do not use the two-result pending buffer.

Immediately append the winning pair followed by the losing pair behind existing waiting players.

Example with 10 players:

```
Initial:

Court:
AB vs CD

Waiting:
EF GH
IJ
```

AB wins.

All four players leave the court.

Before automatic refill:

```
EF GH
IJ AB
CD
```

The first complete eligible stack is EFGH.

Run the partner-selection algorithm on EFGH when assigning it to the court.

Possible assignments:

```
EF vs GH
EG vs FH
EH vs FG
```

After assigning those four players, the remaining queue is:

```
IJ AB
CD
```

I, J, A, and B remain the next four eligible waiting players.

When they are assigned to a court, evaluate:

```
IJ vs AB
IA vs JB
IB vs JA
```

Choose the optimal combination using partnership history.

Do not assume that IJ or AB must remain permanent teammates.

Pseudocode:

```text
Append Winner 1
Append Winner 2
Append Loser 1
Append Loser 2

Preserve existing waiting order.
Do not shuffle incomplete stacks.
```

The same rule applies whenever N modulo 4 equals 2.

### CASE C — N % 4 == 1 OR N % 4 == 3

Examples: 5, 7, 9, 11, 13, 15, 17 players.

Preserve the original individual games-played fairness mechanism.

After completing a match:

1. Increment gamesPlayed for all four participants.
2. Identify the two winners.
3. Compare gamesPlayed between those TWO WINNERS ONLY.
4. Select the winner with fewer completed games.
5. If both are equal, randomly select one.
6. Preserve the original relative order of the two losing players.
7. Append the selected winner, both losers, then the remaining winner.

Pseudocode:

```text
IF WinnerA.gamesPlayed < WinnerB.gamesPlayed:

    selectedWinner = WinnerA
    remainingWinner = WinnerB

ELSE IF WinnerB.gamesPlayed < WinnerA.gamesPlayed:

    selectedWinner = WinnerB
    remainingWinner = WinnerA

ELSE:

    Randomly choose one winner
    The other becomes remainingWinner

Append selectedWinner
Append Loser1
Append Loser2
Append remainingWinner
```

Example with 11 players:

```
Court:
AB vs CD

Waiting:
EF GH
IJ K
```

AB wins.

Assume A has fewer games played than B, or A is selected by random tie-breaking.

The resulting queue before refill is:

```
EF GH
IJ KA
CD B
```

The exact individual order is:

```
E F G H I J K A C D B
```

The next eligible stack is EFGH.

When IJKA eventually becomes eligible for a court, evaluate its three possible partner combinations.

Do not fix IJ or KA as permanent partners.

Important restrictions:

- Do not sort the entire queue by gamesPlayed.
- Do not compare the losing players' match counts.
- Do not use partnership history to decide which individual winner gets priority in the odd-player routing rule.
- Do not reorder existing waiting players.
- Do not use cumulative wins or win percentages.

The games-played comparison is used only for choosing which winning individual returns first in the odd-player WWLL algorithm.

Partnership history is used separately when creating a full doubles match.

---

## 6. INTELLIGENT PARTNER-SELECTION ALGORITHM

This replaces the old default fixed-team behavior.

The objective is to minimize repeated partnerships without unnecessarily changing the membership of the next eligible stack.

### When to execute

Run partner selection when:

- An empty court receives four eligible players.
- An incomplete court can be completed using eligible waiting players.
- A finished court receives its next full lineup.
- An automatic Fill Court operation produces a complete lineup.

Do not execute partner selection every time a player is appended to the queue.

Do not shuffle a stack containing only one, two, or three eligible players.

Do not repeatedly reshuffle a court that already contains four players.

Do not perform randomization simply because the interface refreshes or the display mode changes.

### Possible team partitions

Given four distinct eligible players:

```
A B C D
```

There are exactly THREE unique doubles partitions:

```
Option 1: AB vs CD
Option 2: AC vs BD
Option 3: AD vs BC
```

Do not randomly generate arbitrary permutations until an acceptable result appears.

Evaluate all three partitions explicitly.

This guarantees that the algorithm considers every possible partner combination within the four-player group.

### Partnership-history function

Define:

```text
H(A, B) =
Number of completed matches
in which A and B were teammates.
```

The relationship is symmetric:

```text
H(A, B) == H(B, A)
```

This counts games played as PARTNERS, not games played as opponents.

### Primary scoring criterion

For each valid partition:

```text
totalRepeatScore =
    H(Team1Player1, Team1Player2)
    +
    H(Team2Player1, Team2Player2)
```

Choose the partition with the smallest totalRepeatScore.

This considers the partnership histories of all four players, rather than greedily choosing only one player's preferred partner.

### Secondary scoring criterion

If multiple partitions have the same minimum totalRepeatScore, calculate:

```text
worstRepeatScore =
    max(
        H(Team1Player1, Team1Player2),
        H(Team2Player1, Team2Player2)
    )
```

Choose the partition with the smallest worstRepeatScore.

This prevents unnecessarily concentrating all repeated partnerships into one team when a more balanced combination has the same total score.

### Final tie-breaking

If multiple partitions remain equally optimal after both scoring criteria:

Randomly select one of those equally optimal partitions.

Every equally optimal partition must have an opportunity to be selected.

Production gameplay uses real random tie-breaking.

Automated tests must support an injected deterministic random source.

### Priority order

```text
1. Satisfy fixed-partner constraints.

2. Minimize total previous partnership count.

3. Minimize the highest individual team repeat count.

4. Randomly select among remaining equal candidates.
```

Never randomly choose an inferior partition when a better valid partition exists.

### Example 1 — Basic partner rotation

Four players:

```
A B E F
```

Partnership history:

```
AB = 2
EF = 2

AE = 1
BF = 1

AF = 0
BE = 0
```

Evaluate:

| Partition | Total repeat score | Worst repeat score |
|---|---:|---:|
| AB vs EF | 4 | 2 |
| AE vs BF | 2 | 1 |
| AF vs BE | 0 | 0 |

Correct result:

```
AF vs BE
```

A partners with F because they have never played together, and B partners with E for the same reason.

### Example 2 — Secondary fairness criterion

```
AB = 0
CD = 4

AC = 2
BD = 2

AD = 3
BC = 3
```

Evaluate:

```
AB vs CD:
Total = 4
Worst = 4

AC vs BD:
Total = 4
Worst = 2

AD vs BC:
Total = 6
Worst = 3
```

Correct result:

```
AC vs BD
```

The total repeat count is tied with AB vs CD, but AC vs BD distributes repeated partnerships more evenly.

### Example 3 — No partnership history

If all partnership histories equal zero:

```
AB vs CD
AC vs BD
AD vs BC
```

All three are equally optimal.

Randomly select one.

This applies to newly added players and initial automatic court assignments as well.

### Complete pseudocode

```text
FUNCTION choosePartners(fourPlayers, partnershipHistory, fixedPairs, rng):

    Require exactly four distinct active players.

    A, B, C, D = fourPlayers

    candidates = [
        [A, B, C, D],
        [A, C, B, D],
        [A, D, B, C]
    ]

    validCandidates = []

    FOR each candidate:

        IF candidate violates any fixed partnership:
            Skip candidate

        firstTeamCount =
            H(candidate[0], candidate[1])

        secondTeamCount =
            H(candidate[2], candidate[3])

        total =
            firstTeamCount + secondTeamCount

        worst =
            max(firstTeamCount, secondTeamCount)

        Add candidate with total and worst scores

    IF validCandidates is empty:
        Return no valid assignment

    minTotal = smallest total score

    Keep candidates whose total equals minTotal

    minWorst = smallest worst score
               among remaining candidates

    Keep candidates whose worst equals minWorst

    IF exactly one candidate remains:
        Return that candidate

    ELSE:
        Randomly select one remaining candidate
```

The returned four positions directly represent the two final teams.

Do not modify the selected partition afterward in a way that changes its partnerships.

For exact reference parity, preserve the candidate order shown above.

The implementation keeps A in position 0 and evaluates its three possible teammates. It does not separately randomize court sides.

---

## 7. PARTNERSHIP-HISTORY RECORDING

Partnership history must be updated only after a successfully completed match.

Example:

```
Court:
AF vs BE
```

Regardless of who wins:

```
gamesPlayed[A] += 1
gamesPlayed[F] += 1
gamesPlayed[B] += 1
gamesPlayed[E] += 1

H(A, F) += 1
H(F, A) += 1

H(B, E) += 1
H(E, B) += 1
```

If using one canonical unordered pair as the key, increment each canonical pair only once instead of storing two symmetric entries.

Do not accidentally double-count partnerships.

Record the ACTUAL partners who played the completed match, including any manual rearrangement that occurred before completion.

Do not increment partnership counts when:

- Players join a court.
- Players enter the queue.
- Players become fixed partners.
- Players are manually swapped.
- Players are dragged between courts.
- A match is canceled.
- A court is removed.
- The interface refreshes.
- Presentation Mode is entered or exited.
- Players are renamed.

Both winning and losing partnerships must be recorded.

This history exists only to improve rotation fairness.

Do not introduce visible win/loss percentages, player rankings, opponent-balancing statistics, or unnecessary analytics.

Partnership history is session-specific.

A new session resets partnership history along with the existing session data.

If migrating data from an older version that did not track partnerships, preserve existing gamesPlayed counts and initialize unknown partnership histories to zero. Do not fabricate historical partnerships.

---

## 8. OPTIONAL FIXED PARTNERS

Intelligent partner rotation is the DEFAULT behavior.

However, some players may specifically request to remain teammates throughout the session.

Implement optional fixed partnerships.

Example:

```
A requests B as a fixed partner.
```

The relationship must be reciprocal:

```text
A.fixedPartnerId = B
B.fixedPartnerId = A
```

Fixed pairs are mandatory constraints during automatic court assignments.

They take priority over minimizing repeated partnerships.

Example:

```
Eligible stack:
A B E F

AB has already played together 10 times.
AF has never played together.
```

If A and B are fixed partners, the correct assignment remains:

```
AB vs EF
```

Do not break AB simply because another partnership has a lower repeat score.

### Fixed-pair validation

- A player cannot be fixed to themselves.
- Both players must exist in the active session.
- A player cannot have more than one fixed partner.
- Fixed relationships must always be reciprocal.
- Do not create chains or groups of three or more fixed players.
- A player already fixed to someone else must be unlocked before creating a different fixed pair.
- Do not silently override another fixed partnership.

### Two fixed pairs

Example:

```
A fixed with B
C fixed with D
```

The only valid automatic partnership combination is:

```
AB vs CD
```

Both fixed pairs must be preserved.

### One fixed pair

Example:

```
A fixed with C

Eligible players:
A B C D
```

Correct assignment:

```
AC vs BD
```

The other two players necessarily become teammates.

### Interaction requirements

Double-click or double-tap an individual paddle.

The existing player-options menu must contain:

```
Rename
Remove Player
Cancel
Fix Pair
```

When Fix Pair is selected, display:

- The selected player's name.
- A search bar.
- A scrollable list of active players.
- Available fixed-partner choices.
- A Cancel option.

Search must support case-insensitive player-name matching.

Do not allow selecting the same player.

Players already fixed to somebody else must be unavailable for selection until their existing lock is removed.

Players are identified internally by ID, not name.

When a partnership is successfully fixed:

- Display a small chain/link indicator on both paddles.
- Store the reciprocal relationship.
- Preserve their existing partnership histories.
- Do not automatically rearrange an already full court.
- Reevaluate incomplete or available courts using the normal automatic assignment process.

When a fixed player is double-clicked again, provide:

```
Manage Fixed Pair
Unfix Pair
```

Unfixing one player must remove both sides of the relationship.

The two players then return to normal intelligent partner rotation for future automatic assignments.

Do not reset their partnership history when unfixing.

### Removing a fixed player

If A is fixed to B and A leaves the session:

- Remove A from the session.
- Automatically clear B's fixed-partner relationship.
- Remove references to A from the remaining players' partnership histories.
- Preserve everyone else's games-played counts and partnership histories.
- Recalculate N.
- Do not accidentally complete a game.

---

## 9. FIXED PAIRS THAT CROSS WAITING-STACK BOUNDARIES

This is a critical edge case.

The original WWLL algorithm may place two fixed partners in different waiting groups, particularly with odd player counts.

Example:

```
Waiting queue:

A B C D
E F G H
I J
```

A is fixed with H.

Selecting the first four players ABCD would violate A's fixed partnership because H is absent.

The algorithm must therefore treat A and H as an indivisible two-player unit during automatic assignment.

The earliest valid four-player group becomes:

```
A B C H
```

Its valid teams are:

```
AH vs BC
```

After removing the assigned players, the waiting queue must be:

```
D E F G I J
```

The relative order of unaffected waiting players is preserved.

Do not move unrelated players to the back of the queue.

This is an intentional exception to strict four-player group membership.

Honoring a fixed pair may pull one player forward from a later stack, including across winner and loser groups when necessary.

The exception applies only to satisfying explicit fixed-partner relationships.

Do not pull players from later stacks merely to improve partnership-history scores.

### Fixed partner currently playing

Example:

```
A is currently assigned to Court 1.

E is waiting.

A and E are fixed partners.
```

Do not automatically remove A from Court 1.

Do not assign E with a different partner during automatic court filling.

Temporarily skip E while A remains unavailable.

Other eligible waiting players may continue playing.

When both A and E become eligible, they can be selected together.

### Fixed partner in the pending WWLL buffer

The same principle applies if one fixed partner is in a pending result.

That player is not yet match-eligible.

Do not bypass the pending buffer merely to create a fixed partnership.

The other partner waits until both become eligible, subject to the explicit deadlock-recovery rule described later.

---

## 10. EARLIEST FEASIBLE STACK SELECTION

Do not search the entire queue for the four players with the lowest partnership-history score.

Doing that would destroy the established WWLL queue order.

Instead:

1. Determine the earliest feasible four-player group.
2. Optimize partners ONLY within that selected group.

When no fixed pairs exist, this is simply the first four eligible waiting players.

When fixed pairs exist, use ordered selection units.

### Selection units

An unfixed player forms a unit of size 1:

```
[A]
```

Two mutually fixed players form a unit of size 2:

```
[A, H]
```

A fixed pair is considered at the queue position of its earliest encountered member.

Do not create another unit when the second member is encountered.

If one member is not eligible, skip that unit.

### Dynamic-programming approach

Use a bounded subset-selection algorithm to find the earliest combination of units that fills the remaining court capacity exactly.

Because the court capacity is only four, the computation is inexpensive.

Let:

```text
units = ordered eligible single-player and fixed-pair units

need = number of players still required
```

Define:

```text
possible[i][k] =
Whether exactly k players can be selected
from units starting at index i.
```

Base case:

```text
possible[numberOfUnits][0] = true
```

Recurrence:

```text
possible[i][k] =
    possible[i + 1][k]

    OR

    (
        k >= size(units[i])

        AND

        possible[i + 1][k - size(units[i])]
    )
```

Build the table backward.

Then iterate forward through the units.

Select an earlier unit whenever selecting it still permits a complete valid assignment using the remaining units.

Otherwise skip it.

This avoids situations where naïve greedy selection chooses three individuals and then cannot accommodate an indivisible two-player unit.

After selecting the required players, retain their original relative order from the waiting queue when passing them to choosePartners.

The partner-selection function then determines their actual court positions.

Time complexity is O(Q × 4), effectively linear in the waiting queue length.

Do not use an expensive global combinatorial search when only four court positions must be filled.

### Incomplete courts

If a court already contains one or more players:

- Retain those players as members of the required four-player group.
- If a seated player has a fixed partner who is waiting, reserve that partner first.
- If a required fixed partner is currently on another court or pending, do not automatically complete an incompatible lineup.
- Select the earliest feasible remaining players.
- Once all four members are available, run partner selection on the complete group.

The existing seated players remain members of that court's resulting lineup, but their exact positions may be reorganized by partner selection.

If no valid complete group exists, do not partially consume the waiting queue.

Leave the court waiting.

An already full court must not be automatically randomized again.

---

## 11. COMPLETE MATCH-COMPLETION SEQUENCE

The complete Finish Game operation must be one coherent state transition.

```text
FUNCTION finishGame(courtId, winningSide, expectedRoundId):

    1. Validate that the court exists.

    2. Validate that all four player slots are occupied.

    3. Validate that all four player IDs are distinct.

    4. Validate that the match identifier
       still matches the current court lineup.

    5. Identify the actual top and bottom teams.

    6. Identify winners and losers.

    7. Save the complete pre-match state for Undo.

    8. Increment gamesPlayed for all four participants.

    9. Record both actual partnerships.

    10. Clear all four players from the completed court.

    11. Invalidate the old match identifier.

    12. Determine N using the total active roster.

    13. Execute the appropriate WWLL routing rule.

    14. Find the earliest feasible eligible group
        for the completed court.

    15. Run intelligent partner selection,
        respecting fixed partnerships.

    16. Remove the selected players from the waiting queue.

    17. Assign the resulting two teams to the court.

    18. Validate the complete session state.

    19. Persist the updated session.

    20. Refresh the interface.
```

Only the completed court should be automatically refilled by this specific match-completion operation.

Do not change the assignments of other courts.

Separate Add Player, Add Court, Fix Pair, Unfix Pair, or Fill All Courts operations may attempt to fill other available courts where appropriate.

If any operation fails validation, restore the previous valid gameplay state instead of leaving a partially updated queue.

The same match must never be processed twice.

When four players occupy a court, Finish Game must be immediately available.

Do not introduce a Start Game requirement.

---

## 12. PENDING-RESULT DEADLOCK PREVENTION

The N % 4 == 0 rule normally requires two completed results before buffered players become eligible.

However, a four-player session with one court creates a special case.

Example:

```
Only four active players:
A B C D
```

AB wins.

Under ordinary buffering:

```
Court: empty
Waiting queue: empty

Pending winners: AB
Pending losers: CD
```

No other match exists to generate the second result.

Without recovery, the application would become permanently stuck.

Implement the following last-resort rule:

Only release the pending result when ALL the following conditions are true:

1. The target court cannot currently be filled with eligible players.
2. A pending result exists.
3. No court contains a complete four-player match capable of finishing.
4. No available incomplete or empty court can be filled from the existing eligible waiting queue.

Then:

```text
Append pending winners to the waiting queue.
Append pending losers to the waiting queue.
Clear the pending result.
Retry eligible court assignment.
Run intelligent partner selection.
```

Preserve the existing waiting order when releasing pending paddles.

Do not activate this fallback merely because the current court is temporarily waiting while another valid match can still finish.

This prevents deadlock in small sessions and certain fixed-pair configurations.

If an impossible arrangement remains because the user manually separated fixed partners across incomplete courts, preserve all players and allow manual correction or unfixing.

Never silently discard a player or violate a fixed-pair constraint to escape an impossible configuration.

---

## 13. MANUAL REARRANGEMENT

Manual paddle movement must remain unrestricted.

Support:

- Waiting queue to court.
- Court to waiting queue.
- Court to court.
- Reordering waiting paddles.
- Swapping teammates.
- Swapping opposing players.
- Moving fixed players manually.

A deliberate manual action may temporarily separate fixed partners.

The fixed-partner relationship itself remains stored and applies again during future automatic assignments.

Do not automatically undo or prevent intentional manual rearrangement merely because it violates an automatic pairing preference.

Manual rearrangement must not:

- Count as a completed match.
- Increment gamesPlayed.
- Increment partnership history.
- Trigger WWLL result routing.
- Delete unrelated players.
- Duplicate players.

Same-court swapping must preserve the waiting queue and pending result exactly.

Example:

```
Before:
AB vs CD

Swap A and C.

After:
CB vs AD
```

This is only a lineup change.

When the modified match eventually finishes, record CB and AD as the actual partnerships.

Invalidate any stale winner-selection dialog whenever court occupants or team positions change.

For cross-area manual movements involving the waiting queue, courts, or pending paddles, the reference implementation releases any existing pending WWLL result to the end of the waiting queue before performing the valid move.

This preserves the previous application's behavior when manual intervention invalidates the assumptions of buffered result grouping.

Validate the requested movement before committing state changes. An invalid drop must not alter gameplay state.

---

## 14. DYNAMIC PLAYER AND COURT MANAGEMENT

When adding or removing players, recalculate N immediately.

Do not continue using a previously calculated remainder.

Example:

```
N = 12

Applicable rule:
N % 4 == 0
```

One player leaves:

```
N = 11

New applicable rule:
N % 4 == 3
```

Future completed matches must use the odd-player rule.

### Pending-result handling during structural changes

The reference implementation releases any buffered winning and losing paddles to the end of the eligible waiting queue before structural operations such as:

- Adding a player.
- Removing a player.
- Adding a court.
- Removing a court.
- Cross-area manual rearrangement.

Order of release:

```
Existing waiting queue
Pending winners
Pending losers
```

Clear the pending buffer.

Then perform the requested operation.

Do not leave stale pending data attached to a changed roster.

Renaming a player, switching display modes, or simply fixing/unfixing partners does not directly invalidate a pending result.

Normal deadlock recovery may still occur if a subsequent court-fill attempt satisfies its required conditions.

### Adding players

New players join the end of the waiting queue.

Their gamesPlayed and partnership history start at zero.

Support multiline player addition using the existing application interface.

Attempt automatic court filling where appropriate.

### Removing courts

Return the removed court's players to the end of the waiting queue in their current relative order.

Do not delete those players from the session.

Do not count the unfinished game.

Preserve all individual histories and fixed relationships.

### Removing players

Remove the player from their actual current location.

Clear their fixed partnership if one exists.

Clean up historical references to their ID.

Preserve the remaining players' relative ordering.

Attempt to fill incomplete courts when enough eligible players are available.

---

## 15. UNDO AND ATOMIC STATE MANAGEMENT

Undo must restore the complete previous gameplay state.

This includes:

- Court assignments.
- Waiting queue.
- Pending winners and losers.
- Player roster.
- Individual games-played counters.
- Partnership-history counts.
- Fixed-partner relationships.
- Match identifiers.

Example:

```
A and F have played together once.

Complete AF vs BE.

H(A, F) becomes 2.

Undo.

H(A, F) must return to 1.
```

Do not merely restore visual paddle positions.

Undoing a fixed-pair operation must restore the previous reciprocal relationships.

Undoing a removal must restore the removed player's applicable state and history.

For Java implementations, avoid shallow-copying mutable Maps, Lists, and Player objects when creating history snapshots.

Use deep copies, immutable state snapshots, or another reliable established state-management approach.

Do not rerun automatic partner selection when restoring a saved lineup or undoing an operation.

Restore the exact stored arrangement.

---

## 16. NORMAL MODE AND PRESENTATION MODE

Both modes must use the SAME gameplay engine and SAME session state.

Presentation Mode is a display mode, not a separate stacking system.

When finishing a match in Presentation Mode:

- Execute the same Finish Game method.
- Apply the same WWLL result routing.
- Apply the same partnership-history updates.
- Apply the same fixed-pair constraints.
- Apply the same intelligent partner selection.
- Refill the completed court.
- Preserve other courts.
- Remain in Presentation Mode.

Switching between display modes must not:

- Change partnerships.
- Randomize existing lineups.
- Modify the waiting queue.
- Reset counters.
- Discard pending results.
- Create or remove fixed partnerships.
- Complete any game.

Screen resizing, responsive layout updates, and UI rendering must likewise leave gameplay state unchanged.

---

## 17. RECOMMENDED JAVA ARCHITECTURE

Adapt these responsibilities to the existing project's architecture.

Suggested components:

```text
Player
Court
SessionState
PendingResult

WWLLRotationStrategy
PartnerSelectionService
EligibleStackSelector
FixedPairService
MatchCompletionService

SessionHistory
StateValidator
SessionPersistence
```

### WWLLRotationStrategy

Responsible only for:

- N modulo 4 branching.
- Winner/loser result routing.
- Odd-player winner selection.
- Pending-result merging.

### PartnerSelectionService

Responsible only for:

- Evaluating the three possible doubles partitions.
- Checking fixed-pair constraints.
- Calculating total repeat score.
- Calculating worst repeat score.
- Random tie-breaking.

### EligibleStackSelector

Responsible only for:

- Preserving queue priority.
- Finding the earliest feasible four-player group.
- Reuniting eligible fixed pairs.
- Handling incomplete courts.

### FixedPairService

Responsible for:

- Creating reciprocal fixed relationships.
- Validating requests.
- Removing reciprocal relationships.
- Determining automatic assignment constraints.

### MatchCompletionService

Responsible for coordinating:

- Match validation.
- Participation counters.
- Partnership-history recording.
- WWLL result routing.
- Eligible-stack selection.
- Partner selection.
- Court refill.
- State validation and persistence.

Do not place the entire gameplay algorithm inside a JavaFX button event handler.

The JavaFX controller should invoke gameplay services and refresh the interface using their resulting state.

Use the existing project structure if equivalent components already exist.

Do not create unnecessary classes solely to match these suggested names.

---

## 18. RANDOMNESS AND TESTABILITY

Inject a random-number source into the gameplay services.

For example, use Java's RandomGenerator interface where supported, or an equivalent injectable abstraction.

There are two independent reasons randomness may be required:

1. Selecting between two winning individuals with equal gamesPlayed in an odd-player WWLL result.
2. Selecting between equally optimal doubles partitions.

Do not confuse these operations.

Odd-player winner tie-breaking affects result routing.

Partner-selection tie-breaking affects the team arrangement of an eligible four-player group.

Production gameplay must retain randomness.

Automated testing must be reproducible using seeded or scripted random choices.

For exact reference behavior:

- In odd-player winner selection, a random value below 0.5 selects the first displayed winner; otherwise select the second.
- For equally optimal candidate partitions, use a uniformly selected candidate index.
- Do not consume a random value when only one optimal partition remains.
- Do not consume randomness simply because the UI renders.

Do not hardcode A, the first candidate, or a particular team as the permanent tie winner.

---

## 19. MANDATORY STATE INVARIANTS

After every gameplay-changing operation, verify:

1. Every active player appears exactly once across all courts, the waiting queue, and pending buffer.
2. No duplicate player IDs exist.
3. No inactive player remains assigned.
4. Every court has exactly four available position slots, occupied or empty.
5. Every pending result contains exactly two winners and two losers.
6. Pending players do not appear in the eligible waiting queue.
7. gamesPlayed counters are nonnegative.
8. Partnership counts are nonnegative.
9. Partnership history is symmetric when using per-player maps.
10. No player is their own partner.
11. Every fixed relationship is reciprocal.
12. Every automatically generated lineup honors applicable fixed relationships.
13. Unaffected waiting players retain their relative order.
14. A completed match increments exactly four individual counters.
15. A completed match increments exactly two actual partnership relationships.
16. Manual rearrangement increments no match or partnership counters.
17. Switching display modes changes no gameplay data.

An intentionally manually arranged court may temporarily violate an automatic fixed-pair constraint. That does not invalidate the reciprocal fixed-pair metadata.

Reject invalid state transitions or roll them back safely.

---

## 20. REQUIRED TESTING

Use JUnit or the existing Java testing framework.

Tests must execute the real production gameplay services.

Do not implement a fake WWLL engine inside the test suite.

### A. Original WWLL routing tests

Reuse the original 75-match reference package if available:

- Scenario A: 20 players, two courts, alternating court finishes, top always wins.
- Scenario B: 20 players, two courts, three consecutive finishes per court, alternating winning sides.
- Scenario C: 10 players, one court, top always wins.
- Scenario D: 10 players, one court, alternating winning sides.
- Scenario E: 17 players, two courts, scripted winning sides and deterministic tie-breaking.

The original fixtures must remain unchanged.

Test the original WWLL result-routing function independently using the original event inputs and expected queue/pending states.

Important: The original full-match fixtures were created before intelligent partner rotation.

Their exact teammate combinations are not automatically the expected lineups after the new partner-selection algorithm is introduced.

Do not modify those fixtures to hide failures.

Instead, use additional integration assertions or new independently verified fixtures for rotating-partner gameplay.

### B. Exhaustive partner-selection tests

For a four-player stack, there are six historical pair relationships:

```
AB
AC
AD
BC
BD
CD
```

Test all combinations where each history count is 0, 1, or 2.

Total:

```
3^6 = 729 combinations
```

For every combination:

- Evaluate all three possible partitions.
- Verify the returned partition has the minimum valid total repeat score.
- Verify the secondary worst-repeat criterion.
- Verify the correct candidate set for ties.
- Confirm all four players appear exactly once.

Test several deterministic random choices for tied candidates.

### C. Player-count tests

Test at least:

```
4, 5, 6, 7, 8, 9, 10, 11,
12, 13, 14, 15, 16, 17, 18,
20, 24, 40
```

Test single and multiple courts where applicable.

Include:

- All-top winners.
- All-bottom winners.
- Alternating winners.
- Random winning sides.
- Alternating court completions.
- Multiple consecutive completions on one court.
- Late arrivals.
- Player removal.
- Court addition and removal.

### D. Fixed-pair tests

Verify:

1. One fixed pair within a complete stack.
2. Two fixed pairs within a complete stack.
3. Fixed pairs with high previous partnership counts.
4. Fixed partners separated across waiting groups.
5. One fixed partner currently on another court.
6. One fixed partner in the pending result.
7. Reuniting fixed players in an incomplete court.
8. Unfixing partners.
9. Removing a fixed player.
10. Attempting to create conflicting fixed relationships.
11. Attempting to fix a player to themselves.
12. Manual override followed by future automatic reassignment.
13. Fixed-pair Undo.
14. Multiple fixed pairs in long sessions.

### E. Partnership-history tests

Verify:

- History increments only after a completed match.
- Both actual teams are recorded.
- Opponents are not recorded as partners.
- Manual changes do not increment history.
- Repeated partnerships are counted accurately.
- Undo restores historical counts.
- Renaming preserves history.
- Removing a player cleans up their historical references.
- Fixed partnerships continue accumulating historical counts.
- Unfixing does not reset historical counts.

### F. Queue and court integration tests

Run at least 75 match completions in Normal Mode.

Run another 75 in Presentation Mode if applicable.

Run another 75 with switching between both modes.

For each completed match verify:

- Correct actual winners and losers.
- Correct WWLL result routing.
- Exact eligible queue order for that actual match result.
- Correct pending results.
- Correct four-player membership of the refilled court.
- Optimal valid partner selection.
- Correct games-played counts.
- Correct partnership-history updates.
- Preservation of other courts.
- Player conservation.
- Mode switching does not alter gameplay state.

### G. Long-session testing

Run thousands of simulated completed matches using varying player counts, winning sides, court completion orders, and fixed-pair configurations.

Check every state transition for:

- Duplicated players.
- Missing players.
- Invalid fixed relationships.
- Incorrect counters.
- Incorrect waiting order.
- Incorrect pending results.
- Nonoptimal partner choices.
- Unexpected deadlocks.
- Queue corruption.

The reference Stack N Dink v1.5.0 implementation was tested with 7,200 continuous-session match completions.

Use that as a minimum target for comparable stress testing.

### H. Deadlock tests

Explicitly test:

- Four players with one court.
- Four players with fixed pairs.
- Buffered results with no active complete court.
- Incomplete courts with fixed-player requirements.
- Insufficient eligible waiting players.
- Manual arrangements that create impossible automatic assignments.

Do not permit indefinite pending-buffer deadlock when the documented fallback can safely allow gameplay to continue.

---

## 21. IMPORTANT LIMITATIONS AND DESIGN INTENT

The partner-selection algorithm guarantees the optimal repeat score among the valid partitions of the selected four-player group.

It does NOT guarantee that players will never repeat partners.

Repeated partnerships can become unavoidable because:

- Only four players are available.
- Many games have already been completed.
- Fixed partnerships restrict available choices.
- WWLL determines the eligible player group.
- Queue order must be preserved.

Do not sacrifice queue fairness by searching later groups for players with lower partnership counts.

Do not globally rearrange the session merely to avoid all repeated partnerships.

Do not introduce skill-based matchmaking, opponent balancing, or cumulative win-based priority.

The objective is:

**Preserve WWLL queue fairness while giving players the greatest feasible variety of partners within each eligible four-player group.**

Fixed partnerships are the explicit user-requested exception.

---

## 22. DEVELOPMENT WORKFLOW

Follow this sequence:

1. Inspect the existing Java source and project architecture.
2. Identify the existing WWLL result-routing implementation.
3. Identify existing partnership-selection functionality, if any.
4. Identify the current player and court models.
5. Add or adapt partnership-history tracking.
6. Implement intelligent partner selection.
7. Implement reciprocal fixed-pair relationships.
8. Implement earliest-feasible-stack selection.
9. Integrate all components into the existing match-completion process.
10. Add the Fix Pair interface to the existing paddle-options menu.
11. Preserve all existing drag-and-drop behavior.
12. Integrate Undo and session persistence.
13. Execute the automated regression tests.
14. Fix any discovered failures.
15. Rerun affected tests.
16. Document the exact code changes and test results.

Before modifying a file, understand its role in the existing application.

Explain important implementation decisions in beginner-friendly terms, including what each component does and why it is required.

Do not stop after creating a roadmap. Implement the functionality in the actual project.

Do not claim a test passed unless it was executed.

---

## 23. STRICT ACCEPTANCE CRITERIA

The implementation is complete only when:

- The original WWLL result-routing rules are preserved.
- All four players leave after a completed match.
- Existing waiting order is respected.
- Pending results are handled correctly.
- Odd-player winner selection uses individual games-played counts.
- Default partnerships are dynamically selected.
- The three possible team partitions are evaluated.
- Total previous partnership counts are minimized.
- The secondary worst-repeat criterion is applied.
- Equally optimal partitions are randomly selected.
- Incomplete stacks are not prematurely shuffled.
- Fixed partnerships are reciprocal and respected during automatic assignments.
- Fixed partners can be reunited across waiting boundaries.
- The searchable Fix Pair menu works.
- Fixed partners can be unlocked.
- Manual paddle rearrangement remains unrestricted.
- Undo restores complete gameplay history.
- Other courts remain unaffected when one court finishes.
- Normal and Presentation Mode share the same gameplay engine.
- No player is duplicated or lost.
- Dynamic player counts are handled correctly.
- Relevant regression tests pass.

## FINAL DIRECTIVE

This is NOT a conventional winner-stays-on-court system.

This is NOT a purely fixed-team rotation.

This is NOT unrestricted random matchmaking.

This is a custom WWLL paddle-stacking system with two distinct layers:

**LAYER 1 — WWLL RESULT ROUTING**

Determine which players become eligible for the next match while preserving queue priority and the established winner/loser rules.

**LAYER 2 — INTELLIGENT PARTNER SELECTION**

Determine the best partnerships among those four eligible players by minimizing repeated teammate combinations, subject to explicit fixed-pair constraints.

Keep these responsibilities separate.

Preserve all other existing Stack N Dink functionality.

Implement the algorithm precisely, validate every important edge case, and do not reinterpret the established behavior without identifying the discrepancy and obtaining approval for a deliberate change.