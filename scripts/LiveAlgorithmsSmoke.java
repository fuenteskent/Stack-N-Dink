import com.stackanddink.core.Match;
import com.stackanddink.core.OpenPlaySession;
import com.stackanddink.core.OpenPlaySession.CourtSlot;
import com.stackanddink.core.OpenPlaySession.PendingPosition;
import com.stackanddink.core.OpenPlaySession.QueuePosition;
import com.stackanddink.core.OpenPlaySession.Status;
import com.stackanddink.core.StackingMode;
import com.stackanddink.core.model.Player;
import java.util.HashSet;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.UUID;

/** Development checks against the production session. Run with java --class-path target/classes scripts/LiveAlgorithmsSmoke.java. */
public class LiveAlgorithmsSmoke {
    public static void main(String[] args) {
        fifo();
        System.out.println("PASS: FIFO focused checks and 60 multi-court rotations");
        failedRandomDraw();
        wwllRouting();
        wwllFixedPairs();
        wwllStress();
        winnerStays();
        mixedModes();
    }

    private static void failedRandomDraw() {
        var random = new Random(45) {
            private boolean firstDraw = true;

            @Override
            public double nextDouble() {
                if (firstDraw) {
                    firstDraw = false;
                    throw new IllegalStateException("Scripted random draw failure");
                }
                return super.nextDouble();
            }
        };
        var session = wwll(5, 1, random);
        var before = session.snapshot();
        Match match = session.readyMatch(1).orElseThrow();
        try {
            session.completeMatch(1, match.id(), Match.Team.A, null);
            throw new AssertionError("Expected the injected random draw failure");
        } catch (IllegalStateException expected) {
            equal("Scripted random draw failure", expected.getMessage());
        }
        equal(before, session.snapshot());
        equal(List.of(), session.getMatchHistory());
        equal(0, session.getGamesPlayed(match.players().getFirst().id()));
        equal(match, session.readyMatch(1).orElseThrow());
        invariant(session);
        session.completeMatch(1, match.id(), Match.Team.A, null);
        equal(1, session.getMatchHistory().size());
        session.undo();
        equal(before.courts(), session.snapshot().courts());
        equal(List.of(), session.getMatchHistory());
        session.undo();
        equal(4, session.getPlayers().size());
        invariant(session);
        System.out.println("PASS: WWLL failed-draw rollback, retry, and Undo");
    }

    private static void winnerStays() {
        for (Match.Team winner : Match.Team.values()) {
            var session = session(8, 1);
            session.setStackingMode(StackingMode.WINNER_STAYS);
            equal(0, session.getWinnerStaysLimit());
            Match match = session.startMatch(1);
            var before = session.snapshot();
            session.completeMatch(1, match.id(), winner, null);
            equal(winner == Match.Team.A ? "ABEF" : "EFCD", slots(session, 1));
            equal(winner == Match.Team.A ? "GHCD" : "GHAB", waiting(session));
            equal(Status.READY, court(session, 1).status());
            reject(() -> session.completeMatch(1, match.id(), winner, null));
            session.undo();
            equal(before.courts(), session.snapshot().courts());
            equal(before.waiting(), session.snapshot().waiting());
            invariant(session);
        }
        for (int players : List.of(4, 5)) {
            var session = session(players, 1);
            session.setStackingMode(StackingMode.WINNER_STAYS);
            finish(session, 1, Match.Team.A);
            equal(players == 4 ? "ABCD" : "ABEC", slots(session, 1));
            equal(players == 4 ? "" : "D", waiting(session));
            invariant(session);
        }
        var capped = session(8, 1);
        capped.setStackingMode(StackingMode.WINNER_STAYS);
        reject(() -> capped.setWinnerStaysLimit(-1));
        capped.setWinnerStaysLimit(2);
        finish(capped, 1, Match.Team.A);
        var canceled = capped.startMatch(1);
        capped.cancelMatch(1, canceled.id());
        reject(() -> capped.completeMatch(1, canceled.id(), Match.Team.A, null));
        equal("ABEF", slots(capped, 1));
        finish(capped, 1, Match.Team.A);
        equal("GHCD", slots(capped, 1));
        equal("ABEF", waiting(capped));
        capped.undo();
        equal("ABEF", slots(capped, 1));
        Match restored = court(capped, 1).activeMatch().orElseThrow();
        capped.setWinnerStaysLimit(0);
        capped.completeMatch(1, restored.id(), Match.Team.A, null);
        equal("GHCD", slots(capped, 1));
        finish(capped, 1, Match.Team.A);
        equal("GHAB", slots(capped, 1));
        invariant(capped);

        var manual = session(8, 1);
        manual.setStackingMode(StackingMode.WINNER_STAYS);
        manual.setWinnerStaysLimit(2);
        finish(manual, 1, Match.Team.A);
        manual.insertIntoQueue(manual.snapshot().revision(), id(manual, "B"), new CourtSlot(1, 1), 1);
        manual.addPlayer("I");
        equal("A_EF", slots(manual, 1));
        equal("GBHCDI", waiting(manual));
        manual.resumeAutofill(1);
        equal("AGEF", slots(manual, 1));
        finish(manual, 1, Match.Team.A);
        equal("AGBH", slots(manual, 1));
        equal("CDIEF", waiting(manual));
        invariant(manual);

        for (int limit : List.of(0, 3)) {
            var multi = session(17, 3);
            multi.setStackingMode(StackingMode.WINNER_STAYS);
            multi.setWinnerStaysLimit(limit);
            var random = new Random(9143);
            var lastSide = new Match.Team[4];
            var streak = new int[4];
            for (int i = 0; i < 90; i++) {
                int number = random.nextInt(1, 4);
                Match.Team winner = random.nextBoolean() ? Match.Team.A : Match.Team.B;
                var before = multi.snapshot();
                var expected = new ArrayList<>(before.waiting());
                var oldSlots = court(multi, number).slots().stream().map(Optional::orElseThrow).toList();
                streak[number] = lastSide[number] == winner ? streak[number] + 1 : 1;
                lastSide[number] = winner;
                boolean reached = limit > 0 && streak[number] == limit;
                if (reached) {
                    expected.addAll(oldSlots);
                    streak[number] = 0;
                } else {
                    int offset = winner == Match.Team.A ? 2 : 0;
                    expected.addAll(oldSlots.subList(offset, offset + 2));
                }
                finish(multi, number, winner);
                var expectedSlots = new ArrayList<>(oldSlots);
                for (int slot = 0; slot < 4; slot++) {
                    if (reached || slot / 2 == winner.opponent().ordinal()) {
                        expectedSlots.set(slot, expected.removeFirst());
                    }
                }
                equal(expectedSlots, court(multi, number).slots().stream().map(Optional::orElseThrow).toList());
                equal(expected, multi.snapshot().waiting());
                for (var view : before.courts()) {
                    if (view.court().number() != number) {
                        equal(view, court(multi, view.court().number()));
                    }
                }
                invariant(multi);
            }
        }
        System.out.println("PASS: Winner Stays focused checks and 180 seeded multi-court rotations");
    }

    private static void mixedModes() {
        var session = session(12, 2);
        Match fifo = session.startMatch(1);
        session.setStackingMode(StackingMode.WIN_WIN_LOSE_LOSE);
        var initialWwll = session.readyMatch(2).orElseThrow();
        finish(session, 2, Match.Team.B);
        equal("GHEF", pending(session));
        equal(fifo, court(session, 1).activeMatch().orElseThrow());
        session.fixPair(id(session, "A"), id(session, "H"));
        session.completeMatch(1, fifo.id(), Match.Team.B, null);
        equal("ABCD", slots(session, 1));
        equal("GHEF", pending(session));
        session.setStackingMode(StackingMode.WINNER_STAYS);
        equal("GHEF", waiting(session));
        equal("", pending(session));
        reject(() -> session.completeMatch(2, initialWwll.id(), Match.Team.B, null));
        Match stays = session.startMatch(1);
        session.setStackingMode(StackingMode.WIN_WIN_LOSE_LOSE);
        session.completeMatch(1, stays.id(), Match.Team.A, null);
        equal("ABGH", slots(session, 1));
        equal("EFCD", waiting(session));
        equal(Optional.of(id(session, "H")), session.getFixedPartner(id(session, "A")));
        equal(List.of(StackingMode.WIN_WIN_LOSE_LOSE, StackingMode.FIFO, StackingMode.WINNER_STAYS),
            session.getMatchHistory().stream().map(result -> result.match().mode()).toList());
        session.undo();
        equal(stays, court(session, 1).activeMatch().orElseThrow());
        equal("GHEF", waiting(session));
        reject(() -> session.setStackingMode(StackingMode.ROTATING_PARTNERS));
        equal(StackingMode.WIN_WIN_LOSE_LOSE, session.snapshot().mode());
        invariant(session);
        System.out.println("PASS: Mixed-mode active matches, pending release, history, and Undo");
    }

    private static void wwllRouting() {
        var session = wwll(8, 2, predictable(0.0));
        Match first = session.readyMatch(1).orElseThrow();
        var secondCourt = court(session, 2);
        session.completeMatch(1, first.id(), Match.Team.A, new Match.Score(11, 8));
        equal("____", slots(session, 1));
        equal("ABCD", pending(session));
        equal("", waiting(session));
        equal(secondCourt, court(session, 2));
        equal(1, session.getGamesPlayed(id(session, "A")));
        equal(1, session.getPartnershipCount(id(session, "B"), id(session, "A")));
        equal(0, session.getPartnershipCount(id(session, "A"), id(session, "C")));
        invariant(session);
        var withPending = session.snapshot();
        reject(() -> session.movePlayer(withPending.revision(), id(session, "A"),
            new PendingPosition(0), new CourtSlot(2, 4)));
        equal(withPending, session.snapshot());
        equal("ABCD", pending(session));
        var second = session.readyMatch(2).orElseThrow();
        move(session, "E", new CourtSlot(2, 0), new CourtSlot(2, 1));
        equal("ABCD", pending(session));
        reject(() -> session.completeMatch(2, second.id(), Match.Team.B, null));
        session.undo();
        finish(session, 2, Match.Team.B);
        equal("AGBH", slots(session, 2));
        equal("____", slots(session, 1));
        equal("CDEF", waiting(session));
        equal("", pending(session));
        invariant(session);
        session.undo();
        equal(withPending.courts(), session.snapshot().courts());
        equal("ABCD", pending(session));
        equal(0, session.getGamesPlayed(id(session, "E")));
        session.undo();
        equal("ABCD", slots(session, 1));
        equal("", pending(session));
        equal(0, session.getPartnershipCount(id(session, "A"), id(session, "B")));
        equal(first, session.readyMatch(1).orElseThrow());

        var even = wwll(10, 1, predictable(0.0));
        finish(even, 1, Match.Team.B);
        equal("EFGH", slots(even, 1));
        equal("IJCDAB", waiting(even));
        equal("", pending(even));
        var oddLow = wwll(11, 1, predictable(0.0));
        var oddHigh = wwll(11, 1, predictable(0.9));
        finish(oddLow, 1, Match.Team.A);
        finish(oddHigh, 1, Match.Team.A);
        equal("IJKACDB", waiting(oddLow));
        equal("IJKBCDA", waiting(oddHigh));

        var uneven = wwll(5, 1, predictable(0.9));
        finish(uneven, 1, Match.Team.A);
        // E has not played and wins alongside a player who has played once.
        equal("ECBD", slots(uneven, 1));
        finish(uneven, 1, Match.Team.A);
        equal("C", waiting(uneven));
        equal(1, uneven.getGamesPlayed(id(uneven, "E")));
        equal(2, uneven.getGamesPlayed(id(uneven, "C")));

        var small = wwll(4, 1, predictable(0.0));
        finish(small, 1, Match.Team.A);
        equal("ACBD", slots(small, 1));
        equal("", pending(small));
        small.fixPair(id(small, "A"), id(small, "C"));
        small.fixPair(id(small, "B"), id(small, "D"));
        finish(small, 1, Match.Team.A);
        equal("ACBD", slots(small, 1));
        invariant(small);

        finish(session, 1, Match.Team.A);
        session.renamePlayer(id(session, "A"), "a");
        equal("aBCD", pending(session));
        var undecided = session.snapshot();
        session.setStackingMode(StackingMode.FIFO);
        equal("aBCD", waiting(session));
        equal("", pending(session));
        equal(undecided.courts(), session.snapshot().courts());
        session.undo();
        equal("aBCD", pending(session));
        session.addPlayers(List.of("I", "J"));
        equal("IJ", waiting(session));
        equal("", pending(session));
        invariant(session);
        session.undo();
        var playing = session.startMatch(2);
        equal(false, session.removeCourt(2));
        reject(() -> session.removePlayer(id(session, "E")));
        session.setStackingMode(StackingMode.FIFO);
        equal(playing, court(session, 2).activeMatch().orElseThrow());
        var result = session.completeMatch(2, playing.id(), Match.Team.B, null);
        equal(StackingMode.WIN_WIN_LOSE_LOSE, result.match().mode());
        equal("", pending(session));
        invariant(session);
        System.out.println("PASS: WWLL modulo branches, pending/deadlock, stale results, history, and switching");
    }

    private static void wwllFixedPairs() {
        var session = wwll(10, 0, predictable(0.0));
        session.fixPair(id(session, "A"), id(session, "H"));
        reject(() -> session.fixPair(id(session, "A"), id(session, "B")));
        reject(() -> session.fixPair(id(session, "B"), id(session, "B")));
        session.addCourt();
        equal("AHBC", slots(session, 1));
        equal("DEFGIJ", waiting(session));
        session.unfixPair(id(session, "H"));
        equal(Optional.empty(), session.getFixedPartner(id(session, "A")));
        equal("AHBC", slots(session, 1));
        session.undo();
        equal(Optional.of(id(session, "H")), session.getFixedPartner(id(session, "A")));
        equal(true, session.removeCourt(1));
        equal("DEFGIJAHBC", waiting(session));
        UUID a = id(session, "A");
        session.removePlayer(a);
        equal(Optional.empty(), session.getFixedPartner(id(session, "H")));
        session.undo();
        equal(Optional.of(a), session.getFixedPartner(id(session, "H")));
        invariant(session);

        var partial = wwll(3, 1, predictable(0.0));
        partial.fixPair(id(partial, "A"), id(partial, "C"));
        move(partial, "A", new QueuePosition(0), new CourtSlot(1, 3));
        partial.addPlayer("D");
        equal("BDCA", slots(partial, 1));
        finish(partial, 1, Match.Team.B);
        equal(1, partial.getPartnershipCount(id(partial, "A"), id(partial, "C")));
        partial.removePlayer(id(partial, "C"));
        equal(Optional.empty(), partial.getFixedPartner(id(partial, "A")));
        equal(Status.WAITING_FOR_PLAYERS, court(partial, 1).status());
        equal(3L, court(partial, 1).slots().stream().flatMap(Optional::stream).count());
        equal(0, partial.getPartnershipCount(id(partial, "A"), idFromResult(partial, "C")));
        partial.undo();
        equal(1, partial.getPartnershipCount(id(partial, "A"), id(partial, "C")));

        // Put A and C on adjacent teams while the courts are empty, then trigger fill.
        var manual = wwll(2, 1, predictable(0.0));
        manual.fixPair(id(manual, "A"), id(manual, "B"));
        move(manual, "A", new QueuePosition(0), new CourtSlot(1, 0));
        move(manual, "B", new QueuePosition(0), new CourtSlot(1, 2));
        manual.addPlayers(List.of("C", "D", "E"));
        equal("A_B_", slots(manual, 1));
        equal("CDE", waiting(manual));
        manual.unfixPair(id(manual, "A"));
        equal("ACBD", slots(manual, 1));
        equal("E", waiting(manual));

        var pending = wwll(8, 2, predictable(0.0));
        pending.fixPair(id(pending, "A"), id(pending, "E"));
        finish(pending, 1, Match.Team.A);
        equal("ABCD", pending(pending));
        move(pending, "A", new PendingPosition(0), new CourtSlot(1, 3));
        equal("___A", slots(pending, 1));
        equal("BCD", waiting(pending));
        equal("", pending(pending));
        pending.undo();
        equal("ABCD", pending(pending));
        pending.removePlayer(id(pending, "A"));
        equal("", pending(pending));
        equal(Optional.empty(), pending.getFixedPartner(id(pending, "E")));
        invariant(pending);
        System.out.println("PASS: WWLL fixed-pair priority, manual constraints, pending moves and roster changes");
    }

    private static void wwllStress() {
        int completions = 0;
        for (int size : List.of(4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 20, 24, 40)) {
            for (int pattern = 0; pattern < 4; pattern++) {
                int courtCount = pattern == 0 ? 1 : Math.min(5, size / 4);
                var random = new TrackedRandom(size * 501L + pattern);
                var session = wwll(size, courtCount, random);
                if (pattern >= 2) {
                    session.fixPair(id(session, "A"), id(session, "B"));
                }
                if (pattern == 3) {
                    session.fixPair(id(session, "C"), id(session, "D"));
                }
                var schedule = new Random(size * 131L + pattern);
                for (int index = 0; index < 100; index++) {
                    session.fillAvailableCourts();
                    var before = session.snapshot();
                    List<Integer> ready = before.courts().stream().filter(view -> view.status() == Status.READY)
                        .map(view -> view.court().number()).toList();
                    if (ready.isEmpty()) {
                        throw new AssertionError("Deadlock at size " + size + ", pattern " + pattern + ", rotation " + index);
                    }
                    int number = switch (pattern) {
                        case 0 -> ready.getFirst();
                        case 1 -> ready.get(index % ready.size());
                        case 2 -> ready.get((index / 3) % ready.size());
                        default -> ready.get(schedule.nextInt(ready.size()));
                    };
                    Match.Team winner = switch (pattern) {
                        case 0 -> Match.Team.A;
                        case 1 -> Match.Team.B;
                        case 2 -> index % 2 == 0 ? Match.Team.A : Match.Team.B;
                        default -> schedule.nextBoolean() ? Match.Team.A : Match.Team.B;
                    };
                    checkWwllCompletion(session, number, winner, random);
                    completions++;
                }
            }
        }
        System.out.println("PASS: " + completions + " WWLL rotations across 72 seeded runs");
    }

    private static void checkWwllCompletion(OpenPlaySession session, int number, Match.Team winner, TrackedRandom random) {
        var before = session.snapshot();
        var pending = session.getPendingPlayers();
        var expectedQueue = new ArrayList<>(before.waiting());
        var games = new HashMap<UUID, Integer>();
        var partnerships = new HashMap<List<UUID>, Integer>();
        for (Player player : session.getPlayers()) {
            games.put(player.id(), session.getGamesPlayed(player.id()));
        }
        Match match = session.readyMatch(number).orElseThrow();
        for (Match.Team team : Match.Team.values()) {
            List<UUID> pair = match.team(team).stream().map(Player::id).toList();
            partnerships.put(pair, session.getPartnershipCount(pair.getFirst(), pair.getLast()));
            pair.forEach(id -> games.merge(id, 1, Integer::sum));
        }
        Match.Result result = session.completeMatch(number, match.id(), winner, null);
        equal(match, result.match());
        equal(winner, result.winner());
        List<Player> winners = match.team(winner);
        List<Player> losers = match.team(winner.opponent());
        var expectedPending = new ArrayList<Player>();
        switch (session.getPlayers().size() % 4) {
            case 0 -> {
                if (pending.isEmpty()) {
                    expectedPending.addAll(winners);
                    expectedPending.addAll(losers);
                    if (session.getPendingPlayers().isEmpty()) {
                        equal(false, before.courts().stream().anyMatch(view -> view.court().number() != number
                            && view.status() == Status.READY));
                        equal(List.of(), firstEligibleGroup(session, expectedQueue));
                        expectedQueue.addAll(expectedPending);
                        expectedPending.clear();
                    }
                } else {
                    expectedQueue.addAll(pending.subList(0, 2));
                    expectedQueue.addAll(winners);
                    expectedQueue.addAll(pending.subList(2, 4));
                    expectedQueue.addAll(losers);
                }
            }
            case 2 -> {
                expectedQueue.addAll(winners);
                expectedQueue.addAll(losers);
            }
            default -> {
                int comparison = Integer.compare(games.get(winners.getFirst().id()), games.get(winners.getLast().id()));
                int first = comparison < 0 || (comparison == 0 && random.lastDouble < 0.5) ? 0 : 1;
                expectedQueue.add(winners.get(first));
                expectedQueue.addAll(losers);
                expectedQueue.add(winners.get(1 - first));
            }
        }
        equal(expectedPending, session.getPendingPlayers());
        List<Player> selected = firstEligibleGroup(session, expectedQueue);
        var actual = court(session, number).slots().stream().flatMap(Optional::stream).toList();
        equal(new HashSet<>(selected), new HashSet<>(actual));
        if (!selected.isEmpty()) {
            verifyOptimal(session, actual);
        }
        expectedQueue.removeAll(selected);
        equal(expectedQueue, session.snapshot().waiting());
        games.forEach((id, count) -> equal(count, session.getGamesPlayed(id)));
        partnerships.forEach((pair, count) -> equal(count + 1,
            session.getPartnershipCount(pair.getFirst(), pair.getLast())));
        for (var view : before.courts()) {
            if (view.court().number() != number) {
                equal(view, court(session, view.court().number()));
            }
        }
        invariant(session);
    }

    private static List<Player> firstEligibleGroup(OpenPlaySession session, List<Player> queue) {
        var units = new ArrayList<List<Player>>();
        var added = new HashSet<UUID>();
        for (Player player : queue) {
            if (!added.add(player.id())) {
                continue;
            }
            var partner = session.getFixedPartner(player.id());
            if (partner.isEmpty()) {
                units.add(List.of(player));
            } else {
                queue.stream().filter(other -> partner.get().equals(other.id())).findFirst().ifPresent(other -> {
                    added.add(other.id());
                    units.add(List.of(player, other));
                });
            }
        }
        return firstGroup(units, 0, 4);
    }

    private static List<Player> firstGroup(List<List<Player>> units, int start, int needed) {
        for (int i = start; i < units.size(); i++) {
            var unit = units.get(i);
            if (unit.size() == needed) {
                return unit;
            }
            if (unit.size() < needed) {
                var rest = firstGroup(units, i + 1, needed - unit.size());
                if (!rest.isEmpty()) {
                    var group = new ArrayList<>(unit);
                    group.addAll(rest);
                    return group;
                }
            }
        }
        return List.of();
    }

    private static void verifyOptimal(OpenPlaySession session, List<Player> actual) {
        int actualScore = score(session, actual.get(0), actual.get(1), actual.get(2), actual.get(3));
        int best = Math.min(actualScore, Math.min(
            score(session, actual.get(0), actual.get(2), actual.get(1), actual.get(3)),
            score(session, actual.get(0), actual.get(3), actual.get(1), actual.get(2))));
        equal(best, actualScore);
        equal(true, actualScore != Integer.MAX_VALUE);
    }

    private static int score(OpenPlaySession session, Player a, Player b, Player c, Player d) {
        if (!session.getFixedPartner(a.id()).orElse(b.id()).equals(b.id())
            || !session.getFixedPartner(b.id()).orElse(a.id()).equals(a.id())
            || !session.getFixedPartner(c.id()).orElse(d.id()).equals(d.id())
            || !session.getFixedPartner(d.id()).orElse(c.id()).equals(c.id())) {
            return Integer.MAX_VALUE;
        }
        int top = session.getPartnershipCount(a.id(), b.id());
        int bottom = session.getPartnershipCount(c.id(), d.id());
        return 1000 * (top + bottom) + Math.max(top, bottom);
    }

    private static OpenPlaySession wwll(int players, int courts, Random random) {
        var session = new OpenPlaySession(random);
        session.setStackingMode(StackingMode.WIN_WIN_LOSE_LOSE);
        populate(session, players, courts);
        return session;
    }

    private static Random predictable(double value) {
        return new Random(0) {
            @Override public int nextInt(int bound) { return 0; }
            @Override public double nextDouble() { return value; }
        };
    }

    private static final class TrackedRandom extends Random {
        private double lastDouble;

        private TrackedRandom(long seed) {
            super(seed);
        }

        @Override
        public double nextDouble() {
            lastDouble = super.nextDouble();
            return lastDouble;
        }
    }

    private static void fifo() {
        for (Match.Team winner : Match.Team.values()) {
            var session = session(10, 1);
            Match match = session.startMatch(1);
            var before = session.snapshot();
            Match.Result result = session.completeMatch(1, match.id(), winner, null);
            equal("EFGH", slots(session, 1));
            equal("IJABCD", waiting(session));
            equal(Optional.empty(), result.score());
            var finished = session.snapshot();
            reject(() -> session.completeMatch(1, match.id(), winner, null));
            equal(finished, session.snapshot());
            session.undo();
            equal(before.courts(), session.snapshot().courts());
            equal(before.waiting(), session.snapshot().waiting());
            equal(List.of(), session.getMatchHistory());
            invariant(session);
        }
        for (int first : List.of(1, 2)) {
            var session = session(10, 2);
            int other = 3 - first;
            var untouched = court(session, other);
            finish(session, first, Match.Team.B);
            equal(untouched, court(session, other));
            equal(first == 1 ? "IJAB" : "IJEF", slots(session, first));
            finish(session, other, Match.Team.A);
            equal(first == 1 ? "CDEF" : "GHAB", slots(session, other));
            equal(first == 1 ? "GH" : "CD", waiting(session));
            invariant(session);
        }
        var small = session(4, 1);
        finish(small, 1, Match.Team.B);
        equal("ABCD", slots(small, 1));

        var session = session(3, 1);
        UUID a = session.getPlayers().getFirst().id();
        session.movePlayer(session.snapshot().revision(), a, new QueuePosition(0), new CourtSlot(1, 3));
        session.addPlayer("D");
        equal("BCDA", slots(session, 1));
        long revision = session.snapshot().revision();
        session.insertIntoQueue(revision, a, new CourtSlot(1, 3), 0);
        session.addPlayer("E");
        Player duplicate = session.addPlayer("E");
        equal("BCD_", slots(session, 1));
        equal("AEE", waiting(session));
        session.insertIntoQueue(session.snapshot().revision(), duplicate.id(), new QueuePosition(2), 0);
        equal(duplicate.id(), session.snapshot().waiting().getFirst().id());
        var held = session.snapshot();
        reject(() -> session.movePlayer(revision, a, new QueuePosition(1), new CourtSlot(1, 3)));
        equal(held, session.snapshot());
        session.resumeAutofill(1);
        equal(duplicate.id(), court(session, 1).slots().getLast().orElseThrow().id());
        invariant(session);

        var multi = session(16, 3);
        Random random = new Random(82);
        for (int i = 0; i < 60; i++) {
            int number = random.nextInt(1, 4);
            var previous = multi.snapshot().courts();
            finish(multi, number, i % 2 == 0 ? Match.Team.A : Match.Team.B);
            for (var view : previous) {
                if (view.court().number() != number) {
                    equal(view, court(multi, view.court().number()));
                }
            }
            invariant(multi);
        }
    }

    private static OpenPlaySession session(int players, int courts) {
        // Script the identity permutation for examples with fixed slot expectations.
        var session = new OpenPlaySession(new Random(0) {
            @Override
            public int nextInt(int bound) {
                return bound - 1;
            }
        });
        populate(session, players, courts);
        return session;
    }

    private static void populate(OpenPlaySession session, int players, int courts) {
        for (int i = 0; i < courts; i++) {
            session.addCourt();
        }
        for (int i = 0; i < players; i++) {
            session.addPlayer(Character.toString('A' + i));
        }
    }

    private static Match.Result finish(OpenPlaySession session, int number, Match.Team winner) {
        Match match = session.readyMatch(number).orElseGet(() -> session.startMatch(number));
        return session.completeMatch(number, match.id(), winner, null);
    }

    private static OpenPlaySession.CourtView court(OpenPlaySession session, int number) {
        return session.snapshot().courts().stream().filter(view -> view.court().number() == number)
            .findFirst().orElseThrow();
    }

    private static String slots(OpenPlaySession session, int number) {
        return String.join("", court(session, number).slots().stream().map(slot -> slot.map(Player::name).orElse("_")).toList());
    }

    private static String waiting(OpenPlaySession session) {
        return String.join("", session.snapshot().waiting().stream().map(Player::name).toList());
    }

    private static String pending(OpenPlaySession session) {
        return String.join("", session.getPendingPlayers().stream().map(Player::name).toList());
    }

    private static UUID id(OpenPlaySession session, String name) {
        return session.getPlayers().stream().filter(player -> player.name().equals(name)).findFirst().orElseThrow().id();
    }

    private static UUID idFromResult(OpenPlaySession session, String name) {
        return session.getMatchHistory().getLast().match().players().stream()
            .filter(player -> player.name().equals(name)).findFirst().orElseThrow().id();
    }

    private static void move(OpenPlaySession session, String name, OpenPlaySession.Location source,
                             OpenPlaySession.Location target) {
        session.movePlayer(session.snapshot().revision(), id(session, name), source, target);
    }

    private static void invariant(OpenPlaySession session) {
        var ids = new HashSet<UUID>();
        var snapshot = session.snapshot();
        for (Player player : snapshot.waiting()) {
            equal(true, ids.add(player.id()));
        }
        for (Player player : session.getPendingPlayers()) {
            equal(true, ids.add(player.id()));
        }
        for (var view : snapshot.courts()) {
            equal(4, view.slots().size());
            for (Player player : view.slots().stream().flatMap(Optional::stream).toList()) {
                equal(true, ids.add(player.id()));
            }
        }
        equal(new HashSet<>(session.getPlayers().stream().map(Player::id).toList()), ids);
    }

    private static void reject(Runnable action) {
        try {
            action.run();
        } catch (IllegalArgumentException expected) {
            return;
        }
        throw new AssertionError("Expected command rejection");
    }

    private static void equal(Object expected, Object actual) {
        if (!expected.equals(actual)) {
            throw new AssertionError("Expected " + expected + ", got " + actual);
        }
    }
}
