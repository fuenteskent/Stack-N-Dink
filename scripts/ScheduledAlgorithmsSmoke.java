import com.stackanddink.core.DoublesTeam;
import com.stackanddink.core.Match;
import com.stackanddink.core.OpenPlaySession;
import com.stackanddink.core.ScheduleFairness;
import com.stackanddink.core.SchedulePlan;
import com.stackanddink.core.ScheduleRules;
import com.stackanddink.core.ScheduleSearch;
import com.stackanddink.core.StackingMode;
import com.stackanddink.core.TournamentBracket;
import com.stackanddink.core.model.Player;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.stream.IntStream;

/** Standalone checks through the shipping schedule generator, validator and session. */
public class ScheduledAlgorithmsSmoke {
    public static void main(String[] args) {
        rotating();
        fixed();
        automaticFairness();
        tournament();
        crossModes();
    }

    private static void automaticFairness() {
        var rotating = List.of(
            request(players(5), List.of(), 1, SchedulePlan.Length.ROUNDS, 2, Map.of()),
            request(players(6), List.of(), 2, SchedulePlan.Length.ROUNDS, 5, Map.of()),
            request(players(8), List.of(), 2, SchedulePlan.Length.ROUNDS, 5, Map.of()),
            request(players(10), List.of(), 1, SchedulePlan.Length.MATCHES, 20, Map.of()),
            request(players(12), List.of(), 2, SchedulePlan.Length.ROUNDS, 5, Map.of()),
            request(players(17), List.of(), 3, SchedulePlan.Length.ROUNDS, 6, Map.of()),
            request(players(20), List.of(), 3, SchedulePlan.Length.ROUNDS, 6, Map.of()));
        var fixed = List.of(
            request(List.of(), teams(players(6)), 1, SchedulePlan.Length.MATCHES, 3, Map.of()),
            request(List.of(), teams(players(8)), 2, SchedulePlan.Length.MATCHES, 12, Map.of()),
            request(List.of(), teams(players(10)), 2, SchedulePlan.Length.MATCHES, 10, Map.of()),
            request(List.of(), teams(players(12)), 2, SchedulePlan.Length.MATCHES, 15, Map.of()),
            request(List.of(), teams(players(14)), 3, SchedulePlan.Length.MATCHES, 21, Map.of()),
            request(List.of(), teams(players(18)), 2, SchedulePlan.Length.MATCHES, 36, Map.of()),
            request(List.of(), teams(players(20)), 3, SchedulePlan.Length.MATCHES, 15, Map.of()));
        for (var request : java.util.stream.Stream.concat(rotating.stream(), fixed.stream()).toList()) {
            long started = System.nanoTime();
            var result = generate(request, List.of());
            long elapsed = (System.nanoTime() - started) / 1_000_000;
            check(result.status() == ScheduleSearch.Status.FOUND, request + " yielded " + result);
            var plan = result.plan();
            var report = independentFairness(plan);
            check(report.matches().stream().allMatch(ScheduleRules.Checkpoint::balanced), "ideal at every planned match");
            check(report.roundEnds().stream().allMatch(ScheduleRules.Checkpoint::balanced), "ideal at every round boundary");
            var checkpoints = report.checkpoints().stream().filter(ScheduleRules.Checkpoint::exact)
                .map(checkpoint -> checkpoint.matches() + "=" + checkpoint.actual().minimum()).toList();
            if (!request.fixed() && request.entrants().size() == 10) {
                equal(List.of("5=2", "10=4", "15=6", "20=8"), checkpoints);
            }
            if (request.fixed() && request.teams().size() == 9) {
                equal(List.of("9=2", "18=4", "27=6", "36=8"), checkpoints);
                check(plan.rounds().stream().flatMap(round -> round.fixtures().stream()).allMatch(f -> f.cycle() == 1),
                    "complete first opponent cycle");
            }
            System.out.printf("%s %d entrants, %d courts, %d matches/%d rounds: exact %s, final %d–%d, "
                    + "%d nodes, %d ms%n", request.fixed() ? "M7" : "M5", request.entrants().size(),
                request.courts().size(), plan.matches(), plan.rounds().size(), checkpoints,
                report.matches().getLast().actual().minimum(), report.matches().getLast().actual().maximum(),
                result.nodes(), elapsed);
        }
        var impossible = request(players(5), List.of(), 1, SchedulePlan.Length.ROUNDS, 4, Map.of());
        equal(ScheduleSearch.Status.INFEASIBLE, generate(impossible, List.of()).status());
        reject(() -> new SchedulePlan.Request(players(5), List.of(), List.of(1), SchedulePlan.Length.MATCHES, 0));
        reject(() -> new SchedulePlan.Request(players(5), List.of(), List.of(1, 1), SchedulePlan.Length.MATCHES, 3));
        var limited = request(players(12), List.of(), 2, SchedulePlan.Length.MATCHES, 15, Map.of());
        var fallback = ScheduleSearch.generate(limited, List.of(),
            new ScheduleSearch.Limits(40_000, Duration.ofSeconds(4), () -> false));
        equal(ScheduleSearch.Status.FOUND, fallback.status());
        var measured = independentFairness(fallback.plan());
        equal(15, fallback.plan().matches());
        check(measured.checkpoints().stream().anyMatch(step -> step.exact() && !step.balanced()), "missed exact target reported");
        check(fallback.detail().contains("missed"), "fallback explains fairness deviations");
        System.out.println("PASS automatic targets, per-fixture distributions, round ends, all partial orders, and valid fallback");
    }

    private static ScheduleRules.Report independentFairness(SchedulePlan plan) {
        var request = plan.request();
        var report = ScheduleRules.validate(plan, List.of());
        var entrants = request.entrants();
        var targets = new ScheduleFairness(request, List.of());
        int size = entrants.size();
        int perMatch = request.fixed() ? 2 : 4;
        int expectedInterval = IntStream.rangeClosed(1, size).filter(m -> m * perMatch % size == 0).findFirst().orElseThrow();
        equal(expectedInterval, targets.equalityInterval());
        equal(expectedInterval, targets.firstEqualityMatch());
        equal(plan.matches(), report.matches().size());
        equal(plan.rounds().size(), report.roundEnds().size());
        var counts = new int[size];
        var streaks = new int[size];
        int matches = 0;
        int alternate = 0;
        var edges = new HashSet<Set<DoublesTeam>>();
        int cycle = 1;
        for (int round = 0; round < plan.rounds().size(); round++) {
            var fixtures = plan.rounds().get(round).fixtures();
            var changes = new ArrayList<List<Integer>>();
            var courts = new HashSet<Integer>();
            var playing = new HashSet<Integer>();
            for (var fixture : fixtures) {
                check(request.courts().contains(fixture.court()) && courts.add(fixture.court()), "court use");
                var sides = List.of(fixture.top(), fixture.bottom());
                if (request.fixed()) {
                    equal(cycle, fixture.cycle());
                    check(edges.add(Set.copyOf(sides)), "early repeated matchup");
                    if (edges.size() == size * (size - 1) / 2) {
                        edges.clear();
                        cycle++;
                    }
                }
                var participants = request.fixed() ? sides.stream().map(team -> entrants.indexOf(team.players())).toList()
                    : fixture.players().stream().map(id -> entrants.indexOf(List.of(id))).toList();
                participants.forEach(entrant -> check(entrant >= 0 && playing.add(entrant), "eligible unique entrant"));
                changes.add(participants);
            }
            for (int mask = 1; mask < (1 << fixtures.size()) - 1; mask++) {
                var partial = counts.clone();
                for (int i = 0; i < changes.size(); i++) {
                    if ((mask & (1 << i)) != 0) {
                        changes.get(i).forEach(entrant -> partial[entrant]++);
                    }
                }
                alternate = Math.max(alternate,
                    Arrays.stream(partial).max().orElseThrow() - Arrays.stream(partial).min().orElseThrow());
            }
            for (var changed : changes) {
                changed.forEach(entrant -> counts[entrant]++);
                var step = report.matches().get(matches++);
                equal(round + 1, step.round());
                equal(matches, step.matches());
                int min = matches * perMatch / size;
                int max = Math.ceilDiv(matches * perMatch, size);
                equal(min, step.idealMinimum());
                equal(max, step.idealMaximum());
                equal(List.of(min, max), List.of(targets.target(matches).minimum(), targets.target(matches).maximum()));
                var actual = step.actual();
                equal(Arrays.stream(counts).min().orElseThrow(), actual.minimum());
                equal(Arrays.stream(counts).max().orElseThrow(), actual.maximum());
                equal(Arrays.stream(counts).map(g -> Math.max(0, min - g) + Math.max(0, g - max)).sum(), actual.deviation());
                for (int i = 0; i < counts.length; i++) {
                    equal(counts[i], step.games().get(entrants.get(i)));
                }
                if (step.balanced() && min != max) {
                    equal((long) (matches * perMatch % size), Arrays.stream(counts).filter(g -> g == max).count());
                }
            }
            for (int i = 0; i < size; i++) {
                streaks[i] = playing.contains(i) ? Math.max(0, streaks[i]) + 1 : Math.min(0, streaks[i]) - 1;
                check(Math.abs(streaks[i]) <= 2, "independent play/rest streak");
            }
            equal(report.matches().get(matches - 1), report.roundEnds().get(round));
        }
        equal(alternate, report.worstSimultaneousDisparity());
        if (!request.fixed()) {
            independentRotatingCheck(plan, new HashSet<>());
        }
        return report;
    }

    private static void crossModes() {
        var live = session(StackingMode.FIFO, 8, 2);
        var match = live.startMatch(1);
        reject(() -> live.setStackingMode(StackingMode.ROTATING_PARTNERS));
        live.cancelMatch(1, match.id());
        live.setStackingMode(StackingMode.WIN_WIN_LOSE_LOSE);
        var ready = live.readyMatch(1).orElseThrow();
        live.completeMatch(1, ready.id(), Match.Team.B, null);
        var buffered = live.getPendingPlayers();
        equal(4, buffered.size());
        var untouched = live.snapshot().courts().getLast();
        live.setStackingMode(StackingMode.ROTATING_PARTNERS);
        equal(buffered, live.snapshot().waiting());
        equal(List.of(), live.getPendingPlayers());
        equal(untouched, live.snapshot().courts().getLast());
        reject(() -> live.startMatch(2));
        live.undo();
        equal(buffered, live.getPendingPlayers());
        invariant(live);

        var held = session(StackingMode.FIFO, 8, 2);
        var player = held.snapshot().courts().getFirst().slots().getFirst().orElseThrow();
        held.insertIntoQueue(held.snapshot().revision(), player.id(), new OpenPlaySession.CourtSlot(1, 0), 0);
        held.setStackingMode(StackingMode.ROTATING_PARTNERS);
        var ids = held.getPlayers().stream().map(Player::id).toList();
        var wrongCourt = found(request(ids, List.of(), 1, SchedulePlan.Length.MATCHES, 2, Map.of()), List.of());
        reject(() -> held.approveSchedule(held.snapshot().revision(), wrongCourt, false));
        var plan = found(new SchedulePlan.Request(ids, List.of(), List.of(2), SchedulePlan.Length.MATCHES, 2, Map.of()),
            List.of());
        held.approveSchedule(held.snapshot().revision(), plan, false);
        check(held.snapshot().courts().getFirst().autofillPaused(), "approval preserves hold");
        var readyPlayer = held.snapshot().courts().getLast().slots().getFirst().orElseThrow();
        var snapshot = held.snapshot();
        reject(() -> held.insertIntoQueue(snapshot.revision(), readyPlayer.id(), new OpenPlaySession.CourtSlot(2, 0), 0));
        equal(snapshot, held.snapshot());
        check(!held.removeCourt(2), "scheduled court reserved");
        held.addPlayer("Late arrival");
        held.fillAvailableCourts();
        check(held.fixtureOnCourt(1).isEmpty(), "held court stays idle");
        held.endScheduledPlay();
        held.setStackingMode(StackingMode.FIFO);
        held.fillAvailableCourts();
        check(held.snapshot().courts().getLast().status() == OpenPlaySession.Status.READY, "normal autofill resumes");
        invariant(held);
        System.out.println("PASS integration WWLL buffer, mode guards, held courts, locked movement, and return to live play");
    }

    private static void tournament() {
        for (int size : List.of(2, 3, 5, 8)) {
            for (boolean randomized : List.of(false, true)) {
                var session = session(StackingMode.TOURNAMENT, size * 2, 3);
                var teams = teams(session.getPlayers().stream().map(Player::id).toList());
                var manual = new ArrayList<>(TournamentBracket.openingSlots(teams));
                var first = manual.getFirst();
                manual.set(0, new TournamentBracket.Opening(first.bottom(), first.top()));
                var bracket = randomized ? TournamentBracket.random(teams, new Random(824))
                    : TournamentBracket.manual(teams, manual);
                equal(randomized ? TournamentBracket.random(teams, new Random(824)).openings() : manual, bracket.openings());
                var invalid = new ArrayList<>(manual);
                invalid.set(0, new TournamentBracket.Opening(teams.getFirst(), teams.getFirst()));
                reject(() -> TournamentBracket.manual(teams, invalid));
                reject(() -> TournamentBracket.manual(teams, List.of(new TournamentBracket.Opening(null, null))));
                int byes = Integer.highestOneBit(size - 1) * 2 - size;
                equal((long) byes, bracket.games(Map.of()).stream().filter(TournamentBracket.Game::bye).count());
                var startedFrom = session.snapshot();
                session.approveTournament(startedFrom.revision(), bracket);
                reject(() -> session.approveTournament(startedFrom.revision(), bracket));
                reject(() -> session.setStackingMode(StackingMode.FIFO));
                reject(() -> session.removePlayer(teams.getFirst().first()));
                equal(0, session.getMatchHistory().size());
                session.getPlayers().forEach(player -> equal(0, session.getGamesPlayed(player.id())));
                var added = session.addPlayer("Late arrival");
                var assigned = session.tournamentAssignableGames().getFirst();
                UUID previousAtThird = session.fixtureOnCourt(3).orElse(null);
                int origin = session.getCourts().stream().filter(court ->
                    session.fixtureOnCourt(court.number()).filter(assigned.id()::equals).isPresent())
                    .findFirst().orElseThrow().number();
                session.assignTournamentGame(session.snapshot().revision(), assigned.id(), 3);
                equal(assigned.id(), session.fixtureOnCourt(3).orElseThrow());
                if (previousAtThird != null && origin != 3) {
                    equal(previousAtThird, session.fixtureOnCourt(origin).orElseThrow());
                }
                var targetChampion = teams.getLast();
                var eliminated = new HashSet<DoublesTeam>();
                int maxPlaying = 0;
                while (session.tournamentProgress().orElseThrow().champion().isEmpty()) {
                    var games = session.tournamentProgress().orElseThrow().games();
                    var assignments = new ArrayList<Match>();
                    for (var court : session.getCourts()) {
                        var id = session.fixtureOnCourt(court.number());
                        if (id.isPresent()) {
                            var game = games.stream().filter(value -> id.get().equals(value.id())).findFirst().orElseThrow();
                            check(game.ready() && !eliminated.contains(game.top()) && !eliminated.contains(game.bottom()),
                                "ready participants remain eligible");
                            var match = session.startMatch(court.number());
                            equal(game.players(), match.players().stream().map(Player::id).toList());
                            assignments.add(match);
                        }
                    }
                    check(!assignments.isEmpty(), "tournament progressed without deadlock");
                    maxPlaying = Math.max(maxPlaying, assignments.size());
                    reject(session::endScheduledPlay);
                    for (var match : assignments.reversed()) {
                        var before = session.tournamentProgress().orElseThrow();
                        var courts = session.snapshot().courts();
                        var game = games.stream().filter(value -> session.fixtureOnCourt(match.courtNumber())
                            .filter(value.id()::equals).isPresent()).findFirst().orElseThrow();
                        Match.Team winner = game.top().equals(targetChampion) ? Match.Team.A : Match.Team.B;
                        DoublesTeam losingTeam = winner == Match.Team.A ? game.bottom() : game.top();
                        Match.Score score = winner == Match.Team.A ? new Match.Score(11, 5) : new Match.Score(5, 11);
                        session.completeMatch(match.courtNumber(), match.id(), winner, score);
                        reject(() -> session.completeMatch(match.courtNumber(), match.id(), winner, score));
                        if (session.tournamentProgress().orElseThrow().champion().isPresent()) {
                            check(session.undo(), "undo tournament final");
                            equal(before, session.tournamentProgress().orElseThrow());
                            equal(courts, session.snapshot().courts());
                            session.completeMatch(match.courtNumber(), match.id(), winner, null);
                        }
                        check(eliminated.add(losingTeam), "team eliminated exactly once");
                        invariant(session);
                    }
                }
                equal(targetChampion, session.tournamentProgress().orElseThrow().champion().orElseThrow());
                equal(size - 1, session.getMatchHistory().size());
                equal(size - 1, eliminated.size());
                equal(0, session.getGamesPlayed(added.id()));
                check(session.getCourts().stream().noneMatch(court -> session.fixtureOnCourt(court.number()).isPresent()),
                    "no casual fixture after final");
                session.setStackingMode(StackingMode.FIFO);
                session.fillAvailableCourts();
                invariant(session);
                System.out.println("M8 " + (randomized ? "seeded random" : "manual") + " " + size + " teams: "
                    + byes + " byes, " + (size - 1) + " results, peak " + maxPlaying + " simultaneous courts");
            }
        }
        System.out.println("PASS M8 manual/random brackets, byes, assignment, advancement, elimination, champion and exact Undo");
    }

    private static void fixed() {
        var four = teams(players(8));
        var odd = teams(players(10));
        var six = teams(players(12));
        reject(() -> request(List.of(), List.of(four.getFirst(), four.getFirst()), 2,
            SchedulePlan.Length.MATCHES, 2, Map.of()));
        for (var request : List.of(
            request(List.of(), four, 2, SchedulePlan.Length.MATCHES, 6, Map.of()),
            request(List.of(), four, 2, SchedulePlan.Length.MATCHES, 12, Map.of()),
            request(List.of(), odd, 2, SchedulePlan.Length.MATCHES, 10, Map.of()),
            request(List.of(), six, 2, SchedulePlan.Length.MATCHES, 10, Map.of()),
            request(List.of(), six, 2, SchedulePlan.Length.MATCHES, 15, Map.of()))) {
            var plan = found(request, List.of());
            var seen = new HashSet<Set<DoublesTeam>>();
            var streaks = new java.util.HashMap<DoublesTeam, Integer>();
            int cycle = 1;
            for (var round : plan.rounds()) {
                var playing = new HashSet<DoublesTeam>();
                for (var fixture : round.fixtures()) {
                    equal(cycle, fixture.cycle());
                    check(request.teams().containsAll(List.of(fixture.top(), fixture.bottom())), "team identity changes");
                    check(playing.add(fixture.top()) && playing.add(fixture.bottom()), "double booked team");
                    check(seen.add(Set.of(fixture.top(), fixture.bottom())), "early rematch");
                    if (seen.size() == request.teams().size() * (request.teams().size() - 1) / 2) {
                        seen.clear();
                        cycle++;
                    }
                }
                for (DoublesTeam team : request.teams()) {
                    int previous = streaks.getOrDefault(team, 0);
                    int streak = playing.contains(team) ? Math.max(0, previous) + 1 : Math.min(0, previous) - 1;
                    check(Math.abs(streak) <= 2, "team round streak");
                    streaks.put(team, streak);
                }
            }
            var report = ScheduleRules.validate(plan, List.of());
            System.out.println("M7 " + request.teams().size() + " teams, " + plan.matches() + " matches, "
                + plan.rounds().size() + " rounds, max play/rest " + report.maxPlay() + "/" + report.maxRest()
                + ", checkpoint distributions " + report.checkpoints().stream()
                .map(check -> check.games().values().toString()).toList());
        }
        equal(ScheduleSearch.Status.INFEASIBLE, generate(request(List.of(), four.subList(0, 2), 1,
            SchedulePlan.Length.MATCHES, 3, Map.of()), List.of()).status());
        for (int count : List.of(10, 15)) {
            equal(ScheduleSearch.Status.INFEASIBLE, generate(request(List.of(), six, 1,
                SchedulePlan.Length.MATCHES, count, Map.of()), List.of()).status());
        }
        var session = session(StackingMode.ROUND_ROBIN, 8, 2);
        var stable = teams(session.getPlayers().stream().map(Player::id).toList());
        var plan = found(request(List.of(), stable, 2, SchedulePlan.Length.MATCHES, 6, Map.of()), List.of());
        session.approveSchedule(session.snapshot().revision(), plan, false);
        while (session.scheduleProgress().orElseThrow().currentRound() == 0) {
            var court = session.getCourts().stream().filter(value -> session.fixtureOnCourt(value.number()).isPresent())
                .findFirst().orElseThrow();
            var match = session.startMatch(court.number());
            session.completeMatch(court.number(), match.id(), Match.Team.B, null);
        }
        var newcomers = session.addPlayers(List.of("New first", "New second"));
        var progress = session.scheduleProgress().orElseThrow();
        var prefix = session.scheduleHistoryForReplan();
        var revisedTeams = new ArrayList<>(stable.subList(0, 3));
        revisedTeams.add(new DoublesTeam(newcomers.getFirst().id(), newcomers.getLast().id()));
        var differentLength = found(request(List.of(), revisedTeams, 2, SchedulePlan.Length.MATCHES, 3, Map.of()), prefix);
        var firstPlanned = differentLength.rounds().getFirst().fixtures().getFirst();
        var fairness = ScheduleRules.validate(differentLength, prefix).matches().getFirst();
        equal(prefix.getFirst().round().fixtures().size() + 1, fairness.matches());
        for (var team : revisedTeams) {
            long count = prefix.getFirst().round().fixtures().stream()
                .filter(fixture -> fixture.top().equals(team) || fixture.bottom().equals(team)).count();
            if (firstPlanned.top().equals(team) || firstPlanned.bottom().equals(team)) {
                count++;
            }
            equal((int) count, fairness.games().get(team.players()));
        }
        var completed = prefix.getFirst().round().fixtures().stream()
            .map(pair -> Set.of(pair.top(), pair.bottom())).toList();
        for (var round : differentLength.rounds()) {
            for (var match : round.fixtures()) {
                check(!completed.contains(Set.of(match.top(), match.bottom())), "replan rematches before cycle ends");
            }
        }
        session.approveSchedule(session.snapshot().revision(), differentLength, true);
        check(session.undo(), "undo fixed replan");
        equal(progress, session.scheduleProgress().orElseThrow());
        finishSchedule(session);
        equal(6, session.getMatchHistory().size());
        System.out.println("PASS M7 fixed teams, complete cycles, odd byes, capacity, replan, Undo and runtime");
    }

    private static List<DoublesTeam> teams(List<UUID> roster) {
        return IntStream.range(0, roster.size() / 2)
            .mapToObj(index -> new DoublesTeam(roster.get(2 * index), roster.get(2 * index + 1))).toList();
    }

    private static void rotating() {
        for (int matches : List.of(5, 10, 15, 20)) {
            var request = request(players(10), List.of(), 1, SchedulePlan.Length.MATCHES, matches,
                Map.of(5, new SchedulePlan.Target(2, 2)));
            var plan = found(request, List.of());
            var report = ScheduleRules.validate(plan, List.of());
            independentRotatingCheck(plan, new HashSet<>());
            report.checkpoints().forEach(checkpoint -> check(checkpoint.games().values().stream().allMatch(
                games -> games == checkpoint.matches() * 4 / 10), "10-player example evenly distributed"));
            System.out.println("M5 10 players, " + matches + " matches: checkpoint distributions "
                + report.checkpoints().stream().map(checkpoint -> checkpoint.games().values().toString()).toList()
                + "; max play/rest " + report.maxPlay() + "/" + report.maxRest());
        }
        for (int count : List.of(6, 8, 12, 16)) {
            var plan = found(request(players(count), List.of(), 2, SchedulePlan.Length.ROUNDS, 5, Map.of()), List.of());
            independentRotatingCheck(plan, new HashSet<>());
            System.out.println("M5 " + count + " players, " + plan.rounds().size() + " rounds, "
                + plan.matches() + " matches, 2 courts offered");
        }
        var impossible = request(players(4), List.of(), 1, SchedulePlan.Length.ROUNDS, 3, Map.of());
        equal(ScheduleSearch.Status.INFEASIBLE, generate(impossible, List.of()).status());
        var limited = request(players(10), List.of(), 1, SchedulePlan.Length.MATCHES, 15, Map.of());
        equal(ScheduleSearch.Status.EXHAUSTED, ScheduleSearch.generate(limited, List.of(),
            new ScheduleSearch.Limits(1, Duration.ofSeconds(1), () -> false)).status());
        int[] visited = {0};
        equal(ScheduleSearch.Status.CANCELLED, ScheduleSearch.generate(limited, List.of(),
            new ScheduleSearch.Limits(1000, Duration.ofSeconds(1), () -> ++visited[0] > 5)).status());

        var session = session(StackingMode.ROTATING_PARTNERS, 10, 2);
        var initial = request(session.getPlayers().stream().map(Player::id).toList(), List.of(), 2,
            SchedulePlan.Length.MATCHES, 5, Map.of());
        var plan = found(initial, List.of());
        equal(2, plan.rounds().getFirst().fixtures().size());
        var invalidRounds = new ArrayList<>(plan.rounds());
        var repeated = plan.rounds().getFirst().fixtures().getFirst();
        invalidRounds.set(0, new SchedulePlan.Round(List.of(repeated, repeated)));
        var bad = new SchedulePlan(initial, invalidRounds);
        reject(() -> session.approveSchedule(session.snapshot().revision(), bad, false));
        session.approveSchedule(session.snapshot().revision(), plan, false);
        check(session.fixtureOnCourt(1).isPresent() && session.fixtureOnCourt(2).isPresent(), "two courts dispatched");
        reject(() -> session.setStackingMode(StackingMode.FIFO));
        var first = session.startMatch(1);
        var second = session.startMatch(2);
        session.completeMatch(2, second.id(), Match.Team.B, null);
        var partial = session.scheduleProgress().orElseThrow();
        equal(0, partial.currentRound());
        var fairness = new ScheduleFairness(initial, partial.played());
        var firstRound = plan.rounds().getFirst();
        equal(Set.of(firstRound.fixtures().getLast().id()), partial.results().keySet());
        equal(new ScheduleFairness.Participation(0, 1, 0),
            fairness.completedParticipation(firstRound, partial.results().keySet()));
        equal(first, session.snapshot().courts().getFirst().activeMatch().orElseThrow());
        reject(session::scheduleHistoryForReplan);
        session.completeMatch(1, first.id(), Match.Team.A, new Match.Score(11, 5));
        equal(1, session.scheduleProgress().orElseThrow().currentRound());
        var before = session.scheduleProgress().orElseThrow();
        var sameRoster = new ScheduleFairness(initial, before.played());
        equal(2, sameRoster.playedMatches());
        equal(3, sameRoster.firstEqualityMatch());
        UUID removed = firstRound.fixtures().getFirst().top().first();
        reject(() -> session.removePlayer(removed));
        var arrival = session.addPlayer("Late arrival");
        var nextRoster = new ArrayList<>(initial.roster());
        nextRoster.remove(removed);
        nextRoster.add(arrival.id());
        var completed = session.scheduleHistoryForReplan();
        var remaining = found(request(nextRoster, List.of(), 2, SchedulePlan.Length.MATCHES, 3, Map.of()), completed);
        var changedRoster = new ScheduleFairness(remaining.request(), completed);
        equal(2, changedRoster.playedMatches());
        equal(0, changedRoster.firstEqualityMatch());
        var firstReplanned = ScheduleRules.validate(remaining, completed).matches().getFirst();
        equal(3, firstReplanned.matches());
        equal(11, firstReplanned.games().values().stream().mapToInt(Integer::intValue).sum());
        equal(remaining.rounds().getFirst().fixtures().getFirst().players().contains(arrival.id()) ? 1 : 0,
            firstReplanned.games().get(List.of(arrival.id())));
        var earlierPairs = new HashSet<DoublesTeam>();
        completed.forEach(played -> played.round().fixtures().forEach(fixture -> {
            earlierPairs.add(fixture.top());
            earlierPairs.add(fixture.bottom());
        }));
        independentRotatingCheck(remaining, earlierPairs);
        long revision = session.snapshot().revision();
        session.approveSchedule(revision, remaining, true);
        reject(() -> session.approveSchedule(revision, remaining, true));
        equal(2, session.getMatchHistory().size());
        check(session.undo(), "undo the replan");
        equal(before, session.scheduleProgress().orElseThrow());
        session.approveSchedule(session.snapshot().revision(), remaining, true);
        session.removePlayer(removed);
        finishSchedule(session);
        equal(5, session.getMatchHistory().size());
        equal(10, session.snapshot().waiting().size());
        invariant(session);
        System.out.println("PASS M5 feasibility, cancellation, budgets, round barrier, scored completion, replan and Undo");
    }

    private static void independentRotatingCheck(SchedulePlan plan, Set<DoublesTeam> used) {
        var last = new java.util.HashMap<UUID, Integer>();
        for (var round : plan.rounds()) {
            var playing = new HashSet<UUID>();
            var courts = new HashSet<Integer>();
            for (var fixture : round.fixtures()) {
                check(courts.add(fixture.court()), "court double booked");
                check(used.add(fixture.top()) && used.add(fixture.bottom()), "repeated partner");
                fixture.players().forEach(id -> check(playing.add(id), "player double booked"));
            }
            for (var id : plan.request().roster()) {
                int previous = last.getOrDefault(id, 0);
                int streak = playing.contains(id) ? Math.max(0, previous) + 1 : Math.min(0, previous) - 1;
                check(Math.abs(streak) <= 2, "play or rest streak");
                last.put(id, streak);
            }
        }
    }

    private static void finishSchedule(OpenPlaySession session) {
        while (!session.scheduleProgress().orElseThrow().finished()) {
            var courts = session.getCourts().stream().filter(court -> session.fixtureOnCourt(court.number()).isPresent())
                .toList();
            check(!courts.isEmpty(), "at least one runnable fixture");
            for (var court : courts.reversed()) {
                var match = session.startMatch(court.number());
                session.completeMatch(court.number(), match.id(), Match.Team.A, null);
                reject(() -> session.completeMatch(court.number(), match.id(), Match.Team.A, null));
                invariant(session);
            }
        }
    }

    private static OpenPlaySession session(StackingMode mode, int players, int courts) {
        var session = new OpenPlaySession();
        session.setStackingMode(mode);
        IntStream.range(0, courts).forEach(index -> session.addCourt());
        IntStream.rangeClosed(1, players).forEach(index -> session.addPlayer("Player " + index));
        return session;
    }

    private static List<UUID> players(int count) {
        return IntStream.rangeClosed(1, count).mapToObj(index -> new UUID(0, index)).toList();
    }

    private static SchedulePlan.Request request(List<UUID> players, List<DoublesTeam> teams, int courts,
                                                SchedulePlan.Length length, int count,
                                                Map<Integer, SchedulePlan.Target> targets) {
        return new SchedulePlan.Request(players, teams, IntStream.rangeClosed(1, courts).boxed().toList(),
            length, count, targets);
    }

    private static SchedulePlan found(SchedulePlan.Request request, List<SchedulePlan.PlayedRound> completed) {
        var result = generate(request, completed);
        check(result.status() == ScheduleSearch.Status.FOUND, request + " yielded " + result);
        return result.plan();
    }

    private static ScheduleSearch.Result generate(SchedulePlan.Request request, List<SchedulePlan.PlayedRound> completed) {
        return ScheduleSearch.generate(request, completed, ScheduleSearch.Limits.interactive(() -> false));
    }

    private static void invariant(OpenPlaySession session) {
        var present = new HashSet<UUID>();
        session.snapshot().waiting().forEach(player -> check(present.add(player.id()), "duplicate waiting"));
        session.getPendingPlayers().forEach(player -> check(present.add(player.id()), "duplicate pending"));
        session.snapshot().courts().forEach(court -> court.slots()
            .forEach(slot -> slot.ifPresent(player -> check(present.add(player.id()), "duplicate assigned"))));
        equal(Set.copyOf(session.getPlayers().stream().map(Player::id).toList()), present);
    }

    private static void reject(Runnable action) {
        try {
            action.run();
        } catch (IllegalArgumentException expected) {
            return;
        }
        throw new AssertionError("Expected rejection");
    }

    private static void equal(Object expected, Object actual) {
        check(expected.equals(actual), "Expected " + expected + ", got " + actual);
    }

    private static void check(boolean passed, String description) {
        if (!passed) {
            throw new AssertionError(description);
        }
    }
}
