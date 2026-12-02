import com.stackanddink.core.*;
import com.stackanddink.core.OpenPlaySession.*;
import java.util.*;

class AdaptiveManualCheck {
    public static void main(String[] args) {
        var s = new OpenPlaySession(new Random(18));
        s.setStackingMode(StackingMode.SKILL_BASED);
        var court = s.addCourt();
        var p = s.addPlayer("Pinned", 3.0);
        s.movePlayer(s.snapshot().revision(), p.id(), new QueuePosition(0), new CourtSlot(court.number(), 2));
        s.addPlayer("P2", 3.2);
        s.addPlayer("P3", 6.0);
        require(s.snapshot().courts().getFirst().status() == Status.WAITING_FOR_PLAYERS);
        s.addPlayer("P4", 5.8);
        require(s.snapshot().courts().getFirst().slots().get(2).orElseThrow().equals(p));
        var other = s.addCourt();
        require(s.removeCourt(other.number()));
        require(s.undo());
        s.insertIntoQueue(s.snapshot().revision(), p.id(), new CourtSlot(court.number(), 2), 0);
        require(s.snapshot().courts().getFirst().autofillPaused());
        var late = s.addPlayer("Late", null);
        require(s.snapshot().waiting().getFirst().equals(p));
        require(s.snapshot().waiting().getLast().equals(late));
        s.removePlayer(late.id());
        require(s.getPlayers().size() == 4);
        require(s.undo());
        require(s.snapshot().waiting().getLast().equals(late));
        s.resumeAutofill(court.number());
        require(s.snapshot().courts().getFirst().status() == Status.PLAYING);
        var match = s.startMatch(court.number());
        s.completeMatch(court.number(), match.id(), Match.Team.A, null);
        var after = s.snapshot();
        try {
            s.completeMatch(court.number(), match.id(), Match.Team.A, null);
            throw new AssertionError("duplicate result accepted");
        } catch (IllegalArgumentException expected) {
            require(s.snapshot().equals(after));
        }
        var all = new HashSet<UUID>();
        s.snapshot().waiting().forEach(player -> require(all.add(player.id())));
        s.snapshot().courts().forEach(c -> c.slots().forEach(slot -> slot.ifPresent(player -> require(all.add(player.id())))));
        require(all.size() == 5);
        System.out.println("PASS: manual slot, hold, late arrival and removal, court add/remove, duplicates and conservation");
    }

    static void require(boolean condition) { if (!condition) throw new AssertionError(); }
}
