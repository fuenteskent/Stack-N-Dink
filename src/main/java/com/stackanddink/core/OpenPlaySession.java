package com.stackanddink.core;

import com.stackanddink.core.model.Court;
import com.stackanddink.core.model.Player;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Authoritative state for one open-play session. Commands run on the caller's session thread. */
public class OpenPlaySession {
    public static final int SLOT_COUNT = 4;
    private static final int UNDO_LIMIT = 32;

    private final UUID sessionId = UUID.randomUUID();
    private final Deque<UndoFrame> undoHistory = new ArrayDeque<>();
    private final List<Match.Result> history = new ArrayList<>();
    private State state = new State();
    private int nextCourtNumber = 1;
    private long revision;

    public enum Status { AVAILABLE, WAITING_FOR_PLAYERS, READY, PLAYING }

    public sealed interface Location permits QueuePosition, CourtSlot {}
    public record QueuePosition(int index) implements Location {}
    public record CourtSlot(int courtNumber, int slot) implements Location {}

    public record CourtView(Court court, List<Optional<Player>> slots, boolean autofillPaused,
                            Status status, Optional<Match> activeMatch) {
        public CourtView {
            slots = List.copyOf(slots);
        }
    }

    public record Snapshot(long revision, List<Player> waiting, List<CourtView> courts,
                           StackingMode mode, boolean canUndo) {
        public Snapshot {
            waiting = List.copyOf(waiting);
            courts = List.copyOf(courts);
        }
    }

    public UUID getSessionId() {
        return sessionId;
    }

    public List<Player> getPlayers() {
        return List.copyOf(state.roster.values());
    }

    public List<Court> getCourts() {
        return state.courts.values().stream().map(court -> court.court).toList();
    }

    public List<Match.Result> getMatchHistory() {
        return List.copyOf(history);
    }

    public Snapshot snapshot() {
        List<Player> waiting = state.waiting.stream().map(state.roster::get).toList();
        List<CourtView> courts = state.courts.values().stream().map(court -> {
            List<Optional<Player>> slots = Arrays.stream(court.slots)
                .map(id -> Optional.ofNullable(state.roster.get(id))).toList();
            return new CourtView(court.court, slots, court.autofillPaused, court.status(),
                Optional.ofNullable(court.activeMatch));
        }).toList();
        return new Snapshot(revision, waiting, courts, state.mode, !undoHistory.isEmpty());
    }

    public Player addPlayer(String name) {
        Player player = new Player(UUID.randomUUID(), validatedName(name));
        checkpoint();
        state.roster.put(player.id(), player);
        state.waiting.add(player.id());
        fillCourts();
        return player;
    }

    public void renameWaitingPlayer(UUID player, String name) {
        requireWaiting(player);
        String normalized = validatedName(name);
        if (state.roster.get(player).name().equals(normalized)) {
            return;
        }
        checkpoint();
        state.roster.put(player, new Player(player, normalized));
    }

    public void removeWaitingPlayer(UUID player) {
        int index = requireWaiting(player);
        checkpoint();
        state.waiting.remove(index);
        state.roster.remove(player);
    }

    public Court addCourt() {
        checkpoint();
        return createCourt();
    }

    /** Opens the initial court without treating application startup as an organizer action. */
    public static OpenPlaySession withInitialCourt() {
        OpenPlaySession session = new OpenPlaySession();
        session.createCourt();
        return session;
    }

    private Court createCourt() {
        Court court = new Court(nextCourtNumber++);
        state.courts.put(court.number(), new CourtState(court));
        fillCourts();
        return court;
    }

    public boolean removeCourt(int courtNumber) {
        CourtState court = state.courts.get(courtNumber);
        if (court == null || court.count() != 0 || court.activeMatch != null) {
            return false;
        }
        checkpoint();
        state.courts.remove(courtNumber);
        return true;
    }

    public void resumeAutofill(int courtNumber) {
        CourtState court = requireCourt(courtNumber);
        if (!court.autofillPaused) {
            return;
        }
        checkpoint();
        court.autofillPaused = false;
        fillCourts();
    }

    /** Moves into an empty court slot, or swaps with the occupant of the target position. */
    public void movePlayer(long expectedRevision, UUID player, Location source, Location target) {
        requireRevision(expectedRevision);
        requireSource(player, source);
        UUID occupant = playerAt(target);
        if (source.equals(target)) {
            return;
        }
        checkpoint();
        if (source instanceof QueuePosition from && occupant == null) {
            state.waiting.remove(from.index());
        } else {
            replace(source, occupant);
        }
        replace(target, player);
    }

    /** Inserts at a gap in the currently displayed queue, including before the first or after the last paddle. */
    public void insertIntoQueue(long expectedRevision, UUID player, Location source, int gap) {
        requireRevision(expectedRevision);
        requireSource(player, source);
        if (gap < 0 || gap > state.waiting.size()) {
            throw new IllegalArgumentException("That queue gap no longer exists.");
        }
        if (source instanceof QueuePosition from && (gap == from.index() || gap == from.index() + 1)) {
            return;
        }
        checkpoint();
        if (source instanceof QueuePosition from) {
            state.waiting.remove(from.index());
            if (from.index() < gap) {
                gap--;
            }
        } else {
            replace(source, null);
        }
        state.waiting.add(gap, player);
    }

    public void setStackingMode(StackingMode mode) {
        if (mode == null) {
            throw new IllegalArgumentException("Choose a stacking mode.");
        }
        if (state.mode != mode) {
            checkpoint();
            state.mode = mode;
        }
    }

    public Match startMatch(int courtNumber) {
        CourtState court = requireCourt(courtNumber);
        if (court.status() != Status.READY) {
            throw new IllegalArgumentException("Only a ready court can start a game.");
        }
        List<Player> players = Arrays.stream(court.slots).map(state.roster::get).toList();
        Match match = new Match(UUID.randomUUID(), courtNumber, players, state.mode);
        checkpoint();
        court.activeMatch = match;
        return match;
    }

    public void cancelMatch(int courtNumber, UUID matchId) {
        CourtState court = requireActiveMatch(courtNumber, matchId);
        checkpoint();
        court.activeMatch = null;
    }

    public Match.Result completeMatch(int courtNumber, UUID matchId, Match.Team winner, Match.Score score) {
        CourtState court = requireActiveMatch(courtNumber, matchId);
        if (winner == null) {
            throw new IllegalArgumentException("Choose the winning team.");
        }
        if (score != null && (score.teamA() < 0 || score.teamB() < 0
            || score.teamA() == score.teamB() || (score.teamA() > score.teamB()) != (winner == Match.Team.A))) {
            throw new IllegalArgumentException("Enter nonnegative scores that agree with the winning team.");
        }
        Match match = court.activeMatch;
        Match.Result result = new Match.Result(match, winner, Instant.now(), Optional.ofNullable(score));
        checkpoint();
        history.add(result);
        court.activeMatch = null;
        court.autofillPaused = false;
        Arrays.fill(court.slots, null);
        returnPlayers(result);
        fillCourts();
        return result;
    }

    private void returnPlayers(Match.Result result) {
        // Temporary return rule. A later policy can use the recorded mode and winner here.
        for (Player player : result.match().players()) {
            state.waiting.add(player.id());
        }
    }

    public boolean undo() {
        UndoFrame frame = undoHistory.pollLast();
        if (frame == null) {
            return false;
        }
        state = frame.state();
        history.subList(frame.historySize(), history.size()).clear();
        revision++;
        return true;
    }

    private void checkpoint() {
        undoHistory.addLast(new UndoFrame(state.copy(), history.size()));
        if (undoHistory.size() > UNDO_LIMIT) {
            undoHistory.removeFirst();
        }
        revision++;
    }

    private void fillCourts() {
        for (CourtState court : state.courts.values()) {
            if (state.waiting.isEmpty()) {
                return;
            }
            if (court.autofillPaused || court.activeMatch != null
                || (court.count() == 0 && state.waiting.size() < SLOT_COUNT)) {
                continue;
            }
            for (int slot = 0; slot < SLOT_COUNT && !state.waiting.isEmpty(); slot++) {
                if (court.slots[slot] == null) {
                    court.slots[slot] = state.waiting.removeFirst();
                }
            }
        }
    }

    private void requireRevision(long expected) {
        if (revision != expected) {
            throw new IllegalArgumentException("The session changed during the drag. Try again.");
        }
    }

    private void requireSource(UUID player, Location source) {
        if (player == null || !player.equals(playerAt(source))) {
            throw new IllegalArgumentException("The player is no longer at the source position.");
        }
    }

    private UUID playerAt(Location location) {
        return switch (location) {
            case QueuePosition position -> {
                if (position.index() < 0 || position.index() >= state.waiting.size()) {
                    throw new IllegalArgumentException("That queue position no longer exists.");
                }
                yield state.waiting.get(position.index());
            }
            case CourtSlot position -> requireEditableSlot(position).slots[position.slot()];
            case null -> throw new IllegalArgumentException("Choose a valid player position.");
        };
    }

    private void replace(Location position, UUID player) {
        switch (position) {
            case QueuePosition queue -> state.waiting.set(queue.index(), player);
            case CourtSlot slot -> {
                CourtState court = state.courts.get(slot.courtNumber());
                if (player == null && court.count() == SLOT_COUNT) {
                    court.autofillPaused = true;
                }
                court.slots[slot.slot()] = player;
            }
        }
    }

    private int requireWaiting(UUID id) {
        int index = state.waiting.indexOf(id);
        if (index < 0) {
            throw new IllegalArgumentException("That player is no longer waiting.");
        }
        return index;
    }

    private CourtState requireCourt(int number) {
        CourtState court = state.courts.get(number);
        if (court == null) {
            throw new IllegalArgumentException("That court no longer exists.");
        }
        return court;
    }

    private CourtState requireEditableSlot(CourtSlot slot) {
        CourtState court = requireCourt(slot.courtNumber());
        if (slot.slot() < 0 || slot.slot() >= SLOT_COUNT) {
            throw new IllegalArgumentException("That court slot does not exist.");
        }
        if (court.activeMatch != null) {
            throw new IllegalArgumentException("Cancel the active match before moving its paddles.");
        }
        return court;
    }

    private CourtState requireActiveMatch(int number, UUID matchId) {
        CourtState court = requireCourt(number);
        if (court.activeMatch == null || !court.activeMatch.id().equals(matchId)) {
            throw new IllegalArgumentException("That match is no longer active.");
        }
        return court;
    }

    private static String validatedName(String name) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Player name cannot be empty.");
        }
        return name.strip();
    }

    // History is append-only between undos, so frames only need its previous size.
    private record UndoFrame(State state, int historySize) {}

    private static final class State {
        private final Map<UUID, Player> roster = new LinkedHashMap<>();
        private final List<UUID> waiting = new ArrayList<>();
        private final Map<Integer, CourtState> courts = new LinkedHashMap<>();
        private StackingMode mode = StackingMode.WIN_WIN_LOSE_LOSE;

        private State copy() {
            State copy = new State();
            copy.roster.putAll(roster);
            copy.waiting.addAll(waiting);
            courts.forEach((number, court) -> copy.courts.put(number, court.copy()));
            copy.mode = mode;
            return copy;
        }
    }

    private static final class CourtState {
        private final Court court;
        private final UUID[] slots = new UUID[SLOT_COUNT];
        private boolean autofillPaused;
        private Match activeMatch;

        private CourtState(Court court) {
            this.court = court;
        }

        private long count() {
            return Arrays.stream(slots).filter(id -> id != null).count();
        }

        private Status status() {
            if (activeMatch != null) {
                return Status.PLAYING;
            }
            return switch ((int) count()) {
                case 0 -> autofillPaused ? Status.WAITING_FOR_PLAYERS : Status.AVAILABLE;
                case SLOT_COUNT -> Status.READY;
                default -> Status.WAITING_FOR_PLAYERS;
            };
        }

        private CourtState copy() {
            CourtState copy = new CourtState(court);
            System.arraycopy(slots, 0, copy.slots, 0, SLOT_COUNT);
            copy.autofillPaused = autofillPaused;
            copy.activeMatch = activeMatch;
            return copy;
        }
    }
}
