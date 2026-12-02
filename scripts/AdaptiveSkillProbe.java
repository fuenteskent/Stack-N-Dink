package com.stackanddink.core;

import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import com.stackanddink.core.AdaptiveSkill.Rating;

final class AdaptiveSkillProbe {
    public static void main(String[] args) {
        var nr = new Rating(4, 0, true);
        var rated = new Rating(4, 0, false);
        var before = List.of(nr, rated, rated, rated);
        var after = AdaptiveSkill.finish(before, Match.Team.A);
        close(4.375, after.get(0).estimate());
        close(4.3, after.get(1).estimate());
        close(3.7, after.get(2).estimate());
        close(4, before.get(0).estimate());
        close(5, AdaptiveSkill.median(List.of(nr, new Rating(3, 0, false), new Rating(7, 3, true))));
        close(4, AdaptiveSkill.median(List.of(nr)));
        if (new Rating(4, 3, true).provisional()) throw new AssertionError("NR phase did not end");
        close(7, new Rating(6.9, 0, false).after(1).estimate());
        close(2, new Rating(2.1, 0, false).after(-1).estimate());
        repeatedSurprises();
        pairingPreferences();
        System.out.println("PASS: rating snapshots, NR, clamps, upsets, alternating results and pairing preferences");
    }

    private static void repeatedSurprises() {
        var lower = new Rating(3, 0, false);
        var higher = new Rating(4, 0, false);
        var even = new Rating(4, 0, false);
        for (int game = 0; game < 5; game++) {
            double priorLower = lower.estimate();
            double priorHigher = higher.estimate();
            lower = AdaptiveSkill.finish(List.of(lower, new Rating(2.5, 0, false),
                new Rating(4.5, 0, false), new Rating(4.5, 0, false)), Match.Team.A).getFirst();
            higher = AdaptiveSkill.finish(List.of(higher, new Rating(4, 0, false),
                new Rating(3, 0, false), new Rating(3, 0, false)), Match.Team.B).getFirst();
            if (lower.estimate() <= priorLower || higher.estimate() >= priorHigher) {
                throw new AssertionError("Repeated upsets must move estimates in the observed direction");
            }
            for (int result = 0; result < 2; result++) {
                even = AdaptiveSkill.finish(List.of(even, ratedFour(), ratedFour(), ratedFour()),
                    result == 0 ? Match.Team.A : Match.Team.B).getFirst();
            }
        }
        if (lower.estimate() <= 4 || higher.estimate() >= 3 || Math.abs(even.estimate() - 4) > 0.25) {
            throw new AssertionError("Unexpected correction speed or alternating-outcome drift");
        }
    }

    private static Rating ratedFour() {
        return new Rating(4, 0, false);
    }

    private static void pairingPreferences() {
        var a = new UUID(0, 1);
        var b = new UUID(0, 2);
        var c = new UUID(0, 3);
        var d = new UUID(0, 4);
        var players = List.of(a, b, c, d);
        var random = new Random(18);
        var mixed = Map.of(a, new Rating(2, 0, false), b, new Rating(3, 0, false),
            c, new Rating(5, 0, false), d, new Rating(6, 0, false));
        var balanced = List.of(a, d, b, c);
        if (!AdaptiveSkill.pair(players, mixed, Map.of(new DoublesTeam(a, d), 20), Map.of(), random).equals(balanced)) {
            throw new AssertionError("Repeat preference overrode the balance tolerance");
        }
        var even = Map.of(a, ratedFour(), b, ratedFour(), c, ratedFour(), d, ratedFour());
        if (!AdaptiveSkill.pair(players, even, Map.of(new DoublesTeam(a, b), 1), Map.of(new DoublesTeam(a, d), 1), random)
            .equals(balanced)) {
            throw new AssertionError("Expected teammate priority followed by opponent diversity");
        }
    }

    private static void close(double expected, double actual) {
        if (Math.abs(expected - actual) > 1e-10) throw new AssertionError(expected + " vs " + actual);
    }
}
