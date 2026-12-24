package io.github.pako25.towerWars.domain.session;

/**
 * The single state of a player's Tower Wars session.
 *
 * <p>Exactly one of these values is active for a {@code TWPlayer} at any time,
 * replacing the six independent booleans that used to allow impossible
 * combinations such as {@code inGame && inLobby}. All writes go through
 * {@link SessionTransitionRules} and the scope ({@link SessionScope}) is
 * updated in the same atomic step.</p>
 */
public enum SessionState {
    /** No queue, match, spectator or editor ownership. */
    IDLE,
    /** Waiting in the arena lobby queue. */
    QUEUED,
    /** In the pre-match team/skill preparation lobby. */
    PREPARING,
    /** Actively participating in a running match. */
    PLAYING,
    /** Eliminated from a still-running match, watching as a spectator. */
    SPECTATING,
    /** Active match participant currently offline inside the reconnect grace. */
    RECONNECT_GRACE,
    /** Editing an arena draft. */
    EDITING;

    public boolean isIdle() {
        return this == IDLE;
    }

    /** True when any Tower Wars session owns this player. */
    public boolean isActive() {
        return this != IDLE;
    }

    /** True for states that hold a slot in a live match. */
    public boolean isMatchBound() {
        return this == PLAYING || this == SPECTATING || this == RECONNECT_GRACE;
    }
}
