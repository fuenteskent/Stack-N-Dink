package com.stackanddink.core;

import com.stackanddink.core.model.Player;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** `mode` records the scheduling policy for this match. */
public record Match(UUID id, int courtNumber, List<Player> players, StackingMode mode, Instant startedAt) {
    public Match(UUID id, int courtNumber, List<Player> players, StackingMode mode) {
        this(id, courtNumber, players, mode, Instant.now());
    }

    public Match {
        players = List.copyOf(players);
    }

    public List<Player> team(Team team) {
        return team == Team.A ? players.subList(0, 2) : players.subList(2, 4);
    }

    public enum Team {
        A, B;

        public Team opponent() {
            return this == A ? B : A;
        }
    }

    public record Score(int teamA, int teamB) {}

    public record Result(Match match, Team winner, Instant completedAt, Optional<Score> score) {}
}
