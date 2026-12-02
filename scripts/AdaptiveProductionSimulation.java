import com.stackanddink.core.*;
import com.stackanddink.core.model.Player;
import java.util.*;

class AdaptiveProductionSimulation {
    public static void main(String[] args) {
        long started = System.nanoTime();
        int games = 0, largestParticipationGap = 0;
        double trueGap = 0, estimatedGap = 0;
        for (int size : new int[]{4, 5, 8, 10, 12, 17, 20, 40}) {
            for (int seed = 1; seed <= 16; seed++) {
                var session = new OpenPlaySession(new Random(seed));
                var outcomes = new Random(2L * seed + size);
                session.setStackingMode(StackingMode.ROTATING_PARTNERS);
                int courts = seed % 2 == 0 ? Math.max(1, size / 5) : 1;
                for (int i = 0; i < courts; i++) session.addCourt();
                var truth = new HashMap<UUID, Double>();
                var counts = new HashMap<UUID, Integer>();
                for (int i = 0; i < size; i++) {
                    double strength = 2.25 + outcomes.nextDouble() * 4.5;
                    Double guess = i % 3 == 0 ? null : Math.clamp(strength + outcomes.nextGaussian() * 0.8, 2, 7);
                    var player = session.addPlayer("P" + i, guess);
                    truth.put(player.id(), strength);
                    counts.put(player.id(), 0);
                }
                session.setStackingMode(StackingMode.SKILL_BASED);
                for (int step = 0; step < 80; step++) {
                    int court = 1 + outcomes.nextInt(courts);
                    var match = session.startMatch(court);
                    var before = session.snapshot();
                    double gap = difference(match, player -> truth.get(player.id()));
                    double predicted = difference(match, player -> session.skillEstimate(player.id()).orElseThrow());
                    trueGap += Math.abs(gap);
                    estimatedGap += Math.abs(predicted);
                    var winner = outcomes.nextDouble() < 1 / (1 + Math.pow(10, -gap / 1.5)) ? Match.Team.A : Match.Team.B;
                    session.completeMatch(court, match.id(), winner, null);
                    games++;
                    match.players().forEach(player -> counts.merge(player.id(), 1, Integer::sum));
                    var after = session.snapshot();
                    var courtPlayers = after.courts().get(court - 1).slots().stream().map(Optional::orElseThrow).toList();
                    var reconstructed = new ArrayList<>(courtPlayers);
                    reconstructed.addAll(after.waiting());
                    int incumbentCount = before.waiting().size();
                    var expected = new HashSet<>(before.waiting());
                    expected.addAll(match.players());
                    require(new HashSet<>(reconstructed).equals(expected) && reconstructed.size() == expected.size());
                    require(courtPlayers.containsAll(before.waiting().subList(0, Math.min(4, incumbentCount))));
                    if (incumbentCount > 4) require(after.waiting().subList(0, incumbentCount - 4)
                        .equals(before.waiting().subList(4, incumbentCount)));
                    if (step % 13 == 0) {
                        for (int i = 0; i < courts; i++) if (i + 1 != court) require(after.courts().get(i).equals(before.courts().get(i)));
                        for (UUID id : truth.keySet()) session.skillEstimate(id).ifPresent(r -> require(r >= 2 && r <= 7));
                    }
                }
                largestParticipationGap = Math.max(largestParticipationGap,
                    Collections.max(counts.values()) - Collections.min(counts.values()));
            }
        }
        System.out.printf("PASS: %d results, 128 seeded runs, mean true gap %.3f, mean estimated gap %.3f, max participation gap %d%n",
            games, trueGap / games, estimatedGap / games, largestParticipationGap);
        System.out.printf("Elapsed %.3f s for setup, all results and invariant checks%n",
            (System.nanoTime() - started) / 1_000_000_000.0);
    }

    static double difference(Match match, java.util.function.ToDoubleFunction<Player> strength) {
        return match.team(Match.Team.A).stream().mapToDouble(strength).average().orElseThrow()
             - match.team(Match.Team.B).stream().mapToDouble(strength).average().orElseThrow();
    }

    static void require(boolean passed) {
        if (!passed) throw new AssertionError("FIFO admission, valid rating or conservation invariant failed");
    }
}
