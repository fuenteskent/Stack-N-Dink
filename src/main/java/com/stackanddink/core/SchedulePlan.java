package com.stackanddink.core;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** An immutable proposal. The session independently verifies it at approval. */
public record SchedulePlan(Request request, List<Round> rounds) {
    public SchedulePlan {
        rounds = List.copyOf(rounds);
    }

    public enum Length { MATCHES, ROUNDS }

    public record Target(int minimum, int maximum) {
        public Target {
            if (minimum < 0 || maximum < minimum) {
                throw new IllegalArgumentException("Checkpoint minimum and maximum must be nonnegative and ordered.");
            }
        }
    }

    public record Request(List<UUID> players, List<DoublesTeam> teams, List<Integer> courts,
                          Length length, int count, Map<Integer, Target> targets) {
        public Request(List<UUID> players, List<DoublesTeam> teams, List<Integer> courts, Length length, int count) {
            this(players, teams, courts, length, count, Map.of());
        }

        public Request {
            players = List.copyOf(players);
            teams = List.copyOf(teams);
            courts = List.copyOf(courts);
            targets = Map.copyOf(targets);
            if (teams.isEmpty()) {
                if (players.size() < 4 || new HashSet<>(players).size() != players.size()) {
                    throw new IllegalArgumentException("Select at least four distinct players.");
                }
            } else {
                DoublesTeam.validateTeams(teams);
                if (!players.isEmpty()) {
                    throw new IllegalArgumentException("Select teams for fixed play.");
                }
            }
            if (length == null || count < 1 || courts.isEmpty() || courts.stream().anyMatch(court -> court < 1)
                || new HashSet<>(courts).size() != courts.size()) {
                throw new IllegalArgumentException("Choose distinct courts and a positive schedule length.");
            }
            if (targets.keySet().stream().anyMatch(round -> round < 1 || round > count)) {
                throw new IllegalArgumentException("Choose checkpoint rounds within the requested schedule.");
            }
        }

        public boolean fixed() {
            return !teams.isEmpty();
        }

        public List<List<UUID>> entrants() {
            return fixed() ? teams.stream().map(DoublesTeam::players).toList()
                : players.stream().map(List::of).toList();
        }

        public List<UUID> roster() {
            return fixed() ? teams.stream().flatMap(team -> team.players().stream()).toList() : players;
        }
    }

    public record Fixture(UUID id, int court, DoublesTeam top, DoublesTeam bottom, int cycle) {
        public Fixture {
            if (id == null || top == null || bottom == null || court < 1 || cycle < 0) {
                throw new IllegalArgumentException("A fixture needs an ID, court and two complete sides.");
            }
        }

        public List<UUID> players() {
            var lineup = new ArrayList<>(top.players());
            lineup.addAll(bottom.players());
            return List.copyOf(lineup);
        }
    }

    public record Round(List<Fixture> fixtures) {
        public Round {
            fixtures = List.copyOf(fixtures);
        }
    }

    public record PlayedRound(Round round, Request request) {}

    public int matches() {
        return rounds.stream().mapToInt(round -> round.fixtures().size()).sum();
    }
}
