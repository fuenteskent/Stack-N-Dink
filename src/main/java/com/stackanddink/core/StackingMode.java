package com.stackanddink.core;

/** Scheduling modes shown in the organizer's picker. */
public enum StackingMode {
    WIN_WIN_LOSE_LOSE("Win-Win-Lose-Lose"),
    FIFO("FIFO"),
    WINNER_STAYS("Winner Stays"),
    ROTATING_PARTNERS("Rotating Partners"),
    SKILL_BASED("Skill-Based Matchmaking"),
    ROUND_ROBIN("Fixed Partners / Round Robin"),
    TOURNAMENT("Tournament");

    private final String label;

    StackingMode(String label) {
        this.label = label;
    }

    public boolean isLive() {
        return this == FIFO || this == WIN_WIN_LOSE_LOSE || this == WINNER_STAYS || this == SKILL_BASED;
    }

    public boolean isScheduled() {
        return isRoundSchedule() || this == TOURNAMENT;
    }

    public boolean isRoundSchedule() {
        return this == ROTATING_PARTNERS || this == ROUND_ROBIN;
    }

    public boolean isAvailable() {
        return isLive() || isScheduled();
    }

    @Override
    public String toString() {
        return isAvailable() ? label : label + " (Coming Soon)";
    }
}
