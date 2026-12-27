package io.github.pako25.towerWars.api;

/**
 * Why a match stopped, as reported by {@code TowerWarsGameEndEvent}.
 *
 * <p>{@link #LAST_LANE_STANDING}, {@link #TIMEOUT} and {@link #FORFEIT} are
 * genuine gameplay results; the remaining reasons are unranked teardowns
 * (server shutdown, admin abort, failed start, internal error).</p>
 */
public enum MatchEndReason {
    /** The last remaining lane won. */
    LAST_LANE_STANDING,
    /** The configured maximum match duration was reached. */
    TIMEOUT,
    /** The match was forfeited. */
    FORFEIT,
    /** The plugin was disabled and cancelled every running match. */
    SERVER_SHUTDOWN,
    /** An administrator aborted the match. */
    ADMIN_ABORT,
    /** The match could not be started; no game-start event was fired for it. */
    START_FAILED,
    /** The match was torn down after an unexpected internal error. */
    INTERNAL_ERROR
}
