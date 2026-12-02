package com.stackanddink.core;

import java.util.List;
import java.util.UUID;

/** Stable identity of an unordered pair of players. */
public record DoublesTeam(UUID first, UUID second) {
    public DoublesTeam {
        if (first == null || second == null || first.equals(second)) {
            throw new IllegalArgumentException("A team needs two distinct players.");
        }
        if (first.compareTo(second) > 0) {
            UUID previous = first;
            first = second;
            second = previous;
        }
    }

    public List<UUID> players() {
        return List.of(first, second);
    }

    public static List<DoublesTeam> validateTeams(List<DoublesTeam> teams) {
        var copy = List.copyOf(teams);
        if (copy.size() < 2 || copy.stream().flatMap(team -> team.players().stream()).distinct().count() != 2L * copy.size()) {
            throw new IllegalArgumentException("Select at least two teams with no overlapping players.");
        }
        return copy;
    }
}
