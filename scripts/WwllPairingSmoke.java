package com.stackanddink.core;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/** Exhaustive developer check of the actual production pairing selector. */
public class WwllPairingSmoke {
    public static void main(String[] args) {
        UUID a = new UUID(0, 1);
        UUID b = new UUID(0, 2);
        UUID c = new UUID(0, 3);
        UUID d = new UUID(0, 4);
        List<UUID> players = List.of(a, b, c, d);
        var pairs = List.of(pair(a, b), pair(a, c), pair(a, d), pair(b, c), pair(b, d), pair(c, d));
        var partitions = List.of(players, List.of(a, c, b, d), List.of(a, d, b, c));
        var assignment = WwllScheduling.findAssignment(new UUID[4], new boolean[4], players, Map.of());
        int draws = 0;
        for (int fixture = 0; fixture < 729; fixture++) {
            var history = new HashMap<WwllScheduling.Partnership, Integer>();
            int digits = fixture;
            for (var pair : pairs) {
                history.put(pair, digits % 3);
                digits /= 3;
            }
            var scores = partitions.stream().map(lineup -> {
                int first = history.get(pair(lineup.get(0), lineup.get(1)));
                int second = history.get(pair(lineup.get(2), lineup.get(3)));
                return 3 * (first + second) + Math.max(first, second);
            }).toList();
            int best = scores.stream().min(Integer::compare).orElseThrow();
            var expected = partitions.stream().filter(lineup -> scores.get(partitions.indexOf(lineup)) == best).toList();
            for (int index = 0; index < expected.size(); index++) {
                int choice = index;
                int[] calls = {0};
                List<UUID> result = WwllScheduling.choosePartners(assignment, history, new Random(0) {
                    @Override
                    public int nextInt(int bound) {
                        calls[0]++;
                        if (bound != expected.size()) {
                            throw new AssertionError("Wrong tie set size");
                        }
                        return choice;
                    }
                });
                if (!result.equals(expected.get(index)) || calls[0] != (expected.size() == 1 ? 0 : 1)) {
                    throw new AssertionError("Wrong lineup or randomness for fixture " + fixture);
                }
                draws += calls[0];
            }
        }
        var fixed = WwllScheduling.findAssignment(new UUID[4], new boolean[4], players, Map.of(a, d, d, a));
        var highRepeat = Map.of(pair(a, d), 50);
        if (!partitions.getLast().equals(WwllScheduling.choosePartners(fixed, highRepeat, new Random(0)))) {
            throw new AssertionError("Fixed pair must outrank lower repeat counts");
        }
        UUID e = new UUID(0, 5);
        UUID f = new UUID(0, 6);
        var pinned = WwllScheduling.findAssignment(new UUID[]{a, null, b, null},
            new boolean[]{true, false, true, false}, List.of(c, d, e, f), Map.of(c, d, d, c));
        if (!pinned.lineups().equals(List.of(List.of(a, e, b, f), List.of(a, f, b, e)))) {
            throw new AssertionError("Earlier fixed unit cannot fit two split vacancies");
        }
        System.out.println("PASS: 729 partnership histories, " + draws
            + " scripted tie selections, fixed-pair priority, and split manual vacancies");
    }

    private static WwllScheduling.Partnership pair(UUID first, UUID second) {
        return new WwllScheduling.Partnership(first, second);
    }
}
