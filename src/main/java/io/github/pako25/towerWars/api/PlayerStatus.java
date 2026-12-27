package io.github.pako25.towerWars.api;

/**
 * The single session state a player currently owns, as seen through the public
 * API. Mirrors the internal session state machine one-to-one.
 */
public enum PlayerStatus {
    /** No queue, preparation lobby, match, spectator session or editor ownership. */
    IDLE,
    /** Waiting in a lobby queue for an arena. */
    QUEUED,
    /** Inside the pre-match preparation lobby (team and skill selection). */
    PREPARING,
    /** Actively participating in a running match. */
    PLAYING,
    /** Eliminated from a still-running match and watching as a spectator. */
    SPECTATING,
    /** Active match participant currently offline inside the reconnect grace window. */
    RECONNECT_GRACE,
    /** Editing an arena draft. */
    EDITING;

    /** True for every state other than {@link #IDLE}. */
    public boolean isActive() {
        return this != IDLE;
    }
}
