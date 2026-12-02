package com.stackanddink.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.random.RandomGenerator;

/** Local doubles skill estimation for adaptive open play. */
final class AdaptiveSkill {
    static final double MINIMUM = 2.0;
    static final double MAXIMUM = 7.0;
    static final double DEFAULT = 4.0;
    private static final double SENSITIVITY = 1.5;
    private static final double BALANCE_TOLERANCE = 0.100;

    record Rating(double estimate, int games, boolean startedUnrated) {
        Rating {
            if (!Double.isFinite(estimate) || estimate < MINIMUM || estimate > MAXIMUM || games < 0) {
                throw new IllegalArgumentException("Enter NR or a skill estimate from 2.0 to 7.0.");
            }
        }

        boolean provisional() {
            return startedUnrated && games < 3;
        }

        private double adjustment() {
            if (provisional()) {
                return 0.750;
            }
            if (games < 5) {
                return 0.600;
            }
            return games < 10 ? 0.390 : 0.270;
        }

        Rating after(double residual) {
            double next = Math.clamp(estimate + adjustment() * residual, MINIMUM, MAXIMUM);
            return new Rating(next, games + 1, startedUnrated);
        }
    }

    private AdaptiveSkill() {}

    static double median(List<Rating> ratings) {
        var references = ratings.stream().filter(rating -> !rating.provisional())
            .map(Rating::estimate).sorted().toList();
        if (references.isEmpty()) {
            return DEFAULT;
        }
        int size = references.size();
        return (references.get((size - 1) / 2) + references.get(size / 2)) / 2;
    }

    static List<Rating> finish(List<Rating> before, Match.Team winner) {
        double top = average(before, 0);
        double bottom = average(before, 2);
        double expectedTop = 1 / (1 + Math.pow(10, (bottom - top) / SENSITIVITY));
        double residual = (winner == Match.Team.A ? 1 : 0) - expectedTop;
        return List.of(before.get(0).after(residual), before.get(1).after(residual),
            before.get(2).after(-residual), before.get(3).after(-residual));
    }

    static List<UUID> pair(List<UUID> group, Map<UUID, Rating> ratings,
                           Map<DoublesTeam, Integer> partners, Map<DoublesTeam, Integer> opponents,
                           RandomGenerator random) {
        UUID a = group.get(0), b = group.get(1), c = group.get(2), d = group.get(3);
        var choices = List.of(List.of(a, b, c, d), List.of(a, c, b, d), List.of(a, d, b, c));
        return best(choices, ratings, partners, opponents, random);
    }

    static List<List<UUID>> partitionsKeepingSlots(UUID[] players, UUID[] pinned) {
        var choices = new ArrayList<List<UUID>>();
        for (int first = 0; first < 4; first++) {
            for (int second = 0; second < 4; second++) {
                if (second == first) continue;
                for (int third = 0; third < 4; third++) {
                    if (third == first || third == second) continue;
                    // The four slot indices sum to six.
                    int fourth = 6 - first - second - third;
                    var lineup = List.of(players[first], players[second], players[third], players[fourth]);
                    boolean preservesSlots = true;
                    for (int slot = 0; slot < 4; slot++) {
                        if (pinned[slot] != null && !pinned[slot].equals(lineup.get(slot))) {
                            preservesSlots = false;
                            break;
                        }
                    }
                    if (preservesSlots && choices.stream().noneMatch(other -> samePartners(lineup, other))) {
                        choices.add(lineup);
                    }
                }
            }
        }
        return choices;
    }

    private static boolean samePartners(List<UUID> first, List<UUID> second) {
        int anchor = second.indexOf(first.getFirst());
        return first.get(1).equals(second.get(anchor ^ 1));
    }

    static List<UUID> best(List<List<UUID>> choices, Map<UUID, Rating> ratings,
                           Map<DoublesTeam, Integer> partners, Map<DoublesTeam, Integer> opponents,
                           RandomGenerator random) {
        double bestGap = choices.stream().mapToDouble(lineup -> balanceGap(lineup, ratings)).min().orElseThrow();
        var tied = new ArrayList<List<UUID>>();
        int bestPartners = Integer.MAX_VALUE;
        int bestOpponents = Integer.MAX_VALUE;
        for (var lineup : choices) {
            if (balanceGap(lineup, ratings) > bestGap + BALANCE_TOLERANCE + 1e-12) {
                continue;
            }
            int partnerRepeats = count(partners, lineup, 0, 1) + count(partners, lineup, 2, 3);
            int opponentRepeats = count(opponents, lineup, 0, 2) + count(opponents, lineup, 0, 3)
                + count(opponents, lineup, 1, 2) + count(opponents, lineup, 1, 3);
            if (partnerRepeats < bestPartners || partnerRepeats == bestPartners && opponentRepeats < bestOpponents) {
                tied.clear();
                bestPartners = partnerRepeats;
                bestOpponents = opponentRepeats;
            }
            if (partnerRepeats == bestPartners && opponentRepeats == bestOpponents) {
                tied.add(lineup);
            }
        }
        return tied.size() == 1 ? tied.getFirst() : tied.get(random.nextInt(tied.size()));
    }

    private static double balanceGap(List<UUID> lineup, Map<UUID, Rating> ratings) {
        var skills = lineup.stream().map(ratings::get).toList();
        return Math.abs(average(skills, 0) - average(skills, 2));
    }

    private static int count(Map<DoublesTeam, Integer> history, List<UUID> lineup, int first, int second) {
        return history.getOrDefault(new DoublesTeam(lineup.get(first), lineup.get(second)), 0);
    }

    private static double average(List<Rating> ratings, int slot) {
        return (ratings.get(slot).estimate() + ratings.get(slot + 1).estimate()) / 2;
    }
}
