package com.stackanddink.core;

/** Future scheduling modes. The selection is informational during Milestone 1. */
public enum StackingMode {
    WIN_WIN_LOSE_LOSE("Win-Win-Lose-Lose"),
    FIFO("FIFO"),
    WINNER_STAYS("Winner Stays"),
    ROTATING_PARTNERS("Rotating Partners"),
    SKILL_BASED("Skill-Based Matchmaking"),
    ROUND_ROBIN("Round Robin"),
    TOURNAMENT("Tournament");

    private final String label;

    StackingMode(String label) {
        this.label = label;
    }

    @Override
    public String toString() {
        return label + " (Coming Soon)";
    }
}
