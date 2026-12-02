import com.stackanddink.core.*;
import com.stackanddink.core.OpenPlaySession.CourtSlot;
import com.stackanddink.core.OpenPlaySession.QueuePosition;
import com.stackanddink.core.model.Player;
import java.util.*;

/** Developer checks for the organizer lifecycle, run with target/classes on the classpath. */
public class CoreUsabilitySmoke {
    public static void main(String[] args) {
        var session = OpenPlaySession.withInitialCourt();
        for (var name : List.of("A", "B", "C")) {
            session.addPlayer(name);
            check(session.readyMatch(1).isEmpty(), "Partial court cannot finish");
        }
        var registered = session.registerPlayerLines("D\nE\n\n Mary Jane \nAnne-Marie\nG\nH");
        var first = session.readyMatch(1).orElseThrow();
        check(first.players().stream().map(Player::name).toList().equals(List.of("A", "B", "C", "D")), "FIFO batch order");
        check(first.equals(session.startMatch(1)) && session.getMatchHistory().isEmpty(), "Repeat activation");
        session.addCourt();
        var second = session.readyMatch(2).orElseThrow();
        var moved = second.players().getFirst();
        session.movePlayer(session.snapshot().revision(), moved.id(), new CourtSlot(2, 0), new CourtSlot(1, 3));
        var revised = session.readyMatch(1).orElseThrow();
        check(revised.players().getLast().equals(moved), "Cross-court swap reconciles lineup");
        reject(() -> session.completeMatch(1, first.id(), Match.Team.A, null));
        check(session.undo() && session.readyMatch(1).orElseThrow().equals(first)
            && session.readyMatch(2).orElseThrow().equals(second), "Undo restores both match identities");
        session.insertIntoQueue(session.snapshot().revision(), registered.getFirst().id(), new CourtSlot(1, 3), 0);
        check(session.readyMatch(1).isEmpty() && session.snapshot().courts().getFirst().autofillPaused(), "Manual hold");
        session.movePlayer(session.snapshot().revision(), registered.getFirst().id(), new QueuePosition(0), new CourtSlot(1, 3));
        var refilled = session.readyMatch(1).orElseThrow();
        check(!refilled.id().equals(first.id()), "Manual fill reactivates");
        session.completeMatch(1, refilled.id(), Match.Team.A, null);
        check(session.getMatchHistory().size() == 1 && session.readyMatch(1).isPresent(), "Finish and automatic rotation");
        check(session.undo() && session.readyMatch(1).orElseThrow().equals(refilled), "Undo finish");
        session.renamePlayer(moved.id(), "New name");
        check(session.readyMatch(2).orElseThrow().players().getFirst().name().equals("New name"), "Active rename");
        session.removePlayer(moved.id());
        check(session.readyMatch(2).isEmpty(), "Active removal");

        var skill = OpenPlaySession.withInitialCourt();
        skill.setStackingMode(StackingMode.SKILL_BASED);
        var before = skill.snapshot();
        reject(() -> skill.registerPlayerLines("First - 3.25\n\nBroken - NaN"));
        check(before.equals(skill.snapshot()), "Reject entire invalid batch");
        var rated = skill.registerPlayerLines("Anne-Marie - NR\nJo Name\nC - 2\nD - 4\nE - 7\nF - 6");
        var removed = rated.getFirst();
        check(skill.skillEstimate(removed.id()).orElseThrow() == 5.0, "NR includes later rated players");
        var active = skill.readyMatch(1).orElseThrow();
        int slot = active.players().indexOf(removed);
        var replacement = rated.get(4);
        skill.movePlayer(skill.snapshot().revision(), replacement.id(), new QueuePosition(0), new CourtSlot(1, slot));
        var confirmed = skill.readyMatch(1).orElseThrow();
        var result = skill.completeMatch(1, confirmed.id(), Match.Team.A, null);
        check(result.match().players().contains(replacement) && !result.match().players().contains(removed)
            && skill.getGamesPlayed(removed.id()) == 0 && skill.skillEstimate(removed.id()).orElseThrow() == 5.0,
            "Rating and participation use confirmed lineup");
        check(skill.undo() && skill.undo() && skill.undo() && before.waiting().equals(skill.snapshot().waiting())
            && skill.getPlayers().isEmpty(), "Undo batch and matchmaking");

        var planned = OpenPlaySession.withInitialCourt();
        planned.setStackingMode(StackingMode.ROTATING_PARTNERS);
        var roster = planned.registerPlayerLines("A\nB\nC\nD\nGuest");
        var ids = roster.subList(0, 4).stream().map(Player::id).toList();
        var request = new SchedulePlan.Request(ids, List.of(), List.of(1), SchedulePlan.Length.MATCHES, 1);
        var plan = ScheduleSearch.generate(request, List.of(), ScheduleSearch.Limits.interactive(() -> false)).plan();
        planned.approveSchedule(planned.snapshot().revision(), plan, false);
        var assigned = planned.readyMatch(1).orElseThrow();
        var guest = roster.getLast().id();
        planned.movePlayer(planned.snapshot().revision(), guest, new QueuePosition(0), new CourtSlot(1, 0));
        check(planned.readyMatch(1).isEmpty() && planned.fixtureOnCourt(1).isPresent(), "Fixture mismatch is preserved and blocked");
        reject(() -> planned.completeMatch(1, assigned.id(), Match.Team.A, null));
        planned.movePlayer(planned.snapshot().revision(), assigned.players().getFirst().id(),
            new QueuePosition(0), new CourtSlot(1, 0));
        planned.completeMatch(1, planned.readyMatch(1).orElseThrow().id(), Match.Team.A, null);
        check(planned.scheduleProgress().orElseThrow().finished(), "Corrected fixture finishes");

        for (var mode : StackingMode.values()) {
            if (!mode.isAvailable()) continue;
            var current = OpenPlaySession.withInitialCourt();
            current.setStackingMode(mode);
            current.addCourt();
            current.registerPlayerLines("A\nB\nC\nD\nE\nF\nG\nH\nI");
            var oldId = current.getSessionId();
            current.resetSession();
            check(current.getPlayers().isEmpty() && current.getMatchHistory().isEmpty()
                && !current.undo() && !current.getSessionId().equals(oldId)
                && current.getCourts().equals(OpenPlaySession.withInitialCourt().getCourts())
                && current.snapshot().mode() == StackingMode.FIFO, "Fresh session in " + mode);
        }
        resetPlannedEvents();
        preserveWinnerAfterSameSideSwap();
        System.out.println("PASS automatic activation, stale results, swaps, hold, Undo, atomic registration, M6 ratings, fixture repair and reset");
        stressLiveModes();
    }

    private static void preserveWinnerAfterSameSideSwap() {
        var session = OpenPlaySession.withInitialCourt();
        session.setStackingMode(StackingMode.WINNER_STAYS);
        session.setWinnerStaysLimit(2);
        var roster = session.registerPlayerLines("A\nB\nC\nD\nE\nF\nG\nH");
        session.completeMatch(1, session.readyMatch(1).orElseThrow().id(), Match.Team.A, null);
        session.movePlayer(session.snapshot().revision(), roster.getFirst().id(), new CourtSlot(1, 0), new CourtSlot(1, 1));
        session.completeMatch(1, session.readyMatch(1).orElseThrow().id(), Match.Team.A, null);
        check(session.snapshot().waiting().containsAll(roster.subList(0, 2)),
            "Swapping the same retained pair does not reset its win limit");
    }

    private static void resetPlannedEvents() {
        for (var mode : List.of(StackingMode.ROTATING_PARTNERS, StackingMode.ROUND_ROBIN, StackingMode.TOURNAMENT)) {
            var session = OpenPlaySession.withInitialCourt();
            session.setStackingMode(mode);
            session.addCourt();
            var ids = session.registerPlayerLines("A\nB\nC\nD\nE\nF\nG\nH").stream().map(Player::id).toList();
            var teams = new ArrayList<DoublesTeam>();
            for (int i = 0; i < ids.size(); i += 2) teams.add(new DoublesTeam(ids.get(i), ids.get(i + 1)));
            if (mode == StackingMode.TOURNAMENT) {
                session.approveTournament(session.snapshot().revision(), TournamentBracket.random(teams, new Random(5)));
                var original = session.readyMatch(1).orElseThrow();
                var fixture = session.fixtureOnCourt(1).orElseThrow();
                session.movePlayer(session.snapshot().revision(), original.players().get(0).id(),
                    new CourtSlot(1, 0), new CourtSlot(1, 2));
                check(session.readyMatch(1).isEmpty(), "Mixed teams cannot advance the bracket");
                session.movePlayer(session.snapshot().revision(), original.players().get(1).id(),
                    new CourtSlot(1, 1), new CourtSlot(1, 3));
                var swapped = session.readyMatch(1).orElseThrow();
                session.completeMatch(1, swapped.id(), Match.Team.B, null);
                var winner = session.tournamentProgress().orElseThrow().games().stream()
                    .filter(game -> game.id().equals(fixture)).findFirst().orElseThrow().winner();
                check(winner.equals(new DoublesTeam(original.players().get(0).id(), original.players().get(1).id())),
                    "Bracket advances the displayed winning team after a side swap");
            } else {
                var request = new SchedulePlan.Request(mode == StackingMode.ROTATING_PARTNERS ? ids : List.of(),
                    mode == StackingMode.ROUND_ROBIN ? teams : List.of(), List.of(1, 2), SchedulePlan.Length.MATCHES, 2);
                var plan = ScheduleSearch.generate(request, List.of(), ScheduleSearch.Limits.interactive(() -> false)).plan();
                session.approveSchedule(session.snapshot().revision(), plan, false);
                var match = session.readyMatch(1).orElseThrow();
                session.completeMatch(1, match.id(), Match.Team.A, null);
                check(session.scheduleProgress().orElseThrow().currentRound() == 0, "Partially completed round");
            }
            check(session.readyMatch(2).isPresent() && session.getMatchHistory().size() == 1, "Reset an ongoing event with history");
            session.resetSession();
            check(session.scheduleProgress().isEmpty() && session.tournamentProgress().isEmpty()
                && session.getMatchHistory().isEmpty() && session.readyMatch(1).isEmpty() && !session.undo(),
                "Reset clears planned event state");
        }
    }

    private static void stressLiveModes() {
        int finishes = 0;
        for (var mode : StackingMode.values()) {
            if (!mode.isLive()) continue;
            for (int population : List.of(4, 5, 8, 10, 12, 17, 20, 40)) {
                for (int courts : List.of(1, 3)) {
                    var random = new Random(20261202L + population * 10L + courts);
                    var session = new OpenPlaySession(random);
                    session.setStackingMode(mode);
                    if (mode == StackingMode.WINNER_STAYS) session.setWinnerStaysLimit(3);
                    for (int court = 0; court < courts; court++) session.addCourt();
                    var input = new StringJoiner("\n");
                    for (int player = 0; player < population; player++) {
                        input.add("Player " + player + (mode == StackingMode.SKILL_BASED && player % 3 == 0
                            ? " - " + (2 + player % 6) : ""));
                    }
                    var roster = Set.copyOf(session.registerPlayerLines(input.toString()));
                    for (int game = 0; game < 80; game++) {
                        var before = session.snapshot();
                        var matches = before.courts().stream().flatMap(court -> court.activeMatch().stream()).toList();
                        check(!matches.isEmpty(), "Auto-activation stalled in " + mode + " with " + population);
                        var match = matches.get(random.nextInt(matches.size()));
                        session.completeMatch(match.courtNumber(), match.id(),
                            random.nextBoolean() ? Match.Team.A : Match.Team.B, null);
                        if (game % 17 == 0) {
                            check(session.undo() && session.snapshot().courts().equals(before.courts())
                                && session.snapshot().waiting().equals(before.waiting()), "Exact live finish Undo");
                            session.completeMatch(match.courtNumber(), match.id(), Match.Team.A, null);
                        }
                        var located = new ArrayList<>(session.snapshot().waiting());
                        located.addAll(session.getPendingPlayers());
                        session.snapshot().courts().forEach(court ->
                            court.slots().forEach(slot -> slot.ifPresent(located::add)));
                        check(located.size() == roster.size() && new HashSet<>(located).equals(roster), "Player conservation");
                        check(session.getMatchHistory().size() == game + 1, "One result per finish");
                        finishes++;
                    }
                    session.resetSession();
                    check(session.getMatchHistory().isEmpty() && session.getPendingPlayers().isEmpty()
                        && session.getPlayers().isEmpty() && !session.undo() && session.getCourts().size() == 1
                        && session.getWinnerStaysLimit() == 0 && session.snapshot().mode() == StackingMode.FIFO,
                        "Reset discards the live result and algorithm state for " + mode);
                }
            }
        }
        System.out.println("PASS " + finishes + " seeded live-mode finishes across eight populations and one or three courts");
    }

    private static void reject(Runnable action) {
        try {
            action.run();
        } catch (IllegalArgumentException expected) {
            return;
        }
        throw new AssertionError("Expected command rejection");
    }

    private static void check(boolean condition, String description) {
        if (!condition) throw new AssertionError(description);
    }
}
