package io.github.pako25.towerWars.GameManagment;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GameEndReasonTest {

    @Test
    void gameplayResultsAreRanked() {
        assertTrue(GameEndReason.LAST_LANE_STANDING.countsForStats());
        assertTrue(GameEndReason.TIMEOUT.countsForStats());
        assertTrue(GameEndReason.FORFEIT.countsForStats());
    }

    @Test
    void administrativeAndFailureEndingsNeverCountAsWinOrLoss() {
        assertFalse(GameEndReason.SERVER_SHUTDOWN.countsForStats());
        assertFalse(GameEndReason.ADMIN_ABORT.countsForStats());
        assertFalse(GameEndReason.START_FAILED.countsForStats());
        assertFalse(GameEndReason.INTERNAL_ERROR.countsForStats());
    }

    @Test
    void unrankedEndingsDoNotAnnounceAResult() {
        assertFalse(GameEndReason.SERVER_SHUTDOWN.showsResult());
        assertFalse(GameEndReason.ADMIN_ABORT.showsResult());
        assertFalse(GameEndReason.START_FAILED.showsResult());
        assertFalse(GameEndReason.INTERNAL_ERROR.showsResult());
        assertTrue(GameEndReason.LAST_LANE_STANDING.showsResult());
    }
}
