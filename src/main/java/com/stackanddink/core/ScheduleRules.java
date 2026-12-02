package com.stackanddink.core;

import com.stackanddink.core.SchedulePlan.PlayedRound;
import com.stackanddink.core.SchedulePlan.Request;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Validates fixtures directly and reports their measured participation. */
public final class ScheduleRules {
    public record Checkpoint(int round, int matches, int idealMinimum, int idealMaximum,
                             Map<List<UUID>, Integer> games) {
        public boolean balanced() {
            return games.values().stream().allMatch(count -> count >= idealMinimum && count <= idealMaximum);
        }
    }

    public record Report(List<Checkpoint> checkpoints, int maxPlay, int maxRest) {}

    record Opponents(Set<DoublesTeam> teams) {
        Opponents(DoublesTeam first, DoublesTeam second) {
            this(Set.of(first, second));
        }
    }

    record Cycle(int number, Set<Opponents> used) {}

    private ScheduleRules() {}

    static Cycle currentCycle(Request request, List<PlayedRound> completed) {
        Set<Opponents> used = new HashSet<>();
        int cycle = 1;
        for (PlayedRound previous : completed) {
            for (var fixture : previous.round().fixtures()) {
                if (fixture.cycle() > cycle) {
                    used.clear();
                    cycle = fixture.cycle();
                }
                if (request.teams().contains(fixture.top()) && request.teams().contains(fixture.bottom())) {
                    used.add(new Opponents(fixture.top(), fixture.bottom()));
                }
            }
        }
        if (used.size() == cycleSize(request.teams().size())) {
            return new Cycle(cycle + 1, Set.of());
        }
        return new Cycle(cycle, Set.copyOf(used));
    }

    static long cycleSize(int teams) {
        return (long) teams * (teams - 1) / 2;
    }

    static Set<DoublesTeam> previousPartners(List<PlayedRound> completed) {
        Set<DoublesTeam> partners = new HashSet<>();
        for (PlayedRound previous : completed) {
            for (var fixture : previous.round().fixtures()) {
                partners.add(fixture.top());
                partners.add(fixture.bottom());
            }
        }
        return partners;
    }

    static int[] initialStreaks(Request request, List<PlayedRound> completed) {
        var entrants = request.entrants();
        int[] streaks = new int[entrants.size()];
        for (int previous = Math.max(0, completed.size() - 2); previous < completed.size(); previous++) {
            PlayedRound played = completed.get(previous);
            var roster = new HashSet<>(played.request().entrants());
            var players = new HashSet<UUID>();
            played.round().fixtures().forEach(fixture -> players.addAll(fixture.players()));
            for (int i = 0; i < streaks.length; i++) {
                var entrant = entrants.get(i);
                streaks[i] = roster.contains(entrant) ? nextStreak(streaks[i], players.containsAll(entrant)) : 0;
            }
        }
        return streaks;
    }

    static int nextStreak(int current, boolean plays) {
        return plays ? Math.max(current, 0) + 1 : Math.min(current, 0) - 1;
    }

    public static Report validate(SchedulePlan plan, List<PlayedRound> completed) {
        Request request = plan.request();
        int rounds = plan.rounds().size();
        require(rounds > 0, "A plan needs at least one round.");
        require(request.count() == (request.length() == SchedulePlan.Length.ROUNDS ? rounds : plan.matches()),
            "The plan does not match the requested length.");
        require(request.targets().keySet().stream().allMatch(round -> round <= rounds),
            "A checkpoint falls after the last round.");
        var entrants = request.entrants();
        var roster = new HashSet<>(request.roster());
        var partners = request.fixed() ? Set.<DoublesTeam>of() : previousPartners(completed);
        Cycle previousCycle = request.fixed() ? currentCycle(request, completed) : new Cycle(0, Set.of());
        var opponents = new HashSet<>(previousCycle.used());
        int cycle = previousCycle.number();
        var ids = new HashSet<UUID>();
        completed.forEach(played -> played.round().fixtures().forEach(fixture -> ids.add(fixture.id())));
        int[] streaks = initialStreaks(request, completed);
        int[] games = new int[entrants.size()];
        int maxPlay = 0;
        int maxRest = 0;
        int matches = 0;
        var checkpoints = new ArrayList<Checkpoint>();
        for (int round = 1; round <= rounds; round++) {
            var fixtures = plan.rounds().get(round - 1).fixtures();
            require(!fixtures.isEmpty(), "Every round needs a match.");
            var courts = new HashSet<Integer>();
            var playing = new HashSet<UUID>();
            for (var fixture : fixtures) {
                require(fixture.id() != null && ids.add(fixture.id()), "Fixture IDs must be distinct.");
                require(request.courts().contains(fixture.court()) && courts.add(fixture.court()),
                    "A round double-books a court or uses a court outside the plan.");
                for (UUID player : fixture.players()) {
                    require(roster.contains(player) && playing.add(player), "A player is ineligible or double-booked.");
                }
                if (request.fixed()) {
                    require(request.teams().contains(fixture.top()) && request.teams().contains(fixture.bottom()),
                        "A fixture changes a fixed team.");
                    require(cycle == fixture.cycle() && opponents.add(new Opponents(fixture.top(), fixture.bottom())),
                        "The opponent matchup repeats before the cycle is complete.");
                    if (opponents.size() == cycleSize(request.teams().size())) {
                        opponents.clear();
                        cycle++;
                    }
                } else {
                    require(fixture.cycle() == 0 && partners.add(fixture.top()) && partners.add(fixture.bottom()),
                        "A partnership repeats.");
                }
                matches++;
            }
            for (int index = 0; index < entrants.size(); index++) {
                boolean plays = playing.containsAll(entrants.get(index));
                streaks[index] = nextStreak(streaks[index], plays);
                require(Math.abs(streaks[index]) <= 2, "A play or rest streak exceeds two rounds.");
                maxPlay = Math.max(maxPlay, streaks[index]);
                maxRest = Math.max(maxRest, -streaks[index]);
                if (plays) {
                    games[index]++;
                }
            }
            var target = request.targets().get(round);
            if (target != null) {
                for (int count : games) {
                    require(count >= target.minimum() && count <= target.maximum(),
                        "The checkpoint misses its requested participation range.");
                }
            }
            if (round % 5 == 0 || round == rounds || request.targets().containsKey(round)) {
                int appearances = matches * (request.fixed() ? 2 : 4);
                var distribution = new LinkedHashMap<List<UUID>, Integer>();
                for (int index = 0; index < entrants.size(); index++) {
                    distribution.put(entrants.get(index), games[index]);
                }
                checkpoints.add(new Checkpoint(round, matches, appearances / entrants.size(),
                    Math.ceilDiv(appearances, entrants.size()), java.util.Collections.unmodifiableMap(distribution)));
            }
        }
        return new Report(List.copyOf(checkpoints), maxPlay, maxRest);
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new IllegalArgumentException(message);
        }
    }
}
