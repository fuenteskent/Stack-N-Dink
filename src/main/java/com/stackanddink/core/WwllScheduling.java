package com.stackanddink.core;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.random.RandomGenerator;

/** WWLL queue routing and doubles pairing use separate inputs and decisions. */
final class WwllScheduling {
    private static final int[][] PARTITIONS = {{0, 1, 2, 3}, {0, 2, 1, 3}, {0, 3, 1, 2}};

    record Pending(List<UUID> winners, List<UUID> losers) {
        Pending {
            winners = List.copyOf(winners);
            losers = List.copyOf(losers);
        }

        List<UUID> players() {
            var players = new ArrayList<>(winners);
            players.addAll(losers);
            return List.copyOf(players);
        }
    }

    record Partnership(UUID first, UUID second) {
        Partnership {
            if (first.compareTo(second) > 0) {
                UUID previous = first;
                first = second;
                second = previous;
            }
        }

        boolean contains(UUID player) {
            return first.equals(player) || second.equals(player);
        }
    }

    private record Unit(List<UUID> players) {}

    record Assignment(Set<UUID> fromQueue, List<List<UUID>> lineups) {}

    private WwllScheduling() {}

    static Pending route(List<UUID> waiting, Pending pending, Pending current, int playerCount,
                         Map<UUID, Integer> games, RandomGenerator random) {
        return switch (playerCount % 4) {
            case 0 -> {
                if (pending == null) {
                    yield current;
                }
                waiting.addAll(pending.winners());
                waiting.addAll(current.winners());
                waiting.addAll(pending.losers());
                waiting.addAll(current.losers());
                yield null;
            }
            case 2 -> {
                waiting.addAll(current.players());
                yield null;
            }
            default -> {
                UUID first = current.winners().getFirst();
                UUID second = current.winners().getLast();
                int comparison = Integer.compare(games.get(first), games.get(second));
                boolean firstWinsPriority = comparison < 0 || (comparison == 0 && random.nextDouble() < 0.5);
                waiting.add(firstWinsPriority ? first : second);
                waiting.addAll(current.losers());
                waiting.add(firstWinsPriority ? second : first);
                yield null;
            }
        };
    }

    static Assignment findAssignment(UUID[] slots, boolean[] manual, List<UUID> waiting,
                                     Map<UUID, UUID> partners) {
        List<UUID> seated = Arrays.stream(slots).filter(id -> id != null).toList();
        int vacancies = slots.length - seated.size();
        if (vacancies == 0 || waiting.size() < vacancies) {
            return null;
        }
        Set<UUID> queued = new HashSet<>(waiting);
        Set<UUID> required = new HashSet<>();
        for (UUID player : seated) {
            UUID partner = partners.get(player);
            if (partner != null && !seated.contains(partner)) {
                if (!queued.contains(partner)) {
                    return null;
                }
                required.add(partner);
            }
        }
        int remaining = vacancies - required.size();
        if (remaining < 0) {
            return null;
        }

        var units = new ArrayList<Unit>();
        var visited = new HashSet<>(required);
        for (UUID player : waiting) {
            if (!visited.add(player)) {
                continue;
            }
            UUID partner = partners.get(player);
            if (partner == null) {
                units.add(new Unit(List.of(player)));
            } else if (queued.contains(partner)) {
                visited.add(partner);
                units.add(new Unit(List.of(player, partner)));
            }
        }

        Assignment earliest = null;
        List<Integer> earliestIndices = null;
        // Feasibility depends on the numbers of free pairs and singles and on the seated constraints.
        // For each such split, its earliest units are the first pairs and singles of those counts.
        for (int pairs = 0; pairs <= remaining / 2; pairs++) {
            int pairsNeeded = pairs;
            int singlesNeeded = remaining - 2 * pairs;
            var indices = new ArrayList<Integer>(remaining);
            var selected = new HashSet<>(required);
            for (int index = 0; index < units.size() && pairsNeeded + singlesNeeded > 0; index++) {
                List<UUID> unit = units.get(index).players();
                if (unit.size() == 2 && pairsNeeded > 0) {
                    pairsNeeded--;
                } else if (unit.size() == 1 && singlesNeeded > 0) {
                    singlesNeeded--;
                } else {
                    continue;
                }
                indices.add(index);
                selected.addAll(unit);
            }
            if (pairsNeeded + singlesNeeded > 0 || !comesBefore(indices, earliestIndices)) {
                continue;
            }
            var group = new ArrayList<>(seated);
            waiting.stream().filter(selected::contains).forEach(group::add);
            List<List<UUID>> lineups = validLineups(group, slots, manual, partners);
            if (!lineups.isEmpty()) {
                earliest = new Assignment(selected, lineups);
                earliestIndices = indices;
            }
        }
        return earliest;
    }

    private static boolean comesBefore(List<Integer> candidate, List<Integer> previous) {
        if (previous == null) {
            return true;
        }
        for (int i = 0; i < Math.min(candidate.size(), previous.size()); i++) {
            int compare = Integer.compare(candidate.get(i), previous.get(i));
            if (compare != 0) {
                return compare < 0;
            }
        }
        return candidate.size() < previous.size();
    }

    private static List<List<UUID>> validLineups(List<UUID> group, UUID[] slots, boolean[] manual,
                                                 Map<UUID, UUID> partners) {
        var lineups = new ArrayList<List<UUID>>();
        for (int[] order : PARTITIONS) {
            List<UUID> lineup = Arrays.stream(order).mapToObj(group::get).toList();
            boolean valid = true;
            for (int slot = 0; slot < lineup.size(); slot++) {
                UUID partner = partners.get(lineup.get(slot));
                if (partner != null && !partner.equals(lineup.get(slot ^ 1))) {
                    valid = false;
                    break;
                }
            }
            if (valid) {
                List<UUID> arranged = fitManualSlots(lineup, slots, manual);
                if (arranged != null) {
                    lineups.add(arranged);
                }
            }
        }
        return lineups;
    }

    private static List<UUID> fitManualSlots(List<UUID> lineup, UUID[] slots, boolean[] manual) {
        // The three partitions are unique; these eight arrangements only move teams and teammates.
        for (int layout = 0; layout < 8; layout++) {
            int top = (layout & 4) == 0 ? 0 : 2;
            int bottom = top ^ 2;
            if ((layout & 1) != 0) {
                top ^= 1;
            }
            if ((layout & 2) != 0) {
                bottom ^= 1;
            }
            List<UUID> arranged = List.of(lineup.get(top), lineup.get(top ^ 1),
                lineup.get(bottom), lineup.get(bottom ^ 1));
            boolean fits = true;
            for (int slot = 0; slot < slots.length; slot++) {
                if (manual[slot] && !arranged.get(slot).equals(slots[slot])) {
                    fits = false;
                    break;
                }
            }
            if (fits) {
                return arranged;
            }
        }
        return null;
    }

    static List<UUID> choosePartners(Assignment assignment, Map<Partnership, Integer> history,
                                     RandomGenerator random) {
        var best = new ArrayList<List<UUID>>();
        long minTotal = Long.MAX_VALUE;
        int minWorst = Integer.MAX_VALUE;
        for (List<UUID> lineup : assignment.lineups()) {
            int top = history.getOrDefault(new Partnership(lineup.get(0), lineup.get(1)), 0);
            int bottom = history.getOrDefault(new Partnership(lineup.get(2), lineup.get(3)), 0);
            long total = (long) top + bottom;
            int worst = Math.max(top, bottom);
            if (total < minTotal || (total == minTotal && worst < minWorst)) {
                best.clear();
                minTotal = total;
                minWorst = worst;
            }
            if (total == minTotal && worst == minWorst) {
                best.add(lineup);
            }
        }
        return best.get(best.size() == 1 ? 0 : random.nextInt(best.size()));
    }
}
