package com.stackanddink.core;

import com.stackanddink.core.model.Court;
import com.stackanddink.core.model.Player;
import com.stackanddink.core.WwllScheduling.Partnership;
import com.stackanddink.core.WwllScheduling.Pending;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.random.RandomGenerator;

/** Authoritative state for one open-play session. Commands run on the caller's session thread. */
public class OpenPlaySession {
    public static final int SLOT_COUNT = 4;
    private static final int UNDO_LIMIT = 32;

    private final UUID sessionId = UUID.randomUUID();
    private final Deque<UndoFrame> undoHistory = new ArrayDeque<>();
    private final List<Match.Result> history = new ArrayList<>();
    private final RandomGenerator random;
    private State state = new State();
    private int nextCourtNumber = 1;
    private long revision;

    public enum Status { AVAILABLE, WAITING_FOR_PLAYERS, READY, PLAYING }

    public OpenPlaySession() {
        this(RandomGenerator.getDefault());
    }

    public OpenPlaySession(RandomGenerator random) {
        this.random = Objects.requireNonNull(random);
    }

    public sealed interface Location permits QueuePosition, CourtSlot, PendingPosition {}
    public record QueuePosition(int index) implements Location {}
    public record CourtSlot(int courtNumber, int slot) implements Location {}

    /** Position within the pending winners followed by the pending losers. */
    public record PendingPosition(int index) implements Location {}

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

    public List<Player> getPendingPlayers() {
        return state.pending == null ? List.of() : state.pending.players().stream().map(state.roster::get).toList();
    }

    public Optional<UUID> getFixedPartner(UUID player) {
        return Optional.ofNullable(state.fixedPartners.get(player));
    }

    public int getGamesPlayed(UUID player) {
        return state.gamesPlayed.getOrDefault(player, 0);
    }

    public int getPartnershipCount(UUID first, UUID second) {
        return state.partnerships.getOrDefault(new Partnership(first, second), 0);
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
        return addPlayers(Collections.singletonList(name)).getFirst();
    }

    public List<Player> addPlayers(List<String> names) {
        List<Player> players = names.stream().map(OpenPlaySession::validatedName)
            .map(name -> new Player(UUID.randomUUID(), name)).toList();
        if (players.isEmpty()) {
            return players;
        }
        change(() -> {
            releasePending();
            for (Player player : players) {
                state.roster.put(player.id(), player);
                state.waiting.add(player.id());
            }
            fillCourts();
        });
        return players;
    }

    public void renameWaitingPlayer(UUID player, String name) {
        requireWaiting(player);
        renamePlayer(player, name);
    }

    public void renamePlayer(UUID player, String name) {
        if (!state.roster.containsKey(player)) {
            throw new IllegalArgumentException("That player is no longer in the session.");
        }
        String normalized = validatedName(name);
        if (state.roster.get(player).name().equals(normalized)) {
            return;
        }
        change(() -> {
            state.roster.put(player, new Player(player, normalized));
            CourtState court = courtOf(player);
            if (court != null) {
                court.lineupChanged();
            }
        });
    }

    public void removeWaitingPlayer(UUID player) {
        requireWaiting(player);
        removePlayer(player);
    }

    public void removePlayer(UUID player) {
        if (!state.roster.containsKey(player)) {
            throw new IllegalArgumentException("That player is no longer in the session.");
        }
        CourtState court = courtOf(player);
        if ((court != null && (court.activeMatch != null || state.mode != StackingMode.WIN_WIN_LOSE_LOSE))
            || (state.mode != StackingMode.WIN_WIN_LOSE_LOSE && !state.waiting.contains(player))) {
            throw new IllegalArgumentException("Move that player to the waiting queue before removal.");
        }
        change(() -> {
            releasePending();
            if (court != null) {
                int slot = Arrays.asList(court.slots).indexOf(player);
                vacate(court, slot, slot + 1);
                court.resetStreak();
            } else {
                state.waiting.remove(player);
            }
            state.roster.remove(player);
            state.gamesPlayed.remove(player);
            state.partnerships.keySet().removeIf(pair -> pair.contains(player));
            clearFixedPair(player);
            if (state.mode == StackingMode.WIN_WIN_LOSE_LOSE) {
                fillCourts();
            }
        });
    }

    private CourtState courtOf(UUID player) {
        for (CourtState court : state.courts.values()) {
            if (Arrays.asList(court.slots).contains(player)) {
                return court;
            }
        }
        return null;
    }

    public void fixPair(UUID first, UUID second) {
        if (state.mode != StackingMode.WIN_WIN_LOSE_LOSE || first == null || first.equals(second)
            || !state.roster.containsKey(first) || !state.roster.containsKey(second)
            || state.fixedPartners.containsKey(first) || state.fixedPartners.containsKey(second)) {
            throw new IllegalArgumentException("Choose two different active players without fixed partners in WWLL.");
        }
        change(() -> {
            state.fixedPartners.put(first, second);
            state.fixedPartners.put(second, first);
            fillCourts();
        });
    }

    public void unfixPair(UUID player) {
        if (state.mode != StackingMode.WIN_WIN_LOSE_LOSE || !state.fixedPartners.containsKey(player)) {
            throw new IllegalArgumentException("That player has no fixed partner in WWLL.");
        }
        change(() -> {
            clearFixedPair(player);
            fillCourts();
        });
    }

    private void clearFixedPair(UUID player) {
        UUID partner = state.fixedPartners.remove(player);
        if (partner != null) {
            state.fixedPartners.remove(partner);
        }
    }

    public Court addCourt() {
        return changeAndGet(() -> {
            releasePending();
            return createCourt();
        });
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
        if (court == null || court.activeMatch != null
            || (court.count() != 0 && state.mode != StackingMode.WIN_WIN_LOSE_LOSE)) {
            return false;
        }
        change(() -> {
            releasePending();
            Arrays.stream(court.slots).filter(id -> id != null).forEach(state.waiting::add);
            state.courts.remove(courtNumber);
            if (state.mode == StackingMode.WIN_WIN_LOSE_LOSE) {
                fillCourts();
            }
        });
        return true;
    }

    public void resumeAutofill(int courtNumber) {
        CourtState court = requireCourt(courtNumber);
        if (!court.autofillPaused) {
            return;
        }
        change(() -> {
            court.autofillPaused = false;
            fillCourts();
        });
    }

    public void fillAvailableCourts() {
        if (state.courts.values().stream().noneMatch(this::canFill)
            && state.courts.values().stream().noneMatch(this::canReleaseFor)) {
            return;
        }
        change(this::fillCourts);
    }

    /** Moves into an empty court slot, or swaps with the occupant of the target position. */
    public void movePlayer(long expectedRevision, UUID player, Location source, Location target) {
        requireRevision(expectedRevision);
        requireSource(player, source);
        UUID occupant = playerAt(target);
        if (source.equals(target)) {
            return;
        }
        change(() -> applyMove(player, source, target, occupant));
    }

    private void applyMove(UUID player, Location source, Location target, UUID occupant) {
        int queueSize = state.waiting.size();
        if (crossesAreas(source, target) || source instanceof PendingPosition) {
            releasePending();
            source = releasedPosition(source, queueSize);
            target = releasedPosition(target, queueSize);
        }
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
        change(() -> applyQueueInsertion(player, source, gap));
    }

    private void applyQueueInsertion(UUID player, Location source, int gap) {
        if (!(source instanceof QueuePosition)) {
            int queueSize = state.waiting.size();
            releasePending();
            if (gap == queueSize) {
                gap = state.waiting.size();
            }
            source = releasedPosition(source, queueSize);
        }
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

    private static boolean crossesAreas(Location source, Location target) {
        if (source instanceof CourtSlot from && target instanceof CourtSlot to) {
            return from.courtNumber() != to.courtNumber();
        }
        return source.getClass() != target.getClass();
    }

    private static Location releasedPosition(Location position, int oldQueueSize) {
        return position instanceof PendingPosition pending ? new QueuePosition(oldQueueSize + pending.index()) : position;
    }

    private void releasePending() {
        if (state.pending != null) {
            state.waiting.addAll(state.pending.players());
            state.pending = null;
        }
    }

    public void setStackingMode(StackingMode mode) {
        if (mode == null || !mode.isLive()) {
            throw new IllegalArgumentException("Choose an available stacking mode.");
        }
        if (state.mode != mode) {
            change(() -> {
                releasePending();
                state.mode = mode;
                state.courts.values().forEach(CourtState::lineupChanged);
            });
        }
    }

    /** Zero means unlimited. A started match keeps the limit in effect when it started. */
    public int getWinnerStaysLimit() {
        return state.winnerStaysLimit;
    }

    public void setWinnerStaysLimit(int limit) {
        if (limit < 0) {
            throw new IllegalArgumentException("Enter zero for unlimited, or a positive win limit.");
        }
        if (state.winnerStaysLimit != limit) {
            change(() -> state.winnerStaysLimit = limit);
        }
    }

    public Match startMatch(int courtNumber) {
        CourtState court = requireCourt(courtNumber);
        if (court.status() != Status.READY) {
            throw new IllegalArgumentException("Only a ready court can start a game.");
        }
        Match match = matchFor(court, UUID.randomUUID());
        change(() -> {
            court.activeMatch = match;
            court.activeWinLimit = match.mode() == StackingMode.WINNER_STAYS ? state.winnerStaysLimit : 0;
        });
        return match;
    }

    public Optional<Match> readyMatch(int courtNumber) {
        CourtState court = requireCourt(courtNumber);
        return state.mode == StackingMode.WIN_WIN_LOSE_LOSE && court.status() == Status.READY
            ? Optional.of(matchFor(court, court.readyId)) : Optional.empty();
    }

    private Match matchFor(CourtState court, UUID id) {
        List<Player> players = Arrays.stream(court.slots).map(state.roster::get).toList();
        return new Match(id, court.court.number(), players, state.mode);
    }

    public void cancelMatch(int courtNumber, UUID matchId) {
        CourtState court = requireActiveMatch(courtNumber, matchId);
        change(() -> {
            court.activeMatch = null;
            court.activeWinLimit = 0;
            court.lineupChanged();
        });
    }

    public Match.Result completeMatch(int courtNumber, UUID matchId, Match.Team winner, Match.Score score) {
        CourtState court = requireCourt(courtNumber);
        Match match = court.activeMatch == null ? readyMatch(courtNumber).orElse(null) : court.activeMatch;
        if (match == null || !match.id().equals(matchId)) {
            throw new IllegalArgumentException("That match is no longer current.");
        }
        if (winner == null) {
            throw new IllegalArgumentException("Choose the winning team.");
        }
        if (score != null && (score.teamA() < 0 || score.teamB() < 0
            || score.teamA() == score.teamB() || (score.teamA() > score.teamB()) != (winner == Match.Team.A))) {
            throw new IllegalArgumentException("Enter nonnegative scores that agree with the winning team.");
        }
        Match.Result result = new Match.Result(match, winner, Instant.now(), Optional.ofNullable(score));
        change(() -> {
            history.add(result);
            court.activeMatch = null;
            court.autofillPaused = false;
            recordParticipation(match);
            if (match.mode() == StackingMode.WINNER_STAYS) {
                rotateWinnerStays(court, match, winner);
            } else {
                court.resetStreak();
                vacate(court, 0, SLOT_COUNT);
                rotateReturningPlayers(court, match, winner);
            }
            court.activeWinLimit = 0;
        });
        return result;
    }

    private void rotateReturningPlayers(CourtState court, Match match, Match.Team winner) {
        if (match.mode() == StackingMode.WIN_WIN_LOSE_LOSE) {
            var participants = new Pending(teamIds(match, winner), teamIds(match, winner.opponent()));
            state.pending = WwllScheduling.route(state.waiting, state.pending, participants,
                state.roster.size(), state.gamesPlayed, random);
            if (state.mode != StackingMode.WIN_WIN_LOSE_LOSE) {
                releasePending();
            }
            fillWwllCourt(court);
            if (canReleaseFor(court)) {
                releasePending();
                fillWwllCourt(court);
            }
        } else {
            match.players().forEach(player -> state.waiting.add(player.id()));
            fillQueueOrder(court);
        }
    }

    private void rotateWinnerStays(CourtState court, Match match, Match.Team winner) {
        court.retainedWins = court.retainedSide == winner ? court.retainedWins + 1 : 1;
        court.retainedSide = winner;
        if (court.activeWinLimit > 0 && court.retainedWins >= court.activeWinLimit) {
            match.players().forEach(player -> state.waiting.add(player.id()));
            vacate(court, 0, SLOT_COUNT);
            court.resetStreak();
        } else {
            Match.Team loser = winner.opponent();
            int firstSlot = loser == Match.Team.A ? 0 : 2;
            state.waiting.addAll(teamIds(match, loser));
            vacate(court, firstSlot, firstSlot + 2);
        }
        fillQueueOrder(court);
    }

    private static void vacate(CourtState court, int from, int to) {
        Arrays.fill(court.slots, from, to, null);
        Arrays.fill(court.manual, from, to, false);
        court.lineupChanged();
    }

    private static List<UUID> teamIds(Match match, Match.Team team) {
        return match.team(team).stream().map(Player::id).toList();
    }

    private void recordParticipation(Match match) {
        for (Player player : match.players()) {
            state.gamesPlayed.merge(player.id(), 1, Integer::sum);
        }
        for (Match.Team team : Match.Team.values()) {
            List<UUID> players = teamIds(match, team);
            state.partnerships.merge(new Partnership(players.getFirst(), players.getLast()), 1, Integer::sum);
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

    private void change(Runnable command) {
        changeAndGet(() -> {
            command.run();
            return null;
        });
    }

    private <T> T changeAndGet(Supplier<T> command) {
        UndoFrame before = new UndoFrame(state.copy(), history.size());
        int previousCourtNumber = nextCourtNumber;
        T result;
        try {
            result = command.get();
            if (!validState()) {
                throw new IllegalStateException("The scheduling change would produce inconsistent session state.");
            }
        } catch (RuntimeException exception) {
            state = before.state();
            nextCourtNumber = previousCourtNumber;
            history.subList(before.historySize(), history.size()).clear();
            throw exception;
        }
        undoHistory.addLast(before);
        if (undoHistory.size() > UNDO_LIMIT) {
            undoHistory.removeFirst();
        }
        revision++;
        return result;
    }

    private void fillCourts() {
        if (state.mode == StackingMode.WIN_WIN_LOSE_LOSE) {
            if (state.courts.values().stream().anyMatch(this::canReleaseFor)) {
                releasePending();
            }
            for (CourtState court : state.courts.values()) {
                fillWwllCourt(court);
            }
            return;
        }
        for (CourtState court : state.courts.values()) {
            fillQueueOrder(court);
        }
    }

    private boolean canFill(CourtState court) {
        if (state.mode == StackingMode.WIN_WIN_LOSE_LOSE) {
            return wwllAssignment(court) != null;
        }
        return !court.autofillPaused && court.count() < SLOT_COUNT && !state.waiting.isEmpty()
            && (court.count() != 0 || state.waiting.size() >= SLOT_COUNT);
    }

    private boolean canReleaseFor(CourtState target) {
        return state.pending != null && !target.autofillPaused && target.count() < SLOT_COUNT
            && state.courts.values().stream().noneMatch(court -> court.count() == SLOT_COUNT
                || wwllAssignment(court) != null);
    }

    private WwllScheduling.Assignment wwllAssignment(CourtState court) {
        return court.autofillPaused || court.activeMatch != null ? null
            : WwllScheduling.findAssignment(court.slots, court.manual, state.waiting, state.fixedPartners);
    }

    private void fillWwllCourt(CourtState court) {
        WwllScheduling.Assignment assignment = wwllAssignment(court);
        if (assignment != null) {
            List<UUID> lineup = WwllScheduling.choosePartners(assignment, state.partnerships, random);
            state.waiting.removeIf(assignment.fromQueue()::contains);
            lineup.toArray(court.slots);
            court.lineupChanged();
        }
    }

    private void fillQueueOrder(CourtState court) {
        if (court.autofillPaused || court.activeMatch != null
            || (court.count() == 0 && state.waiting.size() < SLOT_COUNT)) {
            return;
        }
        for (int slot = 0; slot < SLOT_COUNT && !state.waiting.isEmpty(); slot++) {
            if (court.slots[slot] == null) {
                court.slots[slot] = state.waiting.removeFirst();
                court.lineupChanged();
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
            case PendingPosition position -> {
                List<UUID> pending = state.pending == null ? List.of() : state.pending.players();
                if (position.index() < 0 || position.index() >= pending.size()) {
                    throw new IllegalArgumentException("That pending player is no longer in that position.");
                }
                yield pending.get(position.index());
            }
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
                court.manual[slot.slot()] = player != null;
                court.resetStreak();
                court.lineupChanged();
            }
            case PendingPosition ignored -> throw new IllegalStateException("Release pending players before moving them.");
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

    private boolean validState() {
        var located = new HashSet<UUID>();
        for (UUID player : state.waiting) {
            if (!located.add(player)) {
                return false;
            }
        }
        if (state.pending != null) {
            if (state.pending.winners().size() != 2 || state.pending.losers().size() != 2) {
                return false;
            }
            for (UUID player : state.pending.players()) {
                if (!located.add(player)) {
                    return false;
                }
            }
        }
        for (CourtState court : state.courts.values()) {
            for (UUID player : court.slots) {
                if (player != null && !located.add(player)) {
                    return false;
                }
            }
            if (court.activeMatch != null && !court.activeMatch.players().stream().map(Player::id).toList()
                .equals(Arrays.asList(court.slots))) {
                return false;
            }
        }
        return located.equals(state.roster.keySet())
            && state.fixedPartners.entrySet().stream().allMatch(pair -> !pair.getKey().equals(pair.getValue())
                && located.contains(pair.getKey()) && pair.getKey().equals(state.fixedPartners.get(pair.getValue())))
            && state.gamesPlayed.entrySet().stream().allMatch(game -> located.contains(game.getKey()) && game.getValue() > 0)
            && state.partnerships.entrySet().stream().allMatch(pair -> located.contains(pair.getKey().first())
                && located.contains(pair.getKey().second()) && pair.getValue() > 0);
    }

    // History is append-only between undos, so frames only need its previous size.
    private record UndoFrame(State state, int historySize) {}

    private static final class State {
        private final Map<UUID, Player> roster = new LinkedHashMap<>();
        private final List<UUID> waiting = new ArrayList<>();
        private final Map<Integer, CourtState> courts = new LinkedHashMap<>();
        private final Map<UUID, Integer> gamesPlayed = new LinkedHashMap<>();
        private final Map<Partnership, Integer> partnerships = new LinkedHashMap<>();
        private final Map<UUID, UUID> fixedPartners = new LinkedHashMap<>();
        private Pending pending;
        private int winnerStaysLimit;
        private StackingMode mode = StackingMode.FIFO;

        private State copy() {
            State copy = new State();
            copy.roster.putAll(roster);
            copy.waiting.addAll(waiting);
            courts.forEach((number, court) -> copy.courts.put(number, court.copy()));
            copy.gamesPlayed.putAll(gamesPlayed);
            copy.partnerships.putAll(partnerships);
            copy.fixedPartners.putAll(fixedPartners);
            copy.pending = pending;
            copy.winnerStaysLimit = winnerStaysLimit;
            copy.mode = mode;
            return copy;
        }
    }

    private static final class CourtState {
        private final Court court;
        private final UUID[] slots = new UUID[SLOT_COUNT];
        private final boolean[] manual = new boolean[SLOT_COUNT];
        private boolean autofillPaused;
        private Match activeMatch;
        private UUID readyId;
        private Match.Team retainedSide;
        private int retainedWins;
        private int activeWinLimit;

        private CourtState(Court court) {
            this.court = court;
        }

        private void lineupChanged() {
            readyId = count() == SLOT_COUNT ? UUID.randomUUID() : null;
        }

        private void resetStreak() {
            retainedSide = null;
            retainedWins = 0;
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
            System.arraycopy(manual, 0, copy.manual, 0, SLOT_COUNT);
            copy.autofillPaused = autofillPaused;
            copy.activeMatch = activeMatch;
            copy.readyId = readyId;
            copy.retainedSide = retainedSide;
            copy.retainedWins = retainedWins;
            copy.activeWinLimit = activeWinLimit;
            return copy;
        }
    }
}
