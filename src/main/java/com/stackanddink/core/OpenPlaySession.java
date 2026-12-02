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
import java.util.Comparator;
import java.util.OptionalDouble;
import com.stackanddink.core.AdaptiveSkill.Rating;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.random.RandomGenerator;
import java.util.regex.Pattern;

/** Authoritative state for one open-play session. Commands run on the caller's session thread. */
public class OpenPlaySession {
    public static final int SLOT_COUNT = 4;
    private static final int UNDO_LIMIT = 32;
    private static final Pattern RATING_SEPARATOR = Pattern.compile("\\h+-\\h+|\\h+-$");
    private static final Pattern DECIMAL_RATING = Pattern.compile("[+-]?(?:[0-9]+(?:\\.[0-9]*)?|\\.[0-9]+)(?:[eE][+-]?[0-9]+)?");

    private UUID sessionId = UUID.randomUUID();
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

    public record ScheduleProgress(SchedulePlan plan, List<SchedulePlan.PlayedRound> played,
                                   int currentRound, Map<UUID, Match.Result> results) {
        public ScheduleProgress {
            played = List.copyOf(played);
            results = Map.copyOf(results);
        }

        public boolean finished() {
            return currentRound >= plan.rounds().size();
        }
    }

    public Optional<ScheduleProgress> scheduleProgress() {
        return Optional.ofNullable(state.schedule);
    }

    public record TournamentProgress(TournamentBracket bracket, Map<UUID, Match.Result> results) {
        public TournamentProgress {
            results = Map.copyOf(results);
        }

        public List<TournamentBracket.Game> games() {
            return bracket.games(results);
        }

        public Optional<DoublesTeam> champion() {
            return Optional.ofNullable(games().getLast().winner());
        }
    }

    public Optional<TournamentProgress> tournamentProgress() {
        return Optional.ofNullable(state.tournament);
    }

    public List<Integer> availableScheduledCourts() {
        return state.courts.values().stream().filter(court -> !court.autofillPaused)
            .map(court -> court.court.number()).toList();
    }

    public Optional<UUID> fixtureOnCourt(int number) {
        return Optional.ofNullable(requireCourt(number).fixture);
    }

    public boolean scheduledLineupsLocked() {
        return (state.schedule != null && !state.schedule.finished())
            || (state.tournament != null && state.tournament.champion().isEmpty());
    }

    public boolean courtReservedForEvent(int number) {
        return scheduledLineupsLocked() && ((state.schedule != null
            && state.schedule.plan().request().courts().contains(number)) || requireCourt(number).fixture != null);
    }

    public void approveTournament(long expectedRevision, TournamentBracket bracket) {
        requirePlanRevision(expectedRevision);
        if (state.mode != StackingMode.TOURNAMENT || scheduledLineupsLocked()) {
            throw new IllegalArgumentException("Select Tournament and finish or end any current event.");
        }
        if (availableScheduledCourts().isEmpty() || bracket.teams().stream()
            .anyMatch(team -> !state.roster.keySet().containsAll(team.players()))) {
            throw new IllegalArgumentException("The bracket needs all selected players and an eligible court.");
        }
        change(() -> {
            state.courts.values().forEach(this::releaseCourt);
            state.tournament = new TournamentProgress(bracket, Map.of());
            dispatchTournament();
        });
    }

    public List<Integer> tournamentAssignableCourts() {
        return state.courts.values().stream().filter(court -> !court.autofillPaused)
            .map(court -> court.court.number()).toList();
    }

    public List<TournamentBracket.Game> tournamentAssignableGames() {
        if (state.tournament == null) {
            return List.of();
        }
        return state.tournament.games().stream().filter(TournamentBracket.Game::ready).toList();
    }

    public void assignTournamentGame(long expectedRevision, UUID fixtureId, int courtNumber) {
        requirePlanRevision(expectedRevision);
        var game = tournamentAssignableGames().stream().filter(candidate -> candidate.id().equals(fixtureId))
            .findFirst().orElseThrow(() -> new IllegalArgumentException("Choose a ready matchup."));
        CourtState target = requireCourt(courtNumber);
        if (target.autofillPaused) {
            throw new IllegalArgumentException("Choose an unheld court.");
        }
        CourtState original = courtForFixture(fixtureId);
        if (original == target) {
            return;
        }
        var displaced = tournamentAssignableGames().stream().filter(candidate -> candidate.id().equals(target.fixture))
            .findFirst();
        var available = new HashSet<>(state.waiting);
        Arrays.stream(target.slots).filter(Objects::nonNull).forEach(available::add);
        if (original != null) {
            Arrays.stream(original.slots).filter(Objects::nonNull).forEach(available::add);
        }
        if (!available.containsAll(game.players())) {
            throw new IllegalArgumentException("Return the matchup's players from other courts before reassigning it.");
        }
        change(() -> {
            if (original != null) {
                releaseCourt(original);
            }
            releaseCourt(target);
            assignFixture(target, game.id(), game.players());
            if (original != null && !original.autofillPaused && displaced.isPresent()
                && state.waiting.containsAll(displaced.get().players())) {
                var other = displaced.get();
                assignFixture(original, other.id(), other.players());
            }
            dispatchTournament();
        });
    }

    private CourtState courtForFixture(UUID fixture) {
        return state.courts.values().stream().filter(court -> fixture.equals(court.fixture)).findFirst().orElse(null);
    }

    private void dispatchTournament() {
        if (state.tournament == null) {
            return;
        }
        var ready = new ArrayList<>(state.tournament.games().stream().filter(TournamentBracket.Game::ready)
            .filter(game -> courtForFixture(game.id()) == null).toList());
        for (CourtState court : state.courts.values()) {
            if (court.fixture == null && court.count() == 0 && !court.autofillPaused) {
                ready.stream().filter(game -> state.waiting.containsAll(game.players())).findFirst().ifPresent(game -> {
                    assignFixture(court, game.id(), game.players());
                    ready.remove(game);
                });
            }
        }
    }

    public List<SchedulePlan.PlayedRound> scheduleHistoryForReplan() {
        if (state.schedule == null) {
            return List.of();
        }
        if (scheduledLineupsLocked() && state.schedule.plan().rounds().get(state.schedule.currentRound())
            .fixtures().stream().anyMatch(fixture -> state.schedule.results().containsKey(fixture.id()))) {
            throw new IllegalArgumentException("Finish the current round before replanning.");
        }
        return state.schedule.played();
    }

    public void approveSchedule(long expectedRevision, SchedulePlan plan, boolean replan) {
        requirePlanRevision(expectedRevision);
        if (state.mode != (plan.request().fixed() ? StackingMode.ROUND_ROBIN : StackingMode.ROTATING_PARTNERS)) {
            throw new IllegalArgumentException("The proposal is for a different stacking mode.");
        }
        if (!replan && scheduledLineupsLocked()) {
            throw new IllegalArgumentException("Replan or end the current schedule first.");
        }
        if (replan && !scheduledLineupsLocked()) {
            throw new IllegalArgumentException("There is no active schedule to replan.");
        }
        List<SchedulePlan.PlayedRound> played = replan ? scheduleHistoryForReplan() : List.of();
        if (!state.roster.keySet().containsAll(plan.request().roster())
            || !availableScheduledCourts().containsAll(plan.request().courts())) {
            throw new IllegalArgumentException("A selected player or eligible court is no longer available.");
        }
        ScheduleRules.validate(plan, played);
        Map<UUID, Match.Result> results = replan ? state.schedule.results() : Map.of();
        change(() -> {
            state.courts.values().forEach(this::releaseCourt);
            state.schedule = new ScheduleProgress(plan, played, 0, results);
            dispatchScheduledRound();
        });
    }

    public void endScheduledPlay() {
        if (!scheduledLineupsLocked()) {
            throw new IllegalArgumentException("There is no active schedule.");
        }
        change(() -> {
            state.courts.values().forEach(this::releaseCourt);
            state.schedule = null;
            state.tournament = null;
        });
    }

    private void requirePlanRevision(long expected) {
        if (revision != expected) {
            throw new IllegalArgumentException("The session changed. Review the current state and try again.");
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

    public Player addPlayer(String name, Double estimate) {
        var player = new Player(UUID.randomUUID(), validatedName(name));
        var initial = estimate == null ? Map.<UUID, Rating>of()
            : Map.of(player.id(), new Rating(estimate, 0, false));
        registerPlayers(List.of(player), initial);
        return player;
    }

    public OptionalDouble skillEstimate(UUID player) {
        Rating rating = state.skills.get(player);
        return rating == null ? OptionalDouble.empty() : OptionalDouble.of(rating.estimate());
    }

    public void setSkillEstimate(UUID player, double estimate) {
        if (!state.roster.containsKey(player)) {
            throw new IllegalArgumentException("That player is no longer in the session.");
        }
        CourtState court = courtOf(player);
        Rating previous = state.skills.get(player);
        Rating correction = new Rating(estimate, previous == null ? 0 : previous.games(), false);
        if (!correction.equals(previous)) {
            change(() -> {
                state.skills.put(player, correction);
                if (court != null && court.activeMatch != null && court.activeMatch.mode() == StackingMode.SKILL_BASED) {
                    refreshParticipantDetails(court);
                    court.skillAtStart = Arrays.stream(court.slots).map(state.skills::get).toList();
                }
            });
        }
    }

    public List<Player> addPlayers(List<String> names) {
        List<Player> players = names.stream().map(OpenPlaySession::validatedName)
            .map(name -> new Player(UUID.randomUUID(), name)).toList();
        return registerPlayers(players, Map.of());
    }

    public List<Player> registerPlayerLines(String input) {
        var players = new ArrayList<Player>();
        var ratings = new LinkedHashMap<UUID, Rating>();
        var lines = input.lines().toList();
        for (int index = 0; index < lines.size(); index++) {
            String name = lines.get(index).stripTrailing();
            if (name.isBlank()) {
                continue;
            }
            String estimate = "";
            if (state.mode == StackingMode.SKILL_BASED) {
                var separator = RATING_SEPARATOR.matcher(name);
                int start = -1;
                int end = -1;
                while (separator.find()) {
                    start = separator.start();
                    end = separator.end();
                }
                if (start >= 0) {
                    estimate = name.substring(end).strip();
                    name = name.substring(0, start);
                }
            }
            try {
                var player = new Player(UUID.randomUUID(), validatedName(name));
                if (!estimate.isEmpty() && !estimate.equalsIgnoreCase("NR")) {
                    if (!DECIMAL_RATING.matcher(estimate).matches()) {
                        throw new IllegalArgumentException("Enter a decimal skill estimate from 2.0 to 7.0 or NR.");
                    }
                    ratings.put(player.id(), new Rating(Double.parseDouble(estimate), 0, false));
                }
                players.add(player);
            } catch (NumberFormatException invalid) {
                throw new IllegalArgumentException("Line " + (index + 1) + " — Enter a number from 2.0 to 7.0 or NR.", invalid);
            } catch (IllegalArgumentException invalid) {
                throw new IllegalArgumentException("Line " + (index + 1) + " — " + invalid.getMessage(), invalid);
            }
        }
        return registerPlayers(List.copyOf(players), ratings);
    }

    private List<Player> registerPlayers(List<Player> players, Map<UUID, Rating> initialSkills) {
        if (players.isEmpty()) {
            return players;
        }
        change(() -> {
            releasePending();
            state.skills.putAll(initialSkills);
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
            if (court != null && court.activeMatch != null) {
                refreshParticipantDetails(court);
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
        if (state.schedule != null && scheduledLineupsLocked() && state.schedule.plan().request().roster().contains(player)) {
            throw new IllegalArgumentException("Replan without this player before removing them.");
        }
        if (state.tournament != null && scheduledLineupsLocked()
            && state.tournament.bracket().teams().stream().anyMatch(team -> team.players().contains(player))) {
            throw new IllegalArgumentException("Finish or end the tournament before removing a bracket player.");
        }
        CourtState court = courtOf(player);
        change(() -> {
            releasePending();
            if (court != null) {
                int slot = Arrays.asList(court.slots).indexOf(player);
                replace(new CourtSlot(court.court.number(), slot), null);
            } else {
                state.waiting.remove(player);
            }
            state.roster.remove(player);
            state.gamesPlayed.remove(player);
            state.skills.remove(player);
            state.skillPartners.keySet().removeIf(pair -> pair.players().contains(player));
            state.skillOpponents.keySet().removeIf(pair -> pair.players().contains(player));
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

    public void resetSession() {
        state = new State();
        nextCourtNumber = 1;
        createCourt();
        sessionId = UUID.randomUUID();
        history.clear();
        undoHistory.clear();
        revision++;
    }

    private Court createCourt() {
        Court court = new Court(nextCourtNumber++);
        state.courts.put(court.number(), new CourtState(court));
        fillCourts();
        return court;
    }

    public boolean removeCourt(int courtNumber) {
        CourtState court = state.courts.get(courtNumber);
        if (court == null || courtReservedForEvent(courtNumber)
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
            if (state.schedule != null && !state.schedule.finished()) {
                dispatchScheduledRound();
            } else {
                fillCourts();
            }
        });
    }

    public void fillAvailableCourts() {
        if (state.mode.isScheduled()) {
            return;
        }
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
        CourtState sameSide = null;
        Match.Team retainedSide = null;
        int retainedWins = 0;
        if (source instanceof CourtSlot from && target instanceof CourtSlot to
            && from.courtNumber() == to.courtNumber() && from.slot() / 2 == to.slot() / 2 && occupant != null) {
            sameSide = requireCourt(from.courtNumber());
            retainedSide = sameSide.retainedSide;
            retainedWins = sameSide.retainedWins;
        }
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
        if (sameSide != null) {
            sameSide.retainedSide = retainedSide;
            sameSide.retainedWins = retainedWins;
        }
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
        if (mode == null || !mode.isAvailable()) {
            throw new IllegalArgumentException("Choose an available stacking mode.");
        }
        if (state.mode != mode) {
            if (scheduledLineupsLocked()) {
                throw new IllegalArgumentException("Finish or explicitly end the active schedule first.");
            }
            change(() -> {
                releasePending();
                state.schedule = null;
                state.tournament = null;
                state.mode = mode;
                if (mode.isScheduled()) {
                    state.courts.values().forEach(CourtState::lineupChanged);
                }
                if (mode == StackingMode.SKILL_BASED) {
                    fillSkillCourts();
                }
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

    /** Compatibility entry point for callers that explicitly requested a start. */
    public Match startMatch(int courtNumber) {
        return readyMatch(courtNumber).orElseThrow(() -> new IllegalArgumentException("That court has no active match."));
    }

    public Optional<Match> readyMatch(int courtNumber) {
        return Optional.ofNullable(requireCourt(courtNumber).activeMatch);
    }

    private void activateFullCourts() {
        for (CourtState court : state.courts.values()) {
            if (court.activeMatch != null || court.count() != SLOT_COUNT
                || (state.mode.isScheduled() && !matchesFixture(court))) {
                continue;
            }
            var players = Arrays.stream(court.slots).map(state.roster::get).toList();
            court.activeMatch = new Match(UUID.randomUUID(), court.court.number(), players, state.mode);
            if (state.mode == StackingMode.SKILL_BASED) {
                initializeSkill(List.of(court.slots));
                court.skillAtStart = Arrays.stream(court.slots).map(state.skills::get).toList();
            }
            court.activeWinLimit = state.mode == StackingMode.WINNER_STAYS ? state.winnerStaysLimit : 0;
        }
    }

    private void refreshParticipantDetails(CourtState court) {
        Match current = court.activeMatch;
        var players = Arrays.stream(court.slots).map(state.roster::get).toList();
        court.activeMatch = new Match(UUID.randomUUID(), current.courtNumber(), players, current.mode(), current.startedAt());
    }

    /** Invalidates the result identity and immediately reconciles the full court. */
    public void cancelMatch(int courtNumber, UUID matchId) {
        CourtState court = requireActiveMatch(courtNumber, matchId);
        change(court::lineupChanged);
    }

    public Match.Result completeMatch(int courtNumber, UUID matchId, Match.Team winner, Match.Score score) {
        CourtState court = requireCourt(courtNumber);
        Match match = court.activeMatch;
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
            if (match.mode() == StackingMode.TOURNAMENT) {
                completeTournamentGame(court, result);
            } else if (match.mode().isRoundSchedule()) {
                completeScheduledFixture(court, result);
            } else if (match.mode() == StackingMode.WINNER_STAYS) {
                rotateWinnerStays(court, match, winner);
            } else if (match.mode() == StackingMode.SKILL_BASED) {
                finishSkillMatch(court, match, winner);
            } else {
                court.resetStreak();
                vacate(court, 0, SLOT_COUNT);
                rotateReturningPlayers(court, match, winner);
            }
            court.activeWinLimit = 0;
        });
        return result;
    }

    private void completeTournamentGame(CourtState court, Match.Result result) {
        var results = new LinkedHashMap<>(state.tournament.results());
        results.put(court.fixture, result);
        state.tournament = new TournamentProgress(state.tournament.bracket(), results);
        releaseCourt(court);
        dispatchTournament();
    }

    private void completeScheduledFixture(CourtState court, Match.Result result) {
        ScheduleProgress progress = state.schedule;
        var results = new LinkedHashMap<>(progress.results());
        results.put(court.fixture, result);
        releaseCourt(court);
        SchedulePlan.Round round = progress.plan().rounds().get(progress.currentRound());
        int next = progress.currentRound();
        var played = new ArrayList<>(progress.played());
        boolean complete = round.fixtures().stream().allMatch(fixture -> results.containsKey(fixture.id()));
        if (complete) {
            next++;
            played.add(new SchedulePlan.PlayedRound(round, progress.plan().request()));
        }
        state.schedule = new ScheduleProgress(progress.plan(), played, next, results);
        if (complete) {
            dispatchScheduledRound();
        }
    }

    private void dispatchScheduledRound() {
        ScheduleProgress progress = state.schedule;
        if (!progress.finished()) {
            for (var fixture : progress.plan().rounds().get(progress.currentRound()).fixtures()) {
                if (progress.results().containsKey(fixture.id())) {
                    continue;
                }
                CourtState court = requireCourt(fixture.court());
                if (court.count() == 0 && !court.autofillPaused && state.waiting.containsAll(fixture.players())) {
                    assignFixture(court, fixture.id(), fixture.players());
                } else if (!fixture.id().equals(court.fixture)) {
                    court.fixture = fixture.id();
                    court.lineupChanged();
                }
            }
        }
    }

    private void assignFixture(CourtState court, UUID fixture, List<UUID> players) {
        if (court.count() != 0 || court.autofillPaused || !state.waiting.containsAll(players)) {
            throw new IllegalStateException("A scheduled court or player is unavailable.");
        }
        state.waiting.removeAll(players);
        players.toArray(court.slots);
        court.fixture = fixture;
        court.lineupChanged();
    }

    private void releaseCourt(CourtState court) {
        Arrays.stream(court.slots).filter(Objects::nonNull).forEach(state.waiting::add);
        vacate(court, 0, SLOT_COUNT);
        court.resetStreak();
        court.fixture = null;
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
            appendShuffledPlayers(match);
            fillQueueOrder(court);
        }
    }

    private void appendShuffledPlayers(Match match) {
        var returning = new ArrayList<>(match.players().stream().map(Player::id).toList());
        Collections.shuffle(returning, random);
        state.waiting.addAll(returning);
    }

    private void finishSkillMatch(CourtState court, Match match, Match.Team winner) {
        var updated = AdaptiveSkill.finish(court.skillAtStart, winner);
        var players = match.players().stream().map(Player::id).toList();
        for (int slot = 0; slot < SLOT_COUNT; slot++) {
            state.skills.put(players.get(slot), updated.get(slot));
        }
        state.skillPartners.merge(new DoublesTeam(players.get(0), players.get(1)), 1, Integer::sum);
        state.skillPartners.merge(new DoublesTeam(players.get(2), players.get(3)), 1, Integer::sum);
        for (int top = 0; top < 2; top++) {
            for (int bottom = 2; bottom < SLOT_COUNT; bottom++) {
                state.skillOpponents.merge(new DoublesTeam(players.get(top), players.get(bottom)), 1, Integer::sum);
            }
        }
        court.skillAtStart = List.of();
        court.resetStreak();
        vacate(court, 0, SLOT_COUNT);
        appendShuffledPlayers(match);
        if (state.mode == StackingMode.SKILL_BASED) {
            fillSkillCourts();
        } else {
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
            activateFullCourts();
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
        if (state.mode.isScheduled()) {
            if (state.mode == StackingMode.TOURNAMENT) {
                dispatchTournament();
            }
            return;
        }
        if (state.mode == StackingMode.WIN_WIN_LOSE_LOSE) {
            if (state.courts.values().stream().anyMatch(this::canReleaseFor)) {
                releasePending();
            }
            for (CourtState court : state.courts.values()) {
                fillWwllCourt(court);
            }
            return;
        }
        if (state.mode == StackingMode.SKILL_BASED) {
            fillSkillCourts();
        } else {
            state.courts.values().forEach(this::fillQueueOrder);
        }
    }

    private void initializeSkill(List<UUID> players) {
        if (players.stream().anyMatch(id -> !state.skills.containsKey(id))) {
            double median = AdaptiveSkill.median(List.copyOf(state.skills.values()));
            for (UUID player : players) {
                state.skills.putIfAbsent(player, new Rating(median, 0, true));
            }
        }
    }

    private void fillSkillCourts() {
        var empty = new ArrayList<CourtState>();
        for (CourtState court : state.courts.values()) {
            if (!court.autofillPaused && court.activeMatch == null && court.count() < SLOT_COUNT) {
                if (court.count() == 0) {
                    empty.add(court);
                } else {
                    fillPartialSkillCourt(court);
                }
            }
        }
        int groups = Math.min(empty.size(), state.waiting.size() / SLOT_COUNT);
        if (groups == 0) {
            return;
        }
        var head = state.waiting.subList(0, groups * SLOT_COUNT);
        var admitted = new ArrayList<>(head);
        head.clear();
        initializeSkill(admitted);
        admitted.sort(Comparator.comparingDouble(id -> state.skills.get(id).estimate()));
        for (int i = 0; i < groups; i++) {
            var group = admitted.subList(i * SLOT_COUNT, (i + 1) * SLOT_COUNT);
            var lineup = AdaptiveSkill.pair(group, state.skills, state.skillPartners, state.skillOpponents, random);
            CourtState court = empty.get(i);
            lineup.toArray(court.slots);
            court.lineupChanged();
        }
    }

    private void fillPartialSkillCourt(CourtState court) {
        int vacancies = SLOT_COUNT - (int) court.count();
        if (state.waiting.size() < vacancies) {
            return;
        }
        UUID[] lineup = court.slots.clone();
        for (int slot = 0; slot < SLOT_COUNT; slot++) {
            if (lineup[slot] == null) {
                lineup[slot] = state.waiting.removeFirst();
            }
        }
        initializeSkill(List.of(lineup));
        var choices = AdaptiveSkill.partitionsKeepingSlots(lineup, court.slots);
        var selected = AdaptiveSkill.best(choices, state.skills, state.skillPartners, state.skillOpponents, random);
        selected.toArray(court.slots);
        court.lineupChanged();
    }

    private boolean canFill(CourtState court) {
        if (state.mode == StackingMode.SKILL_BASED) {
            return !court.autofillPaused && court.activeMatch == null && court.count() < SLOT_COUNT
                && state.waiting.size() >= SLOT_COUNT - court.count();
        }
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
                Match.Team side = slot.slot() < 2 ? Match.Team.A : Match.Team.B;
                if (side == court.retainedSide) {
                    court.resetStreak();
                }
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
        return located.equals(state.roster.keySet()) && validScheduledAssignments()
            && located.containsAll(state.skills.keySet())
            && validSkillHistory(state.skillPartners, located)
            && validSkillHistory(state.skillOpponents, located)
            && state.fixedPartners.entrySet().stream().allMatch(pair -> !pair.getKey().equals(pair.getValue())
                && located.contains(pair.getKey()) && pair.getKey().equals(state.fixedPartners.get(pair.getValue())))
            && state.gamesPlayed.entrySet().stream().allMatch(game -> located.contains(game.getKey()) && game.getValue() > 0)
            && state.partnerships.entrySet().stream().allMatch(pair -> located.contains(pair.getKey().first())
                && located.contains(pair.getKey().second()) && pair.getValue() > 0);
    }

    private static boolean validSkillHistory(Map<DoublesTeam, Integer> history, Set<UUID> roster) {
        return history.entrySet().stream().allMatch(pair -> roster.contains(pair.getKey().first())
            && roster.contains(pair.getKey().second()) && pair.getValue() > 0);
    }

    private boolean validScheduledAssignments() {
        boolean eventLocked = scheduledLineupsLocked();
        var assigned = new HashSet<UUID>();
        for (CourtState court : state.courts.values()) {
            if (court.fixture != null && (!eventLocked || !assigned.add(court.fixture)
                || (court.activeMatch != null && !matchesFixture(court)))) {
                return false;
            }
        }
        if (!eventLocked) {
            return true;
        }
        if (state.schedule != null) {
            var remaining = state.schedule.plan().rounds().get(state.schedule.currentRound()).fixtures().stream()
                .filter(fixture -> !state.schedule.results().containsKey(fixture.id())).toList();
            return state.mode.isRoundSchedule() && assigned.size() == remaining.size()
                && remaining.stream().allMatch(fixture -> fixture.id().equals(requireCourt(fixture.court()).fixture));
        }
        var ready = state.tournament.games().stream().filter(TournamentBracket.Game::ready).toList();
        return state.mode == StackingMode.TOURNAMENT && assigned.stream()
            .allMatch(id -> ready.stream().anyMatch(game -> game.id().equals(id)));
    }

    private boolean matchesFixture(CourtState court) {
        if (court.fixture == null || court.count() != SLOT_COUNT) {
            return false;
        }
        List<UUID> expected = state.schedule != null && !state.schedule.finished()
            ? state.schedule.plan().rounds().get(state.schedule.currentRound()).fixtures().stream()
                .filter(fixture -> fixture.id().equals(court.fixture)).map(SchedulePlan.Fixture::players).findFirst().orElse(List.of())
            : state.tournament == null ? List.of() : state.tournament.games().stream()
                .filter(game -> game.ready() && game.id().equals(court.fixture))
                .map(TournamentBracket.Game::players).findFirst().orElse(List.of());
        if (expected.isEmpty()) {
            return false;
        }
        var top = new DoublesTeam(court.slots[0], court.slots[1]);
        var bottom = new DoublesTeam(court.slots[2], court.slots[3]);
        return Set.of(top, bottom).equals(Set.of(new DoublesTeam(expected.get(0), expected.get(1)),
            new DoublesTeam(expected.get(2), expected.get(3))));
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
        private final Map<UUID, Rating> skills = new LinkedHashMap<>();
        private final Map<DoublesTeam, Integer> skillPartners = new LinkedHashMap<>();
        private final Map<DoublesTeam, Integer> skillOpponents = new LinkedHashMap<>();
        private Pending pending;
        private ScheduleProgress schedule;
        private TournamentProgress tournament;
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
            copy.skills.putAll(skills);
            copy.skillPartners.putAll(skillPartners);
            copy.skillOpponents.putAll(skillOpponents);
            copy.pending = pending;
            copy.schedule = schedule;
            copy.tournament = tournament;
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
        private List<Rating> skillAtStart = List.of();
        private UUID fixture;
        private Match.Team retainedSide;
        private int retainedWins;
        private int activeWinLimit;

        private CourtState(Court court) {
            this.court = court;
        }

        private void lineupChanged() {
            activeMatch = null;
            skillAtStart = List.of();
            activeWinLimit = 0;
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
            copy.skillAtStart = skillAtStart;
            copy.fixture = fixture;
            copy.retainedSide = retainedSide;
            copy.retainedWins = retainedWins;
            copy.activeWinLimit = activeWinLimit;
            return copy;
        }
    }
}
