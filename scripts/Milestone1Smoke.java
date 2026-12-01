import com.stackanddink.core.Match;
import com.stackanddink.core.OpenPlaySession;
import com.stackanddink.core.OpenPlaySession.CourtSlot;
import com.stackanddink.core.OpenPlaySession.QueuePosition;
import com.stackanddink.core.OpenPlaySession.Status;
import com.stackanddink.core.StackingMode;
import com.stackanddink.core.model.Player;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.IntStream;

/** Standalone development verification. The formal JUnit suite is owned by QA. */
public class Milestone1Smoke {
    public static void main(String[] args) {
        verifyManagement();
        verifyMovement();
        verifyAutofill();
        verifyMatches();
        verifyTemporaryReturn();
        simulate(StackingMode.FIFO);
        simulate(StackingMode.WIN_WIN_LOSE_LOSE);
        System.out.println("PASS: 5 focused development scenarios and 48 temporary-rule rotations.");
    }

    private static void verifyManagement() {
        OpenPlaySession session = OpenPlaySession.withInitialCourt();
        check(!session.snapshot().canUndo(), "startup is not an undo action");
        rejected(session, () -> session.addPlayer(" \t "));
        Player first = session.addPlayer("  Sam  ");
        Player second = session.addPlayer("Sam");
        check(!first.id().equals(second.id()), "duplicate names retain distinct identities");
        equal(List.of("Sam", "Sam"), session.getPlayers().stream().map(Player::name).toList());
        var oldSnapshot = session.snapshot();
        rejected(session, () -> session.renameWaitingPlayer(first.id(), ""));
        session.renameWaitingPlayer(first.id(), "Alex");
        equal(first.id(), session.snapshot().waiting().getFirst().id());
        equal("Alex", session.snapshot().waiting().getFirst().name());
        equal("Sam", oldSnapshot.waiting().getFirst().name());
        session.removeWaitingPlayer(second.id());
        equal(List.of(first.id()), waiting(session));
        check(session.undo(), "undo removal");
        equal(List.of(first.id(), second.id()), waiting(session));
        check(session.undo(), "undo rename");
        equal("Sam", session.snapshot().waiting().getFirst().name());
        int court = session.addCourt().number();
        check(session.removeCourt(court), "remove empty court");
        check(session.undo(), "undo removal");
        check(session.undo(), "undo creation");
        check(session.getCourts().stream().noneMatch(value -> value.number() == court), "creation restored");
        invariant(session);
    }

    private static void verifyMovement() {
        OpenPlaySession session = new OpenPlaySession();
        List<Player> players = register(session, 11);
        int first = session.addCourt().number();
        int second = session.addCourt().number();
        Player ninth = players.get(8);
        Player tenth = players.get(9);
        Player eleventh = players.get(10);
        insert(session, eleventh, new QueuePosition(2), 0);
        equal(ids(List.of(eleventh, ninth, tenth)), waiting(session));
        insert(session, eleventh, new QueuePosition(0), 3);
        equal(ids(List.of(ninth, tenth, eleventh)), waiting(session));
        insert(session, ninth, new QueuePosition(0), 2);
        equal(ids(List.of(tenth, ninth, eleventh)), waiting(session));
        move(session, tenth, new QueuePosition(0), new QueuePosition(1));
        equal(ids(List.of(ninth, tenth, eleventh)), waiting(session));
        move(session, ninth, new QueuePosition(0), new CourtSlot(first, 0));
        equal(players.getFirst().id(), waiting(session).getFirst());
        equal(ninth.id(), slot(session, first, 0).orElseThrow().id());
        move(session, ninth, new CourtSlot(first, 0), new CourtSlot(first, 1));
        move(session, ninth, new CourtSlot(first, 1), new CourtSlot(second, 2));
        equal(ninth.id(), slot(session, second, 2).orElseThrow().id());
        insert(session, ninth, new CourtSlot(second, 2), 1);
        equal(ninth.id(), waiting(session).get(1));
        move(session, ninth, new QueuePosition(1), new CourtSlot(second, 2));
        equal(ninth.id(), slot(session, second, 2).orElseThrow().id());
        long stale = session.snapshot().revision();
        var beforeMove = session.snapshot();
        move(session, ninth, new CourtSlot(second, 2), new CourtSlot(first, 0));
        rejected(session, () -> session.movePlayer(stale, ninth.id(), new CourtSlot(second, 2), new QueuePosition(0)));
        rejected(session, () -> move(session, ninth, new CourtSlot(first, 0), new CourtSlot(first, 4)));
        rejected(session, () -> insert(session, ninth, new CourtSlot(first, 0), -1));
        check(!session.removeCourt(first), "occupied removal rejected");
        check(session.undo(), "undo swap");
        equal(beforeMove.courts(), session.snapshot().courts());
        invariant(session);
    }

    private static void verifyAutofill() {
        OpenPlaySession session = OpenPlaySession.withInitialCourt();
        List<Player> players = register(session, 3);
        equal(Status.AVAILABLE, court(session, 1).status());
        move(session, players.getFirst(), new QueuePosition(0), new CourtSlot(1, 3));
        equal(Status.WAITING_FOR_PLAYERS, court(session, 1).status());
        Player fourth = session.addPlayer("Fourth");
        equal(List.of(players.get(1), players.get(2), fourth, players.getFirst()), occupants(session, 1));
        check(session.undo(), "undo registration and partial autofill together");
        equal(List.of(players.getFirst()), occupants(session, 1));
        equal(ids(players.subList(1, 3)), waiting(session));
        fourth = session.addPlayer("Fourth");
        insert(session, fourth, new CourtSlot(1, 2), 0);
        check(court(session, 1).autofillPaused(), "removing from a ready court pauses autofill");
        session.addPlayer("Late");
        equal(3, occupants(session, 1).size());
        session.resumeAutofill(1);
        equal(fourth.id(), slot(session, 1, 2).orElseThrow().id());
        check(session.undo(), "undo resumption");
        check(court(session, 1).autofillPaused(), "undo restores hold");
        check(slot(session, 1, 2).isEmpty(), "undo restores vacancy");
        invariant(session);
    }

    private static void verifyMatches() {
        OpenPlaySession session = OpenPlaySession.withInitialCourt();
        session.setStackingMode(StackingMode.FIFO);
        List<Player> players = register(session, 6);
        Match match = session.startMatch(1);
        equal(players.subList(0, 2), match.team(Match.Team.A));
        session.setStackingMode(StackingMode.WIN_WIN_LOSE_LOSE);
        rejected(session, () -> insert(session, players.getFirst(), new CourtSlot(1, 0), 0));
        rejected(session, () -> session.completeMatch(1, match.id(), Match.Team.B, new Match.Score(11, 5)));
        session.cancelMatch(1, match.id());
        equal(Status.READY, court(session, 1).status());
        check(session.undo(), "undo cancellation");
        equal(match, court(session, 1).activeMatch().orElseThrow());
        Match.Result result = session.completeMatch(1, match.id(), Match.Team.B, null);
        equal(StackingMode.FIFO, result.match().mode());
        check(result.score().isEmpty(), "score is optional");
        equal(List.of(players.get(4), players.get(5), players.get(0), players.get(1)), occupants(session, 1));
        rejected(session, () -> session.completeMatch(1, match.id(), Match.Team.A, null));
        session.renameWaitingPlayer(players.get(2).id(), "Different");
        session.removeWaitingPlayer(players.get(3).id());
        equal(players.subList(2, 4), session.getMatchHistory().getFirst().match().team(Match.Team.B));
        check(session.undo() && session.undo() && session.undo(), "undo removal, rename and completion");
        check(session.getMatchHistory().isEmpty(), "undo removed only the completed result");
        equal(match, court(session, 1).activeMatch().orElseThrow());
        equal(StackingMode.WIN_WIN_LOSE_LOSE, session.snapshot().mode());
        invariant(session);
    }

    private static void verifyTemporaryReturn() {
        OpenPlaySession session = OpenPlaySession.withInitialCourt();
        session.addCourt();
        List<Player> players = register(session, 11);
        Match first = session.startMatch(1);
        Match second = session.startMatch(2);
        session.completeMatch(2, second.id(), Match.Team.B, new Match.Score(7, 11));
        equal(List.of(players.get(8), players.get(9), players.get(10), players.get(4)), occupants(session, 2));
        insert(session, players.get(7), new QueuePosition(2), 0);
        List<UUID> beforeSelection = waiting(session);
        for (StackingMode mode : StackingMode.values()) {
            check(mode.toString().endsWith("(Coming Soon)"), "preview is labeled");
            session.setStackingMode(mode);
            equal(beforeSelection, waiting(session));
            equal(first, court(session, 1).activeMatch().orElseThrow());
        }
        session.completeMatch(1, first.id(), Match.Team.B, null);
        equal(List.of(players.get(7), players.get(5), players.get(6), players.get(0)), occupants(session, 1));
        equal(ids(players.subList(1, 4)), waiting(session));
        equal(List.of(second.id(), first.id()),
            session.getMatchHistory().stream().map(result -> result.match().id()).toList());
        invariant(session);
    }

    private static void simulate(StackingMode mode) {
        OpenPlaySession session = OpenPlaySession.withInitialCourt();
        session.setStackingMode(mode);
        session.addCourt();
        session.addCourt();
        register(session, 12);
        for (int rotation = 0; rotation < 24; rotation++) {
            for (var court : session.snapshot().courts()) {
                if (court.status() == Status.READY) {
                    session.startMatch(court.court().number());
                    invariant(session);
                }
            }
            if (rotation % 5 == 0) {
                session.addPlayer("Late arrival " + rotation + "A");
                invariant(session);
                session.addPlayer("Late arrival " + rotation + "B");
                invariant(session);
            }
            int number = switch (rotation % 3) {
                case 0 -> 3;
                case 1 -> 1;
                default -> 2;
            };
            Match match = court(session, number).activeMatch().orElseThrow();
            session.completeMatch(number, match.id(), rotation % 2 == 0 ? Match.Team.A : Match.Team.B, null);
            invariant(session);
            if (rotation % 4 == 1) {
                session.addPlayer("After-game arrival " + rotation);
                invariant(session);
            }
            equal(rotation + 1, session.getMatchHistory().size());
        }
        System.out.println("PASS: 24 temporary-rule rotations with preview " + mode
            + " across three courts and varied arrivals.");
    }

    private static List<Player> register(OpenPlaySession session, int count) {
        return IntStream.range(0, count).mapToObj(index -> {
            Player player = session.addPlayer("Player " + index);
            invariant(session);
            return player;
        }).toList();
    }

    private static void move(OpenPlaySession session, Player player, OpenPlaySession.Location source,
                             OpenPlaySession.Location target) {
        session.movePlayer(session.snapshot().revision(), player.id(), source, target);
        invariant(session);
    }

    private static void insert(OpenPlaySession session, Player player, OpenPlaySession.Location source, int gap) {
        session.insertIntoQueue(session.snapshot().revision(), player.id(), source, gap);
        invariant(session);
    }

    private static OpenPlaySession.CourtView court(OpenPlaySession session, int number) {
        return session.snapshot().courts().stream().filter(view -> view.court().number() == number)
            .findFirst().orElseThrow();
    }

    private static Optional<Player> slot(OpenPlaySession session, int court, int index) {
        return court(session, court).slots().get(index);
    }

    private static List<Player> occupants(OpenPlaySession session, int number) {
        return court(session, number).slots().stream().flatMap(Optional::stream).toList();
    }

    private static List<UUID> waiting(OpenPlaySession session) {
        return ids(session.snapshot().waiting());
    }

    private static List<UUID> ids(List<Player> players) {
        return players.stream().map(Player::id).toList();
    }

    private static void invariant(OpenPlaySession session) {
        var locations = new ArrayList<>(waiting(session));
        for (var court : session.snapshot().courts()) {
            equal(OpenPlaySession.SLOT_COUNT, court.slots().size());
            List<Player> players = occupants(session, court.court().number());
            locations.addAll(ids(players));
            court.activeMatch().ifPresent(match -> equal(players, match.players()));
        }
        var unique = new HashSet<>(locations);
        equal(locations.size(), unique.size());
        equal(new HashSet<>(ids(session.getPlayers())), unique);
    }

    private static void rejected(OpenPlaySession session, Runnable action) {
        var before = session.snapshot();
        var history = session.getMatchHistory();
        var roster = session.getPlayers();
        try {
            action.run();
            throw new AssertionError("expected command rejection");
        } catch (IllegalArgumentException expected) {
            equal(before, session.snapshot());
            equal(history, session.getMatchHistory());
            equal(roster, session.getPlayers());
        }
    }

    private static void equal(Object expected, Object actual) {
        check(Objects.equals(expected, actual), "expected " + expected + ", got " + actual);
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
