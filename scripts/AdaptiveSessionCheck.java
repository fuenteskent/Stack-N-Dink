import com.stackanddink.core.*;
import com.stackanddink.core.model.Player;
import java.util.*;

class AdaptiveSessionCheck {
    public static void main(String[] args) {
        var session = new OpenPlaySession(new Random(47));
        session.setStackingMode(StackingMode.ROTATING_PARTNERS);
        session.addCourt();
        session.addCourt();
        var roster = new ArrayList<Player>();
        for (int i = 0; i < 12; i++) {
            roster.add(session.addPlayer("P" + i, i % 2 == 0 ? 3.0 : 6.0));
        }
        session.setStackingMode(StackingMode.SKILL_BASED);
        var assigned = session.snapshot();
        require(assigned.waiting().equals(roster.subList(8, 12)));
        require(!StackingMode.SKILL_BASED.toString().contains("Coming Soon"));
        require(assigned.courts().get(0).slots().stream().allMatch(p -> rating(session, p.orElseThrow()) == 3.0));
        require(assigned.courts().get(1).slots().stream().allMatch(p -> rating(session, p.orElseThrow()) == 6.0));
        var active = session.startMatch(1);
        var before = session.snapshot();
        session.setSkillEstimate(active.players().get(0).id(), 7);
        close(7.0, rating(session, active.players().get(0)));
        try {
            session.completeMatch(1, active.id(), Match.Team.A, null);
            throw new AssertionError("accepted result submitted against a superseded rating snapshot");
        } catch (IllegalArgumentException expected) {
            require(session.getMatchHistory().isEmpty());
        }
        require(session.undo() && session.snapshot().courts().equals(before.courts()));
        session.completeMatch(1, active.id(), Match.Team.A, null);
        require(session.snapshot().waiting().containsAll(active.players()));
        require(session.snapshot().courts().get(1).equals(before.courts().get(1)));
        close(3.3, rating(session, active.players().get(0)));
        close(2.7, rating(session, active.players().get(2)));
        require(session.undo());
        require(session.snapshot().courts().equals(before.courts()));
        require(session.snapshot().waiting().equals(before.waiting()));
        require(session.getMatchHistory().isEmpty());
        close(3.0, rating(session, active.players().get(0)));
        session.setStackingMode(StackingMode.FIFO);
        session.completeMatch(1, active.id(), Match.Team.B, new Match.Score(6, 11));
        close(2.7, rating(session, active.players().get(0)));
        require(session.getMatchHistory().getFirst().match().mode() == StackingMode.SKILL_BASED);

        var calibration = new OpenPlaySession(new Random(123));
        calibration.setStackingMode(StackingMode.SKILL_BASED);
        calibration.addCourt();
        var nr = calibration.addPlayer("Unknown");
        require(calibration.skillEstimate(nr.id()).isEmpty());
        calibration.addPlayer("Low", 3.0);
        calibration.addPlayer("Middle", 5.0);
        calibration.addPlayer("High", 6.0);
        close(5, rating(calibration, nr));
        var initial = calibration.startMatch(1);
        calibration.cancelMatch(1, initial.id());
        close(5, rating(calibration, nr));
        calibration.setSkillEstimate(nr.id(), 4.5);
        close(4.5, rating(calibration, nr));
        require(calibration.undo());
        close(5, rating(calibration, nr));
        System.out.println("PASS: M6 FIFO admission, cross-court skill grouping, rating transactions, mode switching and NR");
    }
    static double rating(OpenPlaySession s, Player p) { return s.skillEstimate(p.id()).orElseThrow(); }
    static void require(boolean value) { if (!value) throw new AssertionError(); }
    static void close(double expected, double actual) { require(Math.abs(expected - actual) < 1e-9); }
}
