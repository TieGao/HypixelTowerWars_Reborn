package io.github.pako25.towerWars.infrastructure.persistence;

import java.util.Locale;

/** The six existing Tower Wars leaderboards and their SQLite column names. */
public enum LeaderboardKind {
    GAMES_WON("games_won"),
    GAMES_LOST("games_lost"),
    MOB_KILLS("mob_kills"),
    TOWERS_PLACED("towers_placed"),
    GOLD_SPENT("gold_spent"),
    MOBS_SENT("mobs_sent");

    private final String column;

    LeaderboardKind(String column) {
        this.column = column;
    }

    /** Column of {@code player_stats} ranked by this leaderboard. */
    public String column() {
        return column;
    }

    /** Resolves a {@code player_stats} column name, or returns null if unknown. */
    public static LeaderboardKind fromColumn(String column) {
        if (column == null) return null;
        String normalized = column.toLowerCase(Locale.ROOT);
        for (LeaderboardKind kind : values()) {
            if (kind.column.equals(normalized)) return kind;
        }
        return null;
    }
}
