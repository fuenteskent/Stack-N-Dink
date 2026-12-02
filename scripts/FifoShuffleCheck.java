import com.stackanddink.core.Match;
import com.stackanddink.core.OpenPlaySession;
import com.stackanddink.core.model.Player;
import java.util.*;

class FifoShuffleCheck {
    public static void main(String[] args) {
        var permutations = new HashSet<List<String>>();
        for (int first = 0; first < 4; first++) {
            for (int second = 0; second < 3; second++) {
                for (int third = 0; third < 2; third++) {
                    int[] draws = {first, second, third};
                    List<String> a = run(10, 1, draws, Match.Team.A);
                    List<String> b = run(10, 1, draws, Match.Team.B);
                    require(a.equals(b), "winner influenced rotation");
                    permutations.add(a);
                }
            }
        }
        require(permutations.size() == 24 && permutations.contains(List.of("P0", "P1", "P2", "P3")),
            "all 24 permutations including slot order");
        for (int population : new int[]{4, 5, 8, 10, 17}) {
            for (int courts = 1; courts <= Math.min(population / 4, 3); courts++) {
                run(population, courts, new int[]{0, 0, 0}, Match.Team.A);
            }
        }
        System.out.println("PASS: 24 permutations, both winners, 5 population sizes, unaffected courts, exact Undo");
    }
    static List<String> run(int population, int courts, int[] draws, Match.Team winner) {
        var random = new Random(1) {
            int index;
            @Override public int nextInt(int bound) {
                require(index < draws.length && draws[index] < bound, "unexpected shuffle draw");
                return draws[index++];
            }
        };
        var session = new OpenPlaySession(random);
        for (int i = 0; i < courts; i++) session.addCourt();
        for (int i = 0; i < population; i++) session.addPlayer("P" + i);
        var match = session.startMatch(1);
        var before = session.snapshot();
        session.completeMatch(1, match.id(), winner, null);
        var after = session.snapshot();
        var queue = new ArrayList<>(after.courts().getFirst().slots().stream().map(Optional::orElseThrow).toList());
        queue.addAll(after.waiting());
        require(queue.subList(0, before.waiting().size()).equals(before.waiting()), "waiting order changed");
        var suffix = queue.subList(before.waiting().size(), queue.size());
        require(suffix.size() == 4 && new HashSet<>(suffix).equals(new HashSet<>(match.players())), "return membership");
        require(before.courts().subList(1, courts).equals(after.courts().subList(1, courts)), "unrelated court changed");
        require(session.undo(), "missing undo");
        require(before.courts().equals(session.snapshot().courts())
            && before.waiting().equals(session.snapshot().waiting()) && session.getMatchHistory().isEmpty(), "undo mismatch");
        return suffix.stream().map(Player::name).toList();
    }
    static void require(boolean condition, String msg) {
        if (!condition) throw new AssertionError(msg);
    }
}
