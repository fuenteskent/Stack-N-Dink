package com.stackanddink.core;

import com.stackanddink.core.SchedulePlan.Fixture;
import com.stackanddink.core.SchedulePlan.PlayedRound;
import com.stackanddink.core.SchedulePlan.Request;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Match-based participation targets for a new or continuing scheduled session. */
public final class ScheduleFairness {
    public record Target(int minimum, int maximum) {
        public boolean exact() { return minimum == maximum; }
    }

    public record Participation(int minimum, int maximum, int deviation) {
        public int disparity() { return maximum - minimum; }
    }

    record Score(int equalityDeviation, int largestDisparity, int totalDeviation) implements Comparable<Score> {
        static final Score ZERO = new Score(0, 0, 0);

        Score include(Target target, Participation actual) {
            return new Score(equalityDeviation + (target.exact() ? actual.deviation() : 0),
                Math.max(largestDisparity, actual.disparity()), totalDeviation + actual.deviation());
        }

        boolean ideal() { return equalityDeviation == 0 && largestDisparity <= 1 && totalDeviation == 0; }

        @Override public int compareTo(Score other) {
            int comparison = Integer.compare(equalityDeviation, other.equalityDeviation);
            if (comparison == 0) {
                comparison = Integer.compare(largestDisparity, other.largestDisparity);
            }
            return comparison == 0 ? Integer.compare(totalDeviation, other.totalDeviation) : comparison;
        }
    }

    private final List<List<UUID>> entrants;
    private final Map<List<UUID>, Integer> index = new LinkedHashMap<>();
    private final int[] initialGames;
    private final int[] historyFloor;
    private final int[] sortedFloor;
    private final int playedMatches;
    private final int perMatch;
    private final int appearancesSinceChange;

    public ScheduleFairness(Request request, List<PlayedRound> completed) {
        entrants = request.entrants();
        perMatch = request.fixed() ? 2 : 4;
        for (int i = 0; i < entrants.size(); i++) {
            index.put(entrants.get(i), i);
        }
        int start = completed.size();
        while (start > 0 && index.keySet().equals(new HashSet<>(completed.get(start - 1).request().entrants()))) {
            start--;
        }
        initialGames = new int[entrants.size()];
        historyFloor = new int[entrants.size()];
        int matches = 0;
        int earlierMatches = 0;
        for (int round = 0; round < completed.size(); round++) {
            for (Fixture fixture : completed.get(round).round().fixtures()) {
                add(initialGames, fixture);
                matches++;
                if (round < start) {
                    add(historyFloor, fixture);
                    earlierMatches++;
                }
            }
        }
        sortedFloor = historyFloor.clone();
        Arrays.sort(sortedFloor);
        playedMatches = matches;
        appearancesSinceChange = (matches - earlierMatches) * perMatch;
    }

    public int playedMatches() { return playedMatches; }

    public int equalityInterval() {
        int divisor = entrants.size();
        int remainder = perMatch;
        while (remainder != 0) {
            int next = divisor % remainder;
            divisor = remainder;
            remainder = next;
        }
        return entrants.size() / divisor;
    }

    public int firstEqualityMatch() {
        long threshold = (long) entrants.size() * sortedFloor[sortedFloor.length - 1]
            - Arrays.stream(sortedFloor).asLongStream().sum() - appearancesSinceChange;
        int first = Math.toIntExact(Math.max(1, Math.ceilDiv(threshold, perMatch)));
        int interval = equalityInterval();
        for (int matches = first; matches < first + interval; matches++) {
            if (target(matches).exact()) {
                return matches;
            }
        }
        return 0;
    }

    int[] initialGames() { return initialGames.clone(); }

    public Target target(int additionalMatches) {
        var level = level(additionalMatches);
        return new Target(level.minimum(), Math.max(level.maximum(), sortedFloor[sortedFloor.length - 1]));
    }

    // Distribute appearances since the roster change to the lowest historical counts first.
    private Target level(int additionalMatches) {
        long appearances = appearancesSinceChange + (long) additionalMatches * perMatch;
        int minimum = sortedFloor[0];
        if (minimum == sortedFloor[sortedFloor.length - 1]) {
            return new Target(Math.toIntExact(minimum + appearances / sortedFloor.length),
                Math.toIntExact(minimum + Math.ceilDiv(appearances, sortedFloor.length)));
        }
        int raised = 1;
        while (raised < sortedFloor.length) {
            long cost = (long) (sortedFloor[raised] - minimum) * raised;
            if (cost > appearances) {
                break;
            }
            appearances -= cost;
            minimum = sortedFloor[raised++];
        }
        return new Target(Math.toIntExact(minimum + appearances / raised),
            Math.toIntExact(minimum + Math.ceilDiv(appearances, raised)));
    }

    Participation measure(int[] games, int additionalMatches) {
        Target level = level(additionalMatches);
        int min = Integer.MAX_VALUE;
        int max = 0;
        int deviation = 0;
        for (int i = 0; i < games.length; i++) {
            min = Math.min(min, games[i]);
            max = Math.max(max, games[i]);
            int lower = Math.max(historyFloor[i], level.minimum());
            int upper = Math.max(historyFloor[i], level.maximum());
            deviation += Math.max(0, lower - games[i]) + Math.max(0, games[i] - upper);
        }
        return new Participation(min, max, deviation);
    }

    public Participation completedParticipation(SchedulePlan.Round round, Set<UUID> completedIds) {
        int[] games = initialGames();
        int matches = 0;
        for (Fixture fixture : round.fixtures()) {
            if (completedIds.contains(fixture.id())) {
                add(games, fixture);
                matches++;
            }
        }
        return measure(games, matches);
    }

    void add(int[] games, Fixture fixture) {
        if (perMatch == 2) {
            increment(games, fixture.top().players());
            increment(games, fixture.bottom().players());
        } else {
            fixture.players().forEach(player -> increment(games, List.of(player)));
        }
    }

    private void increment(int[] games, List<UUID> entrant) {
        Integer position = index.get(entrant);
        if (position != null) {
            games[position]++;
        }
    }

    Map<List<UUID>, Integer> distribution(int[] games) {
        var counts = new LinkedHashMap<List<UUID>, Integer>();
        for (int i = 0; i < games.length; i++) {
            counts.put(entrants.get(i), games[i]);
        }
        return java.util.Collections.unmodifiableMap(counts);
    }
}
