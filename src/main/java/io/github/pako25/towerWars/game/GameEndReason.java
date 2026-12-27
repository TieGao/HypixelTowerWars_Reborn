package io.github.pako25.towerWars.game;

/**
 * Why a match stopped.
 *
 * <p>Only genuine gameplay results ({@link #LAST_LANE_STANDING},
 * {@link #TIMEOUT}, {@link #FORFEIT}) may change win/loss statistics. Server
 * shutdowns, admin aborts, failed starts and internal errors are unranked:
 * every player is released, but no result is written to the database and no
 * victory/defeat title is shown.</p>
 *
 * <p>A multi-round match that completes its configured rounds (or ends because
 * no lane is left) also reports {@link #LAST_LANE_STANDING}, because its final
 * round is decided the same way; the champion is carried separately in the
 * match result's winner lane/player ids.</p>
 */
public enum GameEndReason {
    LAST_LANE_STANDING(true, true),
    TIMEOUT(true, true),
    FORFEIT(true, true),
    SERVER_SHUTDOWN(false, false),
    ADMIN_ABORT(false, false),
    START_FAILED(false, false),
    INTERNAL_ERROR(false, false);

    private final boolean ranked;
    private final boolean announce;

    GameEndReason(boolean ranked, boolean announce) {
        this.ranked = ranked;
        this.announce = announce;
    }

    /** True when this reason should be persisted as a win/loss result. */
    public boolean countsForStats() {
        return ranked;
    }

    /** True when the result may show a win/loss title and sound. */
    public boolean showsResult() {
        return announce;
    }
}
