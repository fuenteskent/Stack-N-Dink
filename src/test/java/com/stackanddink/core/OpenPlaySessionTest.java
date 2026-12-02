package com.stackanddink.core;

import com.stackanddink.core.model.Court;
import com.stackanddink.core.model.Player;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.random.RandomGenerator;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OpenPlaySessionTest {

    private OpenPlaySession session;

    @BeforeEach
    void setUp() {
        session = new OpenPlaySession();
    }

    // --- Baseline Session, Registration & Court Tests (TC-001 to TC-008) ---

    @Test
    void newSession_startsWithUniqueIdAndEmptyCollections() {
        OpenPlaySession secondSession = new OpenPlaySession();

        assertNotNull(session.getSessionId());
        assertNotEquals(session.getSessionId(), secondSession.getSessionId());
        assertTrue(session.getPlayers().isEmpty());
        assertTrue(session.getCourts().isEmpty());
    }

    @Test
    void addPlayer_validNameWithWhitespace_trimsNameAndAssignsId() {
        Player added = session.addPlayer("  Alice  ");

        assertNotNull(added.id());
        assertEquals("Alice", added.name());
        assertEquals(1, session.getPlayers().size());
        assertEquals(added, session.getPlayers().get(0));
    }

    @Test
    void addPlayer_duplicateNames_createsDistinctPlayersWithUniqueIds() {
        Player first = session.addPlayer("Bob");
        Player second = session.addPlayer("Bob");

        assertEquals(2, session.getPlayers().size());
        assertEquals("Bob", first.name());
        assertEquals("Bob", second.name());
        assertNotEquals(first.id(), second.id());
    }

    @Test
    void addPlayer_nullOrBlankName_throwsIllegalArgumentExceptionAndDoesNotModifySession() {
        IllegalArgumentException nullEx = assertThrows(
            IllegalArgumentException.class,
            () -> session.addPlayer(null)
        );
        IllegalArgumentException emptyEx = assertThrows(
            IllegalArgumentException.class,
            () -> session.addPlayer("")
        );
        IllegalArgumentException spacesEx = assertThrows(
            IllegalArgumentException.class,
            () -> session.addPlayer("   ")
        );

        assertEquals("Player name cannot be empty.", nullEx.getMessage());
        assertEquals("Player name cannot be empty.", emptyEx.getMessage());
        assertEquals("Player name cannot be empty.", spacesEx.getMessage());
        assertTrue(session.getPlayers().isEmpty());
    }

    @Test
    void getPlayers_returnsUnmodifiableList() {
        session.addPlayer("Charlie");
        List<Player> players = session.getPlayers();

        assertThrows(
            UnsupportedOperationException.class,
            () -> players.add(new Player(UUID.randomUUID(), "Intruder"))
        );
    }

    @Test
    void addCourt_assignsSequentialCourtNumbersStartingAtOne() {
        Court first = session.addCourt();
        Court second = session.addCourt();

        assertEquals(1, first.number());
        assertEquals(2, second.number());
        assertEquals(2, session.getCourts().size());
    }

    @Test
    void removeCourt_existingAndMissingCourts_updatesListAndContinuesNumbering() {
        session.addCourt(); // Court 1
        session.addCourt(); // Court 2

        boolean removedExisting = session.removeCourt(1);
        boolean removedMissing = session.removeCourt(99);
        Court third = session.addCourt();

        assertTrue(removedExisting);
        assertFalse(removedMissing);
        assertEquals(3, third.number());
        assertEquals(List.of(new Court(2), new Court(3)), session.getCourts());
    }

    @Test
    void getCourts_returnsUnmodifiableList() {
        session.addCourt();
        List<Court> courts = session.getCourts();

        assertThrows(
            UnsupportedOperationException.class,
            () -> courts.add(new Court(99))
        );
    }

    // --- Snapshots & Identity (TC-009 to TC-010) ---

    @Test
    void withInitialCourt_opensCourtOneWithoutCreatingUndoHistory() {
        OpenPlaySession startupSession = OpenPlaySession.withInitialCourt();
        OpenPlaySession.Snapshot snap = startupSession.snapshot();

        assertEquals(List.of(new Court(1)), startupSession.getCourts());
        assertEquals(OpenPlaySession.Status.AVAILABLE, snap.courts().get(0).status());
        assertFalse(snap.canUndo());
        assertFalse(startupSession.undo());
    }

    @Test
    void snapshot_isImmutableAndPreservedAcrossMutationsAndUndo() {
        session.addCourt();
        Player p1 = session.addPlayer("Ari");
        Player p2 = session.addPlayer("Bea");
        OpenPlaySession.Snapshot initialSnap = session.snapshot();

        assertThrows(UnsupportedOperationException.class, () -> initialSnap.waiting().add(p1));
        assertThrows(UnsupportedOperationException.class, () -> initialSnap.courts().get(0).slots().clear());

        session.renameWaitingPlayer(p1.id(), "Ariana");
        session.movePlayer(
            session.snapshot().revision(),
            p2.id(),
            new OpenPlaySession.QueuePosition(1),
            new OpenPlaySession.CourtSlot(1, 0)
        );
        session.undo();

        assertEquals(List.of(p1, p2), initialSnap.waiting());
        assertEquals("Ari", initialSnap.waiting().get(0).name());
        assertEquals(OpenPlaySession.Status.AVAILABLE, initialSnap.courts().get(0).status());
    }

    // --- Autofill & Pause Hold (TC-011 to TC-013) ---

    @Test
    void autofill_requiresFourPlayersForEmptyCourtAndFillsAscendingCourts() {
        session.addCourt(); // Court 1
        session.addCourt(); // Court 2

        Player p1 = session.addPlayer("P1");
        Player p2 = session.addPlayer("P2");
        Player p3 = session.addPlayer("P3");

        OpenPlaySession.Snapshot threePlayers = session.snapshot();
        assertEquals(List.of(p1, p2, p3), threePlayers.waiting());
        assertEquals(OpenPlaySession.Status.AVAILABLE, threePlayers.courts().get(0).status());

        Player p4 = session.addPlayer("P4");
        OpenPlaySession.Snapshot fourPlayers = session.snapshot();
        assertTrue(fourPlayers.waiting().isEmpty());
        assertEquals(OpenPlaySession.Status.PLAYING, fourPlayers.courts().get(0).status());
        assertEquals(
            List.of(Optional.of(p1), Optional.of(p2), Optional.of(p3), Optional.of(p4)),
            fourPlayers.courts().get(0).slots()
        );
        assertEquals(OpenPlaySession.Status.AVAILABLE, fourPlayers.courts().get(1).status());

        for (int i = 5; i <= 9; i++) {
            session.addPlayer("P" + i);
        }
        OpenPlaySession.Snapshot ninePlayers = session.snapshot();
        assertEquals(OpenPlaySession.Status.PLAYING, ninePlayers.courts().get(0).status());
        assertEquals(OpenPlaySession.Status.PLAYING, ninePlayers.courts().get(1).status());
        assertEquals(1, ninePlayers.waiting().size());
        assertEquals("P9", ninePlayers.waiting().get(0).name());
    }

    @Test
    void autofill_fillsOnlyEmptySlotsOfEligiblePartialCourt() {
        session.addCourt();
        Player anchor = session.addPlayer("Anchor");
        session.movePlayer(
            session.snapshot().revision(),
            anchor.id(),
            new OpenPlaySession.QueuePosition(0),
            new OpenPlaySession.CourtSlot(1, 2)
        );

        Player p1 = session.addPlayer("P1");
        Player p2 = session.addPlayer("P2");
        Player p3 = session.addPlayer("P3");
        Player overflow = session.addPlayer("Overflow");

        OpenPlaySession.Snapshot snap = session.snapshot();
        OpenPlaySession.CourtView court1 = snap.courts().get(0);
        assertEquals(OpenPlaySession.Status.PLAYING, court1.status());
        assertEquals(
            List.of(Optional.of(p1), Optional.of(p2), Optional.of(anchor), Optional.of(p3)),
            court1.slots()
        );
        assertEquals(List.of(overflow), snap.waiting());
    }

    @Test
    void autofillPauseHold_persistsAcrossRegistrationNewCourtAndOtherCourtResultUntilResumed() {
        session.addCourt(); // Court 1
        Player p1 = session.addPlayer("P1");
        session.addPlayer("P2");
        session.addPlayer("P3");
        session.addPlayer("P4");

        // Vacate slot 0 of full Court 1 into waiting queue -> pauses autofill on Court 1
        session.insertIntoQueue(
            session.snapshot().revision(),
            p1.id(),
            new OpenPlaySession.CourtSlot(1, 0),
            0
        );

        OpenPlaySession.CourtView pausedView = session.snapshot().courts().get(0);
        assertTrue(pausedView.autofillPaused());
        assertEquals(OpenPlaySession.Status.WAITING_FOR_PLAYERS, pausedView.status());
        assertTrue(pausedView.slots().get(0).isEmpty());

        // Late registration, adding Court 2, and completing a match on Court 2 must not fill Court 1
        session.addPlayer("P5");
        session.addCourt(); // Court 2
        session.addPlayer("P6");
        session.addPlayer("P7");

        assertTrue(session.snapshot().courts().get(0).autofillPaused());
        assertTrue(session.snapshot().courts().get(0).slots().get(0).isEmpty());
        assertEquals(OpenPlaySession.Status.PLAYING, session.snapshot().courts().get(1).status());

        Match court2Match = session.startMatch(2);
        session.completeMatch(2, court2Match.id(), Match.Team.A, new Match.Score(11, 7));

        assertTrue(session.snapshot().courts().get(0).autofillPaused());
        assertTrue(session.snapshot().courts().get(0).slots().get(0).isEmpty());

        // Explicit resume fills only the vacant slot on Court 1; undo restores the pause
        Player p8 = session.addPlayer("P8");
        session.resumeAutofill(1);

        OpenPlaySession.CourtView resumedView = session.snapshot().courts().get(0);
        assertFalse(resumedView.autofillPaused());
        assertEquals(OpenPlaySession.Status.PLAYING, resumedView.status());
        assertEquals(Optional.of(p8), resumedView.slots().get(0));
        assertTrue(session.snapshot().waiting().isEmpty());

        assertTrue(session.undo());
        assertTrue(session.snapshot().courts().get(0).autofillPaused());
        assertTrue(session.snapshot().courts().get(0).slots().get(0).isEmpty());
        assertEquals(List.of(p8), session.snapshot().waiting());
    }

    // --- Queue & Court Movement and Guards (TC-014 to TC-016) ---

    @Test
    void insertIntoQueue_supportsFirstMiddleAndLastGaps() {
        session.addCourt();
        Player a = session.addPlayer("A");
        Player b = session.addPlayer("B");
        Player c = session.addPlayer("C");

        // Insert C at front gap (0) -> [C, A, B]
        session.insertIntoQueue(session.snapshot().revision(), c.id(), new OpenPlaySession.QueuePosition(2), 0);
        assertEquals(List.of(c, a, b), session.snapshot().waiting());

        // Insert C at last gap (3) -> [A, B, C]
        session.insertIntoQueue(session.snapshot().revision(), c.id(), new OpenPlaySession.QueuePosition(0), 3);
        assertEquals(List.of(a, b, c), session.snapshot().waiting());

        // Insert C at middle gap (1) -> [A, C, B]
        session.insertIntoQueue(session.snapshot().revision(), c.id(), new OpenPlaySession.QueuePosition(2), 1);
        assertEquals(List.of(a, c, b), session.snapshot().waiting());
    }

    @Test
    void movePlayer_supportsSwapsAcrossQueueAndCourtPositions() {
        session.addCourt(); // Court 1
        session.addCourt(); // Court 2
        List<Player> registered = new ArrayList<>();
        for (int i = 1; i <= 10; i++) {
            registered.add(session.addPlayer("P" + i));
        }

        // Queue swap: P9 (index 0) <-> P10 (index 1)
        session.movePlayer(
            session.snapshot().revision(),
            registered.get(8).id(),
            new OpenPlaySession.QueuePosition(0),
            new OpenPlaySession.QueuePosition(1)
        );
        assertEquals(List.of(registered.get(9), registered.get(8)), session.snapshot().waiting());

        // Same-court swap: Court 1 slot 0 (P1) <-> slot 3 (P4)
        session.movePlayer(
            session.snapshot().revision(),
            registered.get(0).id(),
            new OpenPlaySession.CourtSlot(1, 0),
            new OpenPlaySession.CourtSlot(1, 3)
        );
        assertEquals(Optional.of(registered.get(3)), session.snapshot().courts().get(0).slots().get(0));
        assertEquals(Optional.of(registered.get(0)), session.snapshot().courts().get(0).slots().get(3));

        // Cross-court swap: Court 1 slot 0 (P4) <-> Court 2 slot 1 (P6)
        session.movePlayer(
            session.snapshot().revision(),
            registered.get(3).id(),
            new OpenPlaySession.CourtSlot(1, 0),
            new OpenPlaySession.CourtSlot(2, 1)
        );
        assertEquals(Optional.of(registered.get(5)), session.snapshot().courts().get(0).slots().get(0));
        assertEquals(Optional.of(registered.get(3)), session.snapshot().courts().get(1).slots().get(1));

        // Queue-to-occupied-court swap: Queue index 0 (P10) <-> Court 2 slot 0 (P5)
        session.movePlayer(
            session.snapshot().revision(),
            registered.get(9).id(),
            new OpenPlaySession.QueuePosition(0),
            new OpenPlaySession.CourtSlot(2, 0)
        );
        assertEquals(Optional.of(registered.get(9)), session.snapshot().courts().get(1).slots().get(0));
        assertEquals(registered.get(4), session.snapshot().waiting().get(0));
    }

    @Test
    void movementGuards_rejectInvalidMovesAndRenewPlayingMatchIdOnLineupSwap() {
        session.addCourt();
        Player p1 = session.addPlayer("P1");
        session.addPlayer("P2");
        session.addPlayer("P3");
        session.addPlayer("P4");
        Player p5 = session.addPlayer("P5");

        long staleRevision = session.snapshot().revision() - 1;
        assertThrows(
            IllegalArgumentException.class,
            () -> session.movePlayer(
                staleRevision,
                p5.id(),
                new OpenPlaySession.QueuePosition(0),
                new OpenPlaySession.CourtSlot(1, 0)
            )
        );

        // Wrong source UUID
        assertThrows(
            IllegalArgumentException.class,
            () -> session.movePlayer(
                session.snapshot().revision(),
                p1.id(),
                new OpenPlaySession.QueuePosition(0),
                new OpenPlaySession.CourtSlot(1, 0)
            )
        );

        // Invalid queue gap
        assertThrows(
            IllegalArgumentException.class,
            () -> session.insertIntoQueue(
                session.snapshot().revision(),
                p5.id(),
                new OpenPlaySession.QueuePosition(0),
                5
            )
        );

        // Swapping a waiting player onto a PLAYING court updates both lineups and invalidates the old match ID
        Match originalMatch = session.startMatch(1);
        session.movePlayer(
            session.snapshot().revision(),
            p5.id(),
            new OpenPlaySession.QueuePosition(0),
            new OpenPlaySession.CourtSlot(1, 0)
        );

        assertEquals(Optional.of(p5), session.snapshot().courts().get(0).slots().get(0));
        assertEquals(List.of(p1), session.snapshot().waiting());
        Match renewedMatch = session.startMatch(1);
        assertNotEquals(originalMatch.id(), renewedMatch.id());
        assertThrows(
            IllegalArgumentException.class,
            () -> session.completeMatch(1, originalMatch.id(), Match.Team.A, new Match.Score(11, 5))
        );
    }

    // --- Waiting Player Options & Court Removal Guards (TC-017 to TC-018) ---

    @Test
    void waitingPlayerOptions_renameAndRemoveValidateWaitingStatusAndRestoreOnUndo() {
        session.addCourt();
        Player c1 = session.addPlayer("C1");
        session.addPlayer("C2");
        session.addPlayer("C3");
        session.addPlayer("C4");
        Player w1 = session.addPlayer("WaitOne");
        Player w2 = session.addPlayer("WaitTwo");

        // Players on a court cannot be renamed or removed via waiting-player commands
        assertThrows(IllegalArgumentException.class, () -> session.renameWaitingPlayer(c1.id(), "NewName"));
        assertThrows(IllegalArgumentException.class, () -> session.removeWaitingPlayer(c1.id()));

        // Rename preserves UUID and queue position
        session.renameWaitingPlayer(w1.id(), "  WaitOneUpdated  ");
        assertEquals(w1.id(), session.snapshot().waiting().get(0).id());
        assertEquals("WaitOneUpdated", session.snapshot().waiting().get(0).name());
        assertEquals(w2.id(), session.snapshot().waiting().get(1).id());

        // Remove waiting player removes from both queue and roster; undo restores UUID, name, and position
        session.removeWaitingPlayer(w1.id());
        assertEquals(List.of(w2), session.snapshot().waiting());
        assertEquals(5, session.getPlayers().size());

        assertTrue(session.undo());
        assertEquals(w1.id(), session.snapshot().waiting().get(0).id());
        assertEquals("WaitOneUpdated", session.snapshot().waiting().get(0).name());
        assertEquals(6, session.getPlayers().size());
    }

    @Test
    void removeCourt_rejectsOccupiedAndPlayingCourtsAndPreservesMonotonicNumbersAfterUndo() {
        session.addCourt(); // Court 1
        session.addCourt(); // Court 2
        session.addPlayer("P1");
        session.addPlayer("P2");
        session.addPlayer("P3");
        session.addPlayer("P4");

        // Court 1 is PLAYING (occupied) -> cannot remove
        assertFalse(session.removeCourt(1));

        // Court 2 is empty -> can remove, undo restores Court 2, and next court is still 3
        assertTrue(session.removeCourt(2));
        assertEquals(List.of(new Court(1)), session.getCourts());

        assertTrue(session.undo());
        assertEquals(List.of(new Court(1), new Court(2)), session.getCourts());
        assertEquals(3, session.addCourt().number());
    }
    // --- Match Lifecycle, Live & Scheduled Modes (TC-019 to TC-021) ---

    @Test
    void matchLifecycle_validatesPlayingStateTeamsScoresAndDuplicateCompletion() {
        session.addCourt();
        assertThrows(IllegalArgumentException.class, () -> session.startMatch(1));

        Player p1 = session.addPlayer("P1");
        Player p2 = session.addPlayer("P2");
        Player p3 = session.addPlayer("P3");
        Player p4 = session.addPlayer("P4");

        Match match = session.startMatch(1);
        assertEquals(List.of(p1, p2), match.team(Match.Team.A));
        assertEquals(List.of(p3, p4), match.team(Match.Team.B));
        assertEquals(Match.Team.B, Match.Team.A.opponent());

        // Validation guards on completeMatch
        assertThrows(
            IllegalArgumentException.class,
            () -> session.completeMatch(1, match.id(), null, null)
        );
        assertThrows(
            IllegalArgumentException.class,
            () -> session.completeMatch(1, match.id(), Match.Team.A, new Match.Score(-1, 11))
        );
        assertThrows(
            IllegalArgumentException.class,
            () -> session.completeMatch(1, match.id(), Match.Team.A, new Match.Score(11, 11))
        );
        assertThrows(
            IllegalArgumentException.class,
            () -> session.completeMatch(1, match.id(), Match.Team.A, new Match.Score(8, 11))
        );

        // Valid completion with Team B winning and valid score
        Match.Result result = session.completeMatch(1, match.id(), Match.Team.B, new Match.Score(9, 11));
        assertEquals(Match.Team.B, result.winner());
        assertEquals(Optional.of(new Match.Score(9, 11)), result.score());
        assertEquals(1, session.getMatchHistory().size());

        // Duplicate completion of the same match ID fails
        assertThrows(
            IllegalArgumentException.class,
            () -> session.completeMatch(1, match.id(), Match.Team.B, null)
        );
    }

    @Test
    void matchCompletionAndCancellation_returnPlayersAndPreserveHistorySnapshots() {
        session.addCourt(); // Court 1
        session.addCourt(); // Court 2
        List<Player> players = new ArrayList<>();
        for (int i = 1; i <= 8; i++) {
            players.add(session.addPlayer("Player" + i));
        }

        Match m1 = session.startMatch(1);
        Match m2 = session.startMatch(2);

        // Cancel match on Court 1 -> renews match ID on PLAYING court without creating history
        session.cancelMatch(1, m1.id());
        assertEquals(OpenPlaySession.Status.PLAYING, session.snapshot().courts().get(0).status());
        assertNotEquals(m1.id(), session.startMatch(1).id());
        assertTrue(session.getMatchHistory().isEmpty());

        // Complete match on Court 2 scorelessly -> Court 2 refills with its 4 returning players
        Match.Result res2 = session.completeMatch(2, m2.id(), Match.Team.A, null);
        assertTrue(res2.score().isEmpty());
        assertEquals(1, session.getMatchHistory().size());
        Set<Player> court2Players = session.snapshot().courts().get(1).slots().stream()
            .map(Optional::orElseThrow)
            .collect(Collectors.toSet());
        assertEquals(
            Set.of(players.get(4), players.get(5), players.get(6), players.get(7)),
            court2Players
        );

        // Vacate Court 2 slot 0 to queue and rename Player5 -> historical Match.Result retains "Player5"
        Player slot0Player = session.snapshot().courts().get(1).slots().get(0).orElseThrow();
        session.insertIntoQueue(
            session.snapshot().revision(),
            slot0Player.id(),
            new OpenPlaySession.CourtSlot(2, 0),
            0
        );
        String originalName = slot0Player.name();
        session.renameWaitingPlayer(slot0Player.id(), "RenamedSlotZeroPlayer");

        assertTrue(session.getMatchHistory().get(0).match().players().stream()
            .anyMatch(p -> p.id().equals(slot0Player.id()) && p.name().equals(originalName)));
    }

    @Test
    void stackingMode_validatesAllSevenModesAndPreservesActiveMatchMode() {
        session.addCourt();
        session.addPlayer("P1");
        session.addPlayer("P2");
        session.addPlayer("P3");

        assertThrows(IllegalArgumentException.class, () -> session.setStackingMode(null));

        for (StackingMode mode : StackingMode.values()) {
            assertTrue(mode.isAvailable());
            assertFalse(mode.toString().endsWith(" (Coming Soon)"));

            if (mode.isLive()) {
                session.setStackingMode(mode);
                Player fourth = session.addPlayer("P4_" + mode.name());
                Match match = session.startMatch(1);
                assertEquals(mode, match.mode());

                // Switching live mode mid-game does not mutate active match's recorded mode
                StackingMode otherLive = mode == StackingMode.FIFO ? StackingMode.WINNER_STAYS : StackingMode.FIFO;
                session.setStackingMode(otherLive);
                assertEquals(mode, session.snapshot().courts().get(0).activeMatch().orElseThrow().mode());

                session.undo(); // Undo mode switch
                session.undo(); // Undo 4th player registration + autofill
                assertFalse(session.getPlayers().contains(fourth));
            } else if (mode.isScheduled()) {
                session.setStackingMode(mode);
                assertEquals(mode, session.snapshot().mode());
                assertThrows(IllegalArgumentException.class, () -> session.startMatch(1));
                session.setStackingMode(StackingMode.FIFO);
            }
        }
    }

    // --- Atomic Undo & Multi-Game Simulation (TC-022 to TC-023) ---

    @Test
    void undo_revertsAtomicTransactionsEnforcesLimitAndInvalidatesStaleRevisions() {
        session.addCourt();
        session.addPlayer("P1");
        session.addPlayer("P2");
        session.addPlayer("P3");

        // 4th addPlayer triggers autofill -> single undo reverts both registration and autofill
        session.addPlayer("P4");
        assertEquals(OpenPlaySession.Status.PLAYING, session.snapshot().courts().get(0).status());

        assertTrue(session.undo());
        assertEquals(3, session.snapshot().waiting().size());
        assertEquals(OpenPlaySession.Status.AVAILABLE, session.snapshot().courts().get(0).status());

        // Re-add P4, finish match, then undo completion as one transaction
        session.addPlayer("P4");
        Match match = session.startMatch(1);
        long revBeforeComplete = session.snapshot().revision();
        session.completeMatch(1, match.id(), Match.Team.A, new Match.Score(11, 5));
        assertEquals(1, session.getMatchHistory().size());

        assertTrue(session.undo());
        assertTrue(session.getMatchHistory().isEmpty());
        assertEquals(OpenPlaySession.Status.PLAYING, session.snapshot().courts().get(0).status());
        assertNotEquals(revBeforeComplete, session.snapshot().revision());

        // Enforce bounded undo history (32 frames max)
        for (int i = 0; i < 40; i++) {
            session.setStackingMode(i % 2 == 0 ? StackingMode.FIFO : StackingMode.WINNER_STAYS);
        }
        int undoCount = 0;
        while (session.undo()) {
            undoCount++;
        }
        assertEquals(32, undoCount);
    }

    @Test
    void simulation_twentyFourGamesAcrossLiveModesConservesUniquePlayers() {
        session.addCourt();
        session.addCourt();
        session.addCourt();

        Set<UUID> expectedIds = new HashSet<>();
        for (int i = 1; i <= 14; i++) {
            expectedIds.add(session.addPlayer("SimPlayer" + i).id());
        }
        assertPlayerConservation(expectedIds);

        List<StackingMode> liveModes = List.of(
            StackingMode.FIFO,
            StackingMode.WINNER_STAYS,
            StackingMode.WIN_WIN_LOSE_LOSE,
            StackingMode.SKILL_BASED
        );
        for (int game = 1; game <= 24; game++) {
            int primaryCourt = ((game - 1) % 3) + 1;
            int secondaryCourt = (primaryCourt % 3) + 1;

            session.setStackingMode(liveModes.get(game % liveModes.size()));
            session.fillAvailableCourts();
            Match primaryMatch = session.startMatch(primaryCourt);
            assertPlayerConservation(expectedIds);

            if (game % 3 == 1) {
                Match secondaryMatch = session.startMatch(secondaryCourt);
                session.completeMatch(secondaryCourt, secondaryMatch.id(), Match.Team.B, new Match.Score(8, 11));
                assertPlayerConservation(expectedIds);
            }

            Match.Team winner = (game % 2 == 0) ? Match.Team.A : Match.Team.B;
            Match.Score score = (game % 4 == 0) ? null : (winner == Match.Team.A ? new Match.Score(11, 6) : new Match.Score(6, 11));
            session.completeMatch(primaryCourt, primaryMatch.id(), winner, score);
            assertPlayerConservation(expectedIds);
        }

        assertTrue(session.getMatchHistory().size() >= 24);
    }

    // --- Live, Scheduled & Session Utility Tests (TC-024 to TC-031) ---

    @Test
    void fifoMode_keepsIncumbentPriorityAndReturnsFinishersToSession() {
        session.setStackingMode(StackingMode.FIFO);
        session.addCourt();

        Player p1 = session.addPlayer("P1");
        Player p2 = session.addPlayer("P2");
        Player p3 = session.addPlayer("P3");
        Player p4 = session.addPlayer("P4");
        Player p5 = session.addPlayer("P5");
        Player p6 = session.addPlayer("P6");

        Match match = session.startMatch(1);
        session.completeMatch(1, match.id(), Match.Team.A, new Match.Score(11, 4));

        // Incumbent waiters [P5, P6] take slots 0 and 1; remaining 2 slots + 2 queue spots hold {P1..P4}
        List<Optional<Player>> slots = session.snapshot().courts().get(0).slots();
        assertEquals(Optional.of(p5), slots.get(0));
        assertEquals(Optional.of(p6), slots.get(1));

        Set<Player> remaining = new HashSet<>(session.snapshot().waiting());
        remaining.add(slots.get(2).orElseThrow());
        remaining.add(slots.get(3).orElseThrow());
        assertEquals(Set.of(p1, p2, p3, p4), remaining);
    }

    @Test
    void winnerStaysMode_keepsWinnersUntilWinLimitReached() {
        session.setStackingMode(StackingMode.WINNER_STAYS);
        session.setWinnerStaysLimit(2);
        session.addCourt();

        Player p1 = session.addPlayer("P1");
        Player p2 = session.addPlayer("P2");
        Player p3 = session.addPlayer("P3");
        Player p4 = session.addPlayer("P4");
        Player p5 = session.addPlayer("P5");
        Player p6 = session.addPlayer("P6");

        // Win 1 for Team A [P1, P2]: winners stay, losers [P3, P4] rotate to queue, [P5, P6] enter
        Match m1 = session.startMatch(1);
        session.completeMatch(1, m1.id(), Match.Team.A, new Match.Score(11, 8));
        assertEquals(
            List.of(Optional.of(p1), Optional.of(p2), Optional.of(p5), Optional.of(p6)),
            session.snapshot().courts().get(0).slots()
        );
        assertEquals(List.of(p3, p4), session.snapshot().waiting());

        // Win 2 for Team A [P1, P2]: reaches win limit 2 -> all 4 rotate off, [P3, P4, P1, P2] fill Court 1
        Match m2 = session.startMatch(1);
        session.completeMatch(1, m2.id(), Match.Team.A, new Match.Score(11, 9));
        assertEquals(
            List.of(Optional.of(p3), Optional.of(p4), Optional.of(p1), Optional.of(p2)),
            session.snapshot().courts().get(0).slots()
        );
        assertEquals(List.of(p5, p6), session.snapshot().waiting());
    }

    @Test
    void wwllMode_holdsPendingGroupsAndRespectsFixedPartners() {
        session.setStackingMode(StackingMode.WIN_WIN_LOSE_LOSE);
        session.addCourt(); // Court 1
        session.addCourt(); // Court 2

        for (int i = 1; i <= 8; i++) {
            session.addPlayer("W" + i);
        }
        assertEquals(OpenPlaySession.Status.PLAYING, session.snapshot().courts().get(0).status());
        assertEquals(OpenPlaySession.Status.PLAYING, session.snapshot().courts().get(1).status());

        // N % 4 == 0: first result buffers all 4 players in global pending buffer while Court 2 is PLAYING
        Match m1 = session.startMatch(1);
        List<Player> m1Winners = m1.team(Match.Team.A);
        List<Player> m1Losers = m1.team(Match.Team.B);
        session.completeMatch(1, m1.id(), Match.Team.A, new Match.Score(11, 6));
        assertEquals(4, session.getPendingPlayers().size());
        assertEquals(OpenPlaySession.Status.AVAILABLE, session.snapshot().courts().get(0).status());

        // Second result merges [priorWinners, currentWinners, priorLosers, currentLosers] and clears pending
        Match m2 = session.startMatch(2);
        List<Player> m2Winners = m2.team(Match.Team.B);
        List<Player> m2Losers = m2.team(Match.Team.A);
        session.completeMatch(2, m2.id(), Match.Team.B, new Match.Score(7, 11));
        assertTrue(session.getPendingPlayers().isEmpty());

        // Court 2 refills with the 4 winners, and fillAvailableCourts() seats the 4 losers on Court 1
        session.fillAvailableCourts();
        assertEquals(OpenPlaySession.Status.PLAYING, session.snapshot().courts().get(0).status());
        assertEquals(OpenPlaySession.Status.PLAYING, session.snapshot().courts().get(1).status());

        Set<UUID> court2Ids = session.snapshot().courts().get(1).slots().stream()
            .map(slot -> slot.orElseThrow().id()).collect(Collectors.toSet());
        assertEquals(
            Set.of(m1Winners.get(0).id(), m1Winners.get(1).id(), m2Winners.get(0).id(), m2Winners.get(1).id()),
            court2Ids
        );

        Set<UUID> court1Ids = session.snapshot().courts().get(0).slots().stream()
            .map(slot -> slot.orElseThrow().id()).collect(Collectors.toSet());
        assertEquals(
            Set.of(m1Losers.get(0).id(), m1Losers.get(1).id(), m2Losers.get(0).id(), m2Losers.get(1).id()),
            court1Ids
        );

        // Verify fixed partners are placed on the same team
        OpenPlaySession fixedSession = new OpenPlaySession();
        fixedSession.setStackingMode(StackingMode.WIN_WIN_LOSE_LOSE);
        fixedSession.addCourt();
        Player a = fixedSession.addPlayer("A");
        Player b = fixedSession.addPlayer("B");
        fixedSession.fixPair(a.id(), b.id());
        assertEquals(Optional.of(b.id()), fixedSession.getFixedPartner(a.id()));

        fixedSession.addPlayer("C");
        fixedSession.addPlayer("D");
        Match fixedMatch = fixedSession.startMatch(1);
        List<Player> teamA = fixedMatch.team(Match.Team.A);
        boolean pairedTogether = (teamA.contains(a) && teamA.contains(b)) || (!teamA.contains(a) && !teamA.contains(b));
        assertTrue(pairedTogether);
    }

    @Test
    void wwllMode_nMod4EqualsTwoAndOddRoster_routeImmediatelyWithoutPendingBuffer() {
        // N % 4 == 2 (6 players): winners and losers return immediately without pending hold
        OpenPlaySession sixPlayerSession = new OpenPlaySession(new Random(42L));
        sixPlayerSession.setStackingMode(StackingMode.WIN_WIN_LOSE_LOSE);
        sixPlayerSession.addCourt();
        for (int i = 1; i <= 6; i++) {
            sixPlayerSession.addPlayer("S" + i);
        }

        Match m6 = sixPlayerSession.startMatch(1);
        sixPlayerSession.completeMatch(1, m6.id(), Match.Team.A, new Match.Score(11, 5));
        assertTrue(sixPlayerSession.getPendingPlayers().isEmpty());
        assertEquals(OpenPlaySession.Status.PLAYING, sixPlayerSession.snapshot().courts().get(0).status());
        assertEquals(2, sixPlayerSession.snapshot().waiting().size());

        // Odd N (5 players): routes immediately via games-played comparison without pending hold
        OpenPlaySession fivePlayerSession = new OpenPlaySession(new Random(42L));
        fivePlayerSession.setStackingMode(StackingMode.WIN_WIN_LOSE_LOSE);
        fivePlayerSession.addCourt();
        for (int i = 1; i <= 5; i++) {
            fivePlayerSession.addPlayer("O" + i);
        }

        Match m5 = fivePlayerSession.startMatch(1);
        fivePlayerSession.completeMatch(1, m5.id(), Match.Team.B, new Match.Score(6, 11));
        assertTrue(fivePlayerSession.getPendingPlayers().isEmpty());
        assertEquals(OpenPlaySession.Status.PLAYING, fivePlayerSession.snapshot().courts().get(0).status());
        assertEquals(1, fivePlayerSession.snapshot().waiting().size());
    }

    @Test
    void completeMatch_rollsBackStateAndHistoryWhenWwllRandomDrawThrows() {
        RandomGenerator failingRandom = new RandomGenerator() {
            private final Random delegate = new Random(42L);

            @Override
            public long nextLong() {
                return delegate.nextLong();
            }

            @Override
            public double nextDouble() {
                throw new IllegalStateException("Scripted random draw failure");
            }
        };

        OpenPlaySession wwllSession = new OpenPlaySession(failingRandom);
        wwllSession.setStackingMode(StackingMode.WIN_WIN_LOSE_LOSE);
        wwllSession.addCourt();
        for (int i = 1; i <= 5; i++) {
            wwllSession.addPlayer("R" + i);
        }

        Match match = wwllSession.startMatch(1);
        OpenPlaySession.Snapshot beforeFailure = wwllSession.snapshot();

        IllegalStateException ex = assertThrows(
            IllegalStateException.class,
            () -> wwllSession.completeMatch(1, match.id(), Match.Team.A, new Match.Score(11, 7))
        );
        assertEquals("Scripted random draw failure", ex.getMessage());
        assertEquals(beforeFailure, wwllSession.snapshot());
        assertTrue(wwllSession.getMatchHistory().isEmpty());
        assertTrue(wwllSession.getPendingPlayers().isEmpty());
        for (Player player : wwllSession.getPlayers()) {
            assertEquals(0, wwllSession.getGamesPlayed(player.id()));
        }
    }

    @Test
    void skillBasedMode_parsesRatingsAndUpdatesEstimatesAfterMatchResult() {
        session.setStackingMode(StackingMode.SKILL_BASED);
        session.addCourt();

        List<Player> added = session.registerPlayerLines(
            "Alex - 4.5\nBlair - 3.0\nCasey - NR\nDrew - 4.0"
        );
        assertEquals(4, added.size());
        assertEquals(4.5, session.skillEstimate(added.get(0).id()).orElseThrow(), 0.001);
        assertEquals(3.0, session.skillEstimate(added.get(1).id()).orElseThrow(), 0.001);
        assertEquals(4.0, session.skillEstimate(added.get(2).id()).orElseThrow(), 0.001);
        assertEquals(4.0, session.skillEstimate(added.get(3).id()).orElseThrow(), 0.001);

        Match match = session.startMatch(1);
        assertEquals(StackingMode.SKILL_BASED, match.mode());
        Player teamAPlayer = match.team(Match.Team.A).get(0);
        double beforeRating = session.skillEstimate(teamAPlayer.id()).orElse(4.0);

        session.completeMatch(1, match.id(), Match.Team.A, new Match.Score(11, 6));
        double afterRating = session.skillEstimate(teamAPlayer.id()).orElse(4.0);
        assertTrue(afterRating > beforeRating);
    }

    @Test
    void scheduledAndTournamentModes_assignApprovedFixturesAndAdvanceChampion() {
        session.addCourt();
        Player p1 = session.addPlayer("P1");
        Player p2 = session.addPlayer("P2");
        Player p3 = session.addPlayer("P3");
        Player p4 = session.addPlayer("P4");

        // Rotating Partners schedule approval locks lineups and assigns fixture to Court 1
        session.setStackingMode(StackingMode.ROTATING_PARTNERS);
        SchedulePlan.Request request = new SchedulePlan.Request(
            List.of(p1.id(), p2.id(), p3.id(), p4.id()),
            List.of(),
            List.of(1),
            SchedulePlan.Length.ROUNDS,
            1
        );
        SchedulePlan.Fixture fixture = new SchedulePlan.Fixture(
            UUID.randomUUID(),
            1,
            new DoublesTeam(p1.id(), p2.id()),
            new DoublesTeam(p3.id(), p4.id()),
            0
        );
        SchedulePlan plan = new SchedulePlan(request, List.of(new SchedulePlan.Round(List.of(fixture))));
        session.approveSchedule(session.snapshot().revision(), plan, false);

        assertTrue(session.scheduledLineupsLocked());
        Match schedMatch = session.startMatch(1);
        session.completeMatch(1, schedMatch.id(), Match.Team.A, new Match.Score(11, 3));
        assertFalse(session.scheduledLineupsLocked());

        // Tournament bracket approval assigns opening match and crowns champion on completion
        session.setStackingMode(StackingMode.TOURNAMENT);
        DoublesTeam team1 = new DoublesTeam(p1.id(), p2.id());
        DoublesTeam team2 = new DoublesTeam(p3.id(), p4.id());
        TournamentBracket bracket = TournamentBracket.random(List.of(team1, team2), new Random(42L));
        session.approveTournament(session.snapshot().revision(), bracket);

        Match tourneyMatch = session.startMatch(1);
        session.completeMatch(1, tourneyMatch.id(), Match.Team.B, new Match.Score(7, 11));
        assertTrue(session.tournamentProgress().orElseThrow().champion().isPresent());
    }

    @Test
    void resetSession_clearsPlayersHistoryUndoAndRestoresDefaultCourt() {
        session.addCourt();
        session.setStackingMode(StackingMode.WINNER_STAYS);
        session.addPlayer("P1");
        session.addPlayer("P2");
        session.addPlayer("P3");
        session.addPlayer("P4");
        Match match = session.startMatch(1);
        session.completeMatch(1, match.id(), Match.Team.A, new Match.Score(11, 4));

        session.resetSession();

        OpenPlaySession.Snapshot resetSnap = session.snapshot();
        assertTrue(session.getPlayers().isEmpty());
        assertTrue(session.getMatchHistory().isEmpty());
        assertEquals(StackingMode.FIFO, resetSnap.mode());
        assertEquals(1, resetSnap.courts().size());
        assertEquals(OpenPlaySession.Status.AVAILABLE, resetSnap.courts().get(0).status());
        assertFalse(resetSnap.canUndo());
    }

    private void assertPlayerConservation(Set<UUID> expectedIds) {
        assertEquals(expectedIds.size(), session.getPlayers().size());
        OpenPlaySession.Snapshot snap = session.snapshot();
        List<UUID> activeIds = new ArrayList<>();
        for (Player waitingPlayer : snap.waiting()) {
            activeIds.add(waitingPlayer.id());
        }
        for (Player pendingPlayer : session.getPendingPlayers()) {
            activeIds.add(pendingPlayer.id());
        }
        for (OpenPlaySession.CourtView court : snap.courts()) {
            for (Optional<Player> slot : court.slots()) {
                slot.ifPresent(player -> activeIds.add(player.id()));
            }
        }
        assertEquals(expectedIds.size(), activeIds.size());
        assertEquals(expectedIds, new HashSet<>(activeIds));
    }
}
