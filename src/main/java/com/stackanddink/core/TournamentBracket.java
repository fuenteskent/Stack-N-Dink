package com.stackanddink.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.random.RandomGenerator;
import java.util.stream.IntStream;

/** A locked single-elimination draw. Future slots resolve from earlier results. */
public final class TournamentBracket {
    public record Opening(DoublesTeam top, DoublesTeam bottom) {}

    public record Game(UUID id, int round, int position, DoublesTeam top, DoublesTeam bottom,
                       DoublesTeam winner, DoublesTeam loser, boolean bye) {
        public boolean ready() {
            return top != null && bottom != null && winner == null;
        }

        public List<UUID> players() {
            var lineup = new ArrayList<>(top.players());
            lineup.addAll(bottom.players());
            return List.copyOf(lineup);
        }
    }

    private final List<DoublesTeam> teams;
    private final List<Opening> openings;
    private final List<UUID> fixtureIds;

    private TournamentBracket(List<DoublesTeam> teams, List<Opening> openings) {
        this.teams = DoublesTeam.validateTeams(teams);
        this.openings = List.copyOf(openings);
        int size = bracketSize(teams.size());
        if (openings.size() != size / 2) {
            throw new IllegalArgumentException("Use every opening slot in the bracket.");
        }
        var seen = new HashSet<DoublesTeam>();
        for (Opening opening : openings) {
            if (opening.top() == null && opening.bottom() == null) {
                throw new IllegalArgumentException("Two byes cannot face each other.");
            }
            if ((opening.top() != null && !seen.add(opening.top()))
                || (opening.bottom() != null && !seen.add(opening.bottom()))) {
                throw new IllegalArgumentException("Each team must appear in exactly one opening slot.");
            }
        }
        if (!seen.equals(new HashSet<>(teams))) {
            throw new IllegalArgumentException("Use each selected team once in the opening round.");
        }
        fixtureIds = IntStream.range(1, size).mapToObj(index -> UUID.randomUUID()).toList();
    }

    public static TournamentBracket manual(List<DoublesTeam> teams, List<Opening> openings) {
        return new TournamentBracket(teams, openings);
    }

    public static TournamentBracket random(List<DoublesTeam> teams, RandomGenerator random) {
        var shuffled = new ArrayList<>(DoublesTeam.validateTeams(teams));
        Collections.shuffle(shuffled, random);
        var draw = new ArrayList<>(openingSlots(shuffled));
        Collections.shuffle(draw, random);
        return manual(teams, draw);
    }

    public static List<Opening> openingSlots(List<DoublesTeam> teams) {
        var checked = DoublesTeam.validateTeams(teams);
        int byes = bracketSize(checked.size()) - checked.size();
        var draw = new ArrayList<Opening>();
        for (int index = 0; index < checked.size();) {
            DoublesTeam top = checked.get(index++);
            draw.add(new Opening(top, draw.size() < byes ? null : checked.get(index++)));
        }
        return List.copyOf(draw);
    }

    private static int bracketSize(int teams) {
        return Math.multiplyExact(Integer.highestOneBit(teams - 1), 2);
    }

    public List<DoublesTeam> teams() {
        return teams;
    }

    public List<Opening> openings() {
        return openings;
    }

    /** Returns each round in bracket order, with the final last. */
    public List<Game> games(Map<UUID, Match.Result> results) {
        int width = openings.size();
        var all = new ArrayList<Game>();
        var previous = new ArrayList<Game>();
        for (int round = 1; width >= 1; round++, width /= 2) {
            var current = new ArrayList<Game>();
            for (int index = 0; index < width; index++) {
                DoublesTeam top = round == 1 ? openings.get(index).top() : previous.get(2 * index).winner();
                DoublesTeam bottom = round == 1 ? openings.get(index).bottom() : previous.get(2 * index + 1).winner();
                boolean bye = round == 1 && (top == null || bottom == null);
                UUID id = fixtureIds.get(width + index - 1);
                Match.Result result = results.get(id);
                DoublesTeam winner = null;
                DoublesTeam loser = null;
                if (bye) {
                    winner = top == null ? bottom : top;
                } else if (result != null) {
                    var winningPlayers = result.match().team(result.winner());
                    winner = new DoublesTeam(winningPlayers.get(0).id(), winningPlayers.get(1).id());
                    if (!winner.equals(top) && !winner.equals(bottom)) {
                        throw new IllegalArgumentException("The winning team is not part of this fixture.");
                    }
                    loser = winner.equals(top) ? bottom : top;
                }
                current.add(new Game(id, round, index + 1, top, bottom, winner, loser, bye));
            }
            all.addAll(current);
            previous = current;
        }
        return List.copyOf(all);
    }
}
