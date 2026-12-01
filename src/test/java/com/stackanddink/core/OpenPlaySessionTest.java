package com.stackanddink.core;

import com.stackanddink.core.model.Court;
import com.stackanddink.core.model.Player;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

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
}