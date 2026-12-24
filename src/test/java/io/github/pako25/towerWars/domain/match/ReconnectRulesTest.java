package io.github.pako25.towerWars.domain.match;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pure-Java tests for the mid-match reconnect grace window (server-tick clock).
 */
class ReconnectRulesTest {

    @Test
    void defaultGraceIsFiveMinutes() {
        assertEquals(300, ReconnectRules.DEFAULT_GRACE_SECONDS);
        assertTrue(ReconnectRules.isEnabled(300));
    }

    @Test
    void zeroOrNegativeGraceDisablesTheFeature() {
        assertFalse(ReconnectRules.isEnabled(0));
        assertFalse(ReconnectRules.isEnabled(-10));
        assertEquals(0, ReconnectRules.effectiveGraceSeconds(-10));
        assertEquals(0L, ReconnectRules.graceTicks(0));
        assertEquals(0L, ReconnectRules.graceTicks(-10));
    }

    @Test
    void graceSecondsConvertToServerTicks() {
        assertEquals(6000L, ReconnectRules.graceTicks(300));
        assertEquals(2400L, ReconnectRules.graceTicks(120));
        assertEquals(20L, ReconnectRules.graceTicks(1));
    }

    @Test
    void restoreOnlyInsideWindowWhileStillParticipating() {
        long expires = 1_000_000L;
        assertTrue(ReconnectRules.canRestore(true, true, 999_999L, expires));
        // Exactly at the expiry instant the grace is over.
        assertFalse(ReconnectRules.canRestore(true, true, expires, expires));
        assertFalse(ReconnectRules.canRestore(true, true, expires + 1L, expires));
    }

    @Test
    void restoreRejectedWhenNotReconnectingOrMatchStateIsGone() {
        assertFalse(ReconnectRules.canRestore(false, true, 500_000L, 1_000_000L));
        assertFalse(ReconnectRules.canRestore(true, false, 500_000L, 1_000_000L));
    }

    @Test
    void remainingSecondsRoundsUpAndStopsAtZero() {
        assertEquals(0, ReconnectRules.remainingSeconds(1_000_000L, 1_000_000L));
        assertEquals(0, ReconnectRules.remainingSeconds(1_000_001L, 1_000_000L));
        assertEquals(1, ReconnectRules.remainingSeconds(999_981L, 1_000_000L), "19 ticks -> 1s");
        assertEquals(1, ReconnectRules.remainingSeconds(999_980L, 1_000_000L), "20 ticks -> 1s");
        assertEquals(2, ReconnectRules.remainingSeconds(999_979L, 1_000_000L), "21 ticks -> 2s");
        assertEquals(300, ReconnectRules.remainingSeconds(0L, 6_000L));
    }
}
