package com.stackanddink.core;

import com.stackanddink.core.SchedulePlan.Fixture;
import com.stackanddink.core.SchedulePlan.PlayedRound;
import com.stackanddink.core.SchedulePlan.Request;
import com.stackanddink.core.SchedulePlan.Round;
import com.stackanddink.core.ScheduleFairness.Score;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.function.BooleanSupplier;

/** Bounded search over round sizes, participating entrants, and eligible pairings. */
public final class ScheduleSearch {
    private static final int MAX_ROUNDS = 120;
    private static final int MAX_ENTRANTS = 64;

    public enum Status { FOUND, INFEASIBLE, EXHAUSTED, CANCELLED }

    public record Result(Status status, SchedulePlan plan, String detail, long nodes) {}

    public record Limits(long nodes, Duration time, BooleanSupplier cancelled) {
        public Limits {
            if (nodes < 1 || time.isZero() || time.isNegative()) {
                throw new IllegalArgumentException("Give the search a positive node and time budget.");
            }
        }

        public static Limits interactive(BooleanSupplier cancelled) {
            return new Limits(700_000, Duration.ofSeconds(4), cancelled);
        }
    }

    private record Pairing(int first, int second, int cycle) {}

    private record Shape(int rounds, int matches) {}

    private static final class Stopped extends RuntimeException {
        private final Status status;

        Stopped(Status status) {
            super(null, null, false, false);
            this.status = status;
        }
    }

    private final Request request;
    private final List<PlayedRound> completed;
    private final Limits limits;
    private final long started = System.nanoTime();
    private final long timeBudget;
    private final int participants;
    private final int perMatch;
    private final int courts;
    private final int[] initialStreaks;
    private final BitSet initialUsed = new BitSet();
    private final int cycleSize;
    private final int initialCycle;
    private final ScheduleFairness fairness;
    private final int[] initialGames;
    private final List<List<Pairing>> path = new ArrayList<>();
    private List<List<Pairing>> best;
    private Score bestScore;
    private long nodes;
    private long attemptLimit;
    private boolean idealOnly;
    private boolean improve;
    private Shape shape;

    private ScheduleSearch(Request request, List<PlayedRound> completed, Limits limits) {
        this.request = request;
        this.completed = List.copyOf(completed);
        this.limits = limits;
        this.timeBudget = limits.time().toNanos();
        participants = request.entrants().size();
        perMatch = request.fixed() ? 2 : 4;
        courts = Math.min(request.courts().size(), participants / perMatch);
        initialStreaks = ScheduleRules.initialStreaks(request, completed);
        fairness = new ScheduleFairness(request, completed);
        initialGames = fairness.initialGames();
        cycleSize = participants * (participants - 1) / 2;
        if (request.fixed()) {
            var current = ScheduleRules.currentCycle(request, completed);
            initialCycle = current.number();
            for (var matchup : current.used()) {
                var sides = List.copyOf(matchup.teams());
                initialUsed.set(edge(request.teams().indexOf(sides.get(0)), request.teams().indexOf(sides.get(1))));
            }
        } else {
            initialCycle = 0;
            for (DoublesTeam team : ScheduleRules.previousPartners(completed)) {
                int first = request.players().indexOf(team.first());
                int second = request.players().indexOf(team.second());
                if (first >= 0 && second >= 0) {
                    initialUsed.set(edge(first, second));
                }
            }
        }
    }

    public static Result generate(Request request, List<PlayedRound> completed, Limits limits) {
        if (limits.cancelled().getAsBoolean()) {
            return new Result(Status.CANCELLED, null, "Generation cancelled.", 0);
        }
        int entrants = request.entrants().size();
        int requiredMatches = request.count();
        if (!request.fixed() && requiredMatches > (long) entrants * (entrants - 1) / 4) {
            return new Result(Status.INFEASIBLE, null,
                "The requested length exceeds the number of unique teammate pairs.", 0);
        }
        if (request.fixed() && entrants == 6 && request.courts().size() == 1
            && request.count() >= 4 && completed.isEmpty()) {
            return new Result(Status.INFEASIBLE, null,
                "With six teams on one court, each three-round window must include all six teams. "
                    + "Round four would repeat round one before the cycle ends. Try two courts or at most three rounds.",
                0);
        }
        int smallestRoundCount = request.length() == SchedulePlan.Length.ROUNDS ? request.count()
            : Math.ceilDiv(request.count(), Math.min(request.courts().size(), entrants / (request.fixed() ? 2 : 4)));
        if (entrants > MAX_ENTRANTS || smallestRoundCount > MAX_ROUNDS) {
            return new Result(Status.EXHAUSTED, null, "Request exceeds the search limits of 64 entrants or 120 rounds.", 0);
        }
        return new ScheduleSearch(request, completed, limits).run();
    }

    private Result run() {
        List<Shape> shapes = shapes();
        boolean unsearched = request.length() == SchedulePlan.Length.MATCHES && request.count() > MAX_ROUNDS;
        try {
            for (Shape candidate : shapes) {
                shape = candidate;
                idealOnly = true;
                improve = false;
                if (attempt(12_000)) {
                    return found();
                }
                idealOnly = false;
                improve = best != null;
                long budget = best == null && shapes.size() == 1 ? limits.nodes()
                    : Math.max(30_000, limits.nodes() / shapes.size());
                if (attempt(budget)) {
                    if (bestScore.ideal()) {
                        return found();
                    }
                    improve = true;
                    if (attempt(Math.max(40_000, limits.nodes() / shapes.size()))) {
                        return found();
                    }
                }
                unsearched |= nodes >= attemptLimit;
            }
        } catch (Stopped stop) {
            if (stop.status == Status.EXHAUSTED && best != null) {
                return found();
            }
            return unfinished(stop.status);
        } catch (StackOverflowError exceededStack) {
            if (best != null) {
                return found();
            }
            return new Result(Status.EXHAUSTED, null,
                "The request exceeded the search depth. Feasibility is unknown. Try a shorter plan.", nodes);
        }
        if (best != null) {
            return found();
        }
        return unsearched ? unfinished(Status.EXHAUSTED) : new Result(Status.INFEASIBLE, null,
            shapes.isEmpty()
                ? "The requested length conflicts with court capacity, partner availability, streak limits or explicit targets."
                : "No arrangement satisfies the unique matchups or partnerships, two-round streak limits and request constraints.",
            nodes);
    }

    private boolean attempt(long allowance) {
        path.clear();
        attemptLimit = nodes + allowance;
        try {
            return searchRound(0, shape.matches(), initialGames, initialStreaks,
                (BitSet) initialUsed.clone(), initialCycle, Score.ZERO);
        } catch (Stopped stop) {
            if (stop.status == Status.EXHAUSTED && nodes >= attemptLimit && nodes < limits.nodes()
                && System.nanoTime() - started < timeBudget) {
                return false;
            }
            throw stop;
        }
    }

    private Result unfinished(Status status) {
        return new Result(status, null, status == Status.CANCELLED ? "Generation cancelled."
            : "Search budget reached. Feasibility is unknown. Try a different match, round or court count.", nodes);
    }

    private List<Shape> shapes() {
        var result = new ArrayList<Shape>();
        int firstRound = request.length() == SchedulePlan.Length.ROUNDS ? request.count()
            : Math.ceilDiv(request.count(), courts);
        int lastRound = request.length() == SchedulePlan.Length.ROUNDS ? request.count()
            : Math.min(MAX_ROUNDS, request.count());
        for (int rounds = firstRound; rounds <= lastRound; rounds++) {
            int min = rounds;
            int max = rounds * courts;
            int minAppearances = 0;
            int maxAppearances = 0;
            for (int streak : initialStreaks) {
                minAppearances += minimumPlays(rounds, streak);
                maxAppearances += maximumPlays(rounds, streak);
            }
            min = Math.max(min, Math.ceilDiv(minAppearances, perMatch));
            max = Math.min(max, maxAppearances / perMatch);
            if (!request.fixed()) {
                max = Math.min(max, (cycleSize - initialUsed.cardinality()) / 2);
            }
            if (request.length() == SchedulePlan.Length.MATCHES) {
                min = Math.max(min, request.count());
                max = Math.min(max, request.count());
            }
            if (!targetsPossible(rounds)) {
                continue;
            }
            for (int matches = max; matches >= min; matches--) {
                result.add(new Shape(rounds, matches));
            }
        }
        return result;
    }

    private boolean targetsPossible(int rounds) {
        for (var entry : request.targets().entrySet()) {
            int round = entry.getKey();
            var target = entry.getValue();
            if (round > rounds || target.minimum() > maximumPlays(round, 0)
                || target.maximum() < minimumPlays(round, 0)
                || (long) target.minimum() * participants > (long) round * courts * perMatch
                || (long) target.maximum() * participants < (long) round * perMatch) {
                return false;
            }
        }
        return true;
    }

    private Result found() {
        var rounds = new ArrayList<Round>();
        for (List<Pairing> choices : best) {
            var fixtures = new ArrayList<Fixture>();
            if (request.fixed()) {
                for (Pairing pair : choices) {
                    fixtures.add(new Fixture(UUID.randomUUID(), request.courts().get(fixtures.size()),
                        request.teams().get(pair.first()), request.teams().get(pair.second()), pair.cycle()));
                }
            } else {
                for (int i = 0; i < choices.size(); i += 2) {
                    fixtures.add(new Fixture(UUID.randomUUID(), request.courts().get(fixtures.size()),
                        rotatingTeam(choices.get(i)), rotatingTeam(choices.get(i + 1)), 0));
                }
            }
            rounds.add(new Round(fixtures));
        }
        var plan = new SchedulePlan(request, rounds);
        var report = ScheduleRules.validate(plan, completed);
        long missed = report.checkpoints().stream().filter(check -> check.exact() && !check.balanced()).count();
        return new Result(Status.FOUND, plan, bestScore.ideal() ? "Every planned match meets its participation target."
            : "Valid schedule. " + missed + " equality checkpoint(s) missed. Largest planned difference: "
                + bestScore.largestDisparity() + ". Review participation before approving.", nodes);
    }

    private DoublesTeam rotatingTeam(Pairing pair) {
        return new DoublesTeam(request.players().get(pair.first()), request.players().get(pair.second()));
    }

    private boolean searchRound(int round, int remaining, int[] games, int[] streaks, BitSet used, int cycle, Score score) {
        visit();
        if (round == shape.rounds()) {
            if (remaining == 0 && (bestScore == null || score.compareTo(bestScore) < 0)) {
                bestScore = score;
                best = List.copyOf(path);
            }
            return remaining == 0 && (!improve || score.ideal());
        }
        int laterRounds = shape.rounds() - round - 1;
        int min = Math.max(1, remaining - laterRounds * courts);
        int max = Math.min(courts, remaining - laterRounds);
        int resting = (int) Arrays.stream(streaks).filter(streak -> streak == -2).count();
        int available = (int) Arrays.stream(streaks).filter(streak -> streak != 2).count();
        min = Math.max(min, Math.ceilDiv(resting, perMatch));
        max = Math.min(max, available / perMatch);
        Integer[] order = new Integer[participants];
        for (int i = 0; i < participants; i++) {
            order[i] = i;
        }
        Arrays.sort(order, Comparator.<Integer>comparingInt(i -> streaks[i] == -2 ? 0 : streaks[i] == 2 ? 2 : 1)
            .thenComparingInt(i -> games[i]).thenComparingInt(i -> streaks[i])
            .thenComparingInt(i -> Math.floorMod(i - round, participants)));
        int preferred = Math.clamp(Math.ceilDiv(remaining, laterRounds + 1), min, Math.max(min, max));
        for (int distance = 0; distance <= max - min; distance++) {
            int first = preferred - distance;
            int second = preferred + distance;
            if (first >= min && first <= max && chooseEntrants(order, 0, first * perMatch,
                new BitSet(), round, remaining - first, games, streaks, used, cycle, score)) {
                return true;
            }
            if (distance != 0 && second <= max && chooseEntrants(order, 0, second * perMatch,
                new BitSet(), round, remaining - second, games, streaks, used, cycle, score)) {
                return true;
            }
        }
        return false;
    }

    private boolean chooseEntrants(Integer[] order, int index, int needed, BitSet playing, int round,
                                   int remaining, int[] games, int[] streaks, BitSet used, int cycle, Score score) {
        visit();
        if (needed == 0) {
            if (index < order.length && streaks[order[index]] == -2) {
                return false;
            }
            int[] afterGames = games.clone();
            int[] afterStreaks = streaks.clone();
            for (int i = 0; i < participants; i++) {
                afterStreaks[i] = ScheduleRules.nextStreak(streaks[i], playing.get(i));
                if (playing.get(i)) {
                    afterGames[i]++;
                }
            }
            int matches = shape.matches() - remaining;
            if (!worthExploring(score.include(fairness.target(matches), fairness.measure(afterGames, matches)))) {
                return false;
            }
            return countsFit(round + 1, remaining, afterGames, afterStreaks)
                && pairEntrants(playing, new ArrayList<>(), round, remaining, games, afterStreaks, used, cycle, score);
        }
        if (order.length - index < needed || streaks[order[index]] == 2) {
            return false;
        }
        int entrant = order[index];
        playing.set(entrant);
        boolean success = chooseEntrants(order, index + 1, needed - 1, playing, round, remaining,
            games, streaks, used, cycle, score);
        playing.clear(entrant);
        return success || (streaks[entrant] != -2 && chooseEntrants(order, index + 1, needed, playing,
            round, remaining, games, streaks, used, cycle, score));
    }

    private boolean countsFit(int round, int remaining, int[] games, int[] streaks) {
        for (var check : request.targets().entrySet()) {
            if (check.getKey() >= round && !withinReach(games, streaks, check.getKey() - round,
                check.getValue().minimum(), check.getValue().maximum())) {
                return false;
            }
        }
        int left = shape.rounds() - round;
        int min = 0;
        int max = 0;
        for (int streak : streaks) {
            min += minimumPlays(left, streak);
            max += maximumPlays(left, streak);
        }
        return remaining * perMatch >= min && remaining * perMatch <= max;
    }

    private boolean withinReach(int[] games, int[] streaks, int rounds, int min, int max) {
        for (int i = 0; i < games.length; i++) {
            int segmentGames = games[i] - initialGames[i];
            if (segmentGames + maximumPlays(rounds, streaks[i]) < min
                || segmentGames + minimumPlays(rounds, streaks[i]) > max) {
                return false;
            }
        }
        return true;
    }

    private static int minimumPlays(int rounds, int streak) {
        return (rounds + Math.max(0, -streak)) / 3;
    }

    private static int maximumPlays(int rounds, int streak) {
        return rounds - (rounds + Math.max(0, streak)) / 3;
    }

    private boolean pairEntrants(BitSet unmatched, List<Pairing> pairs, int round, int remaining,
                                 int[] games, int[] streaks, BitSet used, int cycle, Score score) {
        visit();
        if (unmatched.isEmpty()) {
            return evaluateRound(pairs, round, remaining, games, streaks, used, cycle, score);
        }
        // When a cycle can wrap inside this round, an edge among later entrants may have to go first.
        boolean canWrap = request.fixed() && cycleSize - used.cardinality() < unmatched.cardinality() / 2;
        for (int first = unmatched.nextSetBit(0); first >= 0; first = unmatched.nextSetBit(first + 1)) {
            unmatched.clear(first);
            for (int second = unmatched.nextSetBit(first + 1); second >= 0;
                 second = unmatched.nextSetBit(second + 1)) {
                int edge = edge(first, second);
                if (used.get(edge)) {
                    continue;
                }
                unmatched.clear(second);
                pairs.add(new Pairing(first, second, cycle));
                used.set(edge);
                boolean nextCycle = request.fixed() && used.cardinality() == cycleSize;
                boolean success = pairEntrants(unmatched, pairs, round, remaining, games, streaks,
                    nextCycle ? new BitSet() : used, nextCycle ? cycle + 1 : cycle, score);
                used.clear(edge);
                pairs.removeLast();
                unmatched.set(second);
                if (success) {
                    unmatched.set(first);
                    return true;
                }
            }
            unmatched.set(first);
            if (!canWrap) {
                break;
            }
        }
        return false;
    }

    private boolean evaluateRound(List<Pairing> pairs, int round, int remaining, int[] games, int[] streaks,
                                  BitSet used, int cycle, Score score) {
        var ordered = new ArrayList<>(pairs);
        // Keep fixed-team cycle boundaries in order. Within a cycle, give the lowest counts the first fixtures.
        ordered.sort(Comparator.comparingInt(Pairing::cycle)
            .thenComparingInt(pair -> games[pair.first()] + games[pair.second()])
            .thenComparingInt(pair -> Math.max(games[pair.first()], games[pair.second()])));
        var after = games.clone();
        int pairsPerMatch = request.fixed() ? 1 : 2;
        int matches = shape.matches() - remaining - pairs.size() / pairsPerMatch;
        for (int i = 0; i < ordered.size(); i++) {
            Pairing pair = ordered.get(i);
            after[pair.first()]++;
            after[pair.second()]++;
            if ((i + 1) % pairsPerMatch == 0) {
                matches++;
                score = score.include(fairness.target(matches), fairness.measure(after, matches));
                if (!worthExploring(score)) {
                    return false;
                }
            }
        }
        path.add(List.copyOf(ordered));
        boolean success = searchRound(round + 1, remaining, after, streaks, used, cycle, score);
        path.removeLast();
        return success;
    }

    private boolean worthExploring(Score score) {
        return (!idealOnly || score.ideal()) && (!improve || score.compareTo(bestScore) < 0);
    }

    private int edge(int first, int second) {
        return Math.min(first, second) * participants + Math.max(first, second);
    }

    private void visit() {
        if (limits.cancelled().getAsBoolean() || Thread.currentThread().isInterrupted()) {
            throw new Stopped(Status.CANCELLED);
        }
        if (nodes >= limits.nodes() || nodes >= attemptLimit || System.nanoTime() - started >= timeBudget) {
            throw new Stopped(Status.EXHAUSTED);
        }
        nodes++;
    }
}
