package io.github.pako25.towerWars.api;

/**
 * Public game mode identifier.
 *
 * <p>Kept separate from the internal {@code TeamMode} enum so internal package
 * or enum refactors never break external plugins.</p>
 */
public enum GameMode {
    /** One player per lane. */
    SOLO("solo"),
    /** A fixed number of players share one lane/team. */
    TEAM("team");

    private final String key;

    GameMode(String key) {
        this.key = key;
    }

    /** Lower-case identifier used in commands and configuration. */
    public String key() {
        return key;
    }
}
