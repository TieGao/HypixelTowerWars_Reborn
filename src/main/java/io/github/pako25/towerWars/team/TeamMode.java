package io.github.pako25.towerWars.team;

import java.util.Locale;

/**
 * Lobby/game mode: solo (one player per lane) or team (a fixed number of
 * players per lane, original: 2 players x 6 teams).
 *
 * <p>Pure Java on purpose (no Bukkit imports) so the queue and pairing rules
 * can be unit tested without a server.</p>
 */
public enum TeamMode {
    SOLO("solo"),
    TEAM("team");

    private final String key;

    TeamMode(String key) {
        this.key = key;
    }

    /** Lower-case identifier used in commands, settings and queue keys. */
    public String key() {
        return key;
    }

    /**
     * Parses a user/config supplied mode name, case-insensitively.
     *
     * @return the matching mode, or {@code null} when the input is not a known mode
     */
    public static TeamMode parse(String value) {
        if (value == null) return null;
        String normalized = value.trim().toLowerCase(Locale.ROOT);
        for (TeamMode mode : values()) {
            if (mode.key.equals(normalized)) return mode;
        }
        return null;
    }

    /**
     * Reads {@code teams.default_mode}. Unknown or blank values fall back to
     * {@link #SOLO}, which is also the pre-team-mode behaviour.
     */
    public static TeamMode fromConfig(String value) {
        TeamMode parsed = parse(value);
        return parsed == null ? SOLO : parsed;
    }
}
