package io.github.pako25.towerWars.infrastructure.persistence;

/** Immutable leaderboard row: a stored player name and its counter value. */
public record LeaderboardEntry(String name, int value) {
    public LeaderboardEntry {
        name = name == null ? "" : name;
    }
}
