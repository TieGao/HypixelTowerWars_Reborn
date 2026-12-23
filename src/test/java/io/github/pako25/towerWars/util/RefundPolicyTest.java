package io.github.pako25.towerWars.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests the pure full-refund-window arithmetic in RefundPolicy.
 *
 * No Bukkit type is touched, so these run with plain JUnit outside
 * paperweight's remapped runtime (see run-plugin-tests.ps1).
 */
class RefundPolicyTest {

    private static final int TPS = 20;

    // ---------------------------------------------------------------- withinWindow

    @Test
    void withinWindowIncludesBothEdges() {
        // just placed: elapsed 0 is inside the window
        assertTrue(RefundPolicy.withinWindow(100, 100, 10, TPS));
        // exactly 10 seconds later (200 ticks) is still inside
        assertTrue(RefundPolicy.withinWindow(100, 300, 10, TPS));
    }

    @Test
    void withinWindowRejectsOneTickPastTheWindow() {
        assertFalse(RefundPolicy.withinWindow(100, 301, 10, TPS));
        // an hour later, obviously out
        assertFalse(RefundPolicy.withinWindow(0, 72_000, 10, TPS));
    }

    @Test
    void withinWindowRejectsClockGoingBackwards() {
        assertFalse(RefundPolicy.withinWindow(100, 99, 10, TPS));
    }

    @Test
    void withinWindowIsFalseWhenDisabledByZeroOrNegativeInputs() {
        // window disabled -> never inside, even at elapsed 0
        assertFalse(RefundPolicy.withinWindow(100, 100, 0, TPS));
        assertFalse(RefundPolicy.withinWindow(100, 100, -5, TPS));
        // broken ticks-per-second must not turn into "always true"
        assertFalse(RefundPolicy.withinWindow(100, 100, 10, 0));
        assertFalse(RefundPolicy.withinWindow(100, 100, 10, -20));
    }

    @Test
    void withinWindowDoesNotOverflowForHugeTicks() {
        // (long) window * ticks must be widened before multiplying; int math
        // would overflow and could report a very old tower as refundable.
        assertFalse(RefundPolicy.withinWindow(0, Integer.MAX_VALUE, 100_000, 20));
    }

    // ---------------------------------------------------------------- canFullPrice

    @Test
    void canFullPriceNeedsEnabledWindowAndUsesLeft() {
        // enabled, inside window, no uses yet
        assertTrue(RefundPolicy.canFullPrice(true, 100, 100, 10, TPS, 0, 3));
        // one use left
        assertTrue(RefundPolicy.canFullPrice(true, 100, 100, 10, TPS, 2, 3));
        // all uses spent
        assertFalse(RefundPolicy.canFullPrice(true, 100, 100, 10, TPS, 3, 3));
        assertFalse(RefundPolicy.canFullPrice(true, 100, 100, 10, TPS, 4, 3));
    }

    @Test
    void canFullPriceIsFalseWhenFeatureDisabled() {
        // even a freshly placed tower with uses left gets nothing
        assertFalse(RefundPolicy.canFullPrice(false, 100, 100, 10, TPS, 0, 3));
    }

    @Test
    void canFullPriceIsFalseOutsideWindow() {
        assertFalse(RefundPolicy.canFullPrice(true, 100, 301, 10, TPS, 0, 3));
    }

    @Test
    void canFullPriceIsFalseWhenMaxPerGameIsZero() {
        // maxPerGame = 0 means the feature is effectively off
        assertFalse(RefundPolicy.canFullPrice(true, 100, 100, 10, TPS, 0, 0));
    }

    // ---------------------------------------------------------------- refund

    @Test
    void refundReturnsFullCostInsideWindow() {
        assertEquals(250, RefundPolicy.refund(250, true, 0.5));
        // ratio is irrelevant when full price applies
        assertEquals(250, RefundPolicy.refund(250, true, 0.0));
    }

    @Test
    void refundFloorsTheRatio() {
        // 101 * 0.5 = 50.5 -> 50, never rounded up
        assertEquals(50, RefundPolicy.refund(101, false, 0.5));
        // 7 * 0.5 = 3.5 -> 3
        assertEquals(3, RefundPolicy.refund(7, false, 0.5));
        assertEquals(75, RefundPolicy.refund(100, false, 0.75));
    }

    @Test
    void refundNeverGoesNegative() {
        assertEquals(0, RefundPolicy.refund(100, false, 0.0));
        assertEquals(0, RefundPolicy.refund(100, false, -0.5));
        assertEquals(0, RefundPolicy.refund(100, false, -10.0));
    }

    @Test
    void refundOfNonPositiveCostIsZeroEvenWhenFullPrice() {
        assertEquals(0, RefundPolicy.refund(0, true, 1.0));
        assertEquals(0, RefundPolicy.refund(-50, true, 1.0));
        assertEquals(0, RefundPolicy.refund(-50, false, 0.5));
    }

    @Test
    void refundRatioAboveOneIsAllowedAndNotClamped() {
        // the policy trusts the configured ratio; 1.5 pays 150%
        assertEquals(150, RefundPolicy.refund(100, false, 1.5));
    }
}
