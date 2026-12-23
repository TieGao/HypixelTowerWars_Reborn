package io.github.pako25.towerWars.GameManagment;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pure-Java tests for the optional replica-only map events (fall hazard).
 */
class MapEventRulesTest {

    @Test
    void secondsConvertToGameTicks() {
        assertEquals(4, MapEventRules.secondsToTicks(1));
        assertEquals(12, MapEventRules.secondsToTicks(3));
        assertEquals(360, MapEventRules.secondsToTicks(90));
        assertEquals(0, MapEventRules.secondsToTicks(-5));
    }

    @Test
    void firstEventTickUsesConfiguredDelayAndIsAtLeastOne() {
        assertEquals(180, MapEventRules.firstEventTick(45));
        assertEquals(1, MapEventRules.firstEventTick(0));
        assertEquals(1, MapEventRules.firstEventTick(-10));
    }

    @Test
    void nextEventTickUsesIntervalAndIsAtLeastOneTickLater() {
        assertEquals(360, MapEventRules.nextEventTick(0, 90));
        assertEquals(500, MapEventRules.nextEventTick(140, 90));
        // A zero/negative interval still advances by one tick so the event
        // cannot re-schedule itself at the same tick forever.
        assertEquals(11, MapEventRules.nextEventTick(10, 0));
        assertEquals(11, MapEventRules.nextEventTick(10, -3));
    }

    @Test
    void dueTickIsInclusive() {
        assertFalse(MapEventRules.isDue(180, 179));
        assertTrue(MapEventRules.isDue(180, 180));
        assertTrue(MapEventRules.isDue(180, 181));
    }

    @Test
    void radiusCheckIncludesTheBoundary() {
        assertTrue(MapEventRules.isInRadius(3.0, 0.0, 0.0, 3.0));
        assertTrue(MapEventRules.isInRadius(0.0, 0.0, 0.0, 3.0));
        assertTrue(MapEventRules.isInRadius(1.0, 1.0, 1.0, 3.0)); // sqrt(3) < 3
        assertFalse(MapEventRules.isInRadius(3.01, 0.0, 0.0, 3.0));
        assertFalse(MapEventRules.isInRadius(2.0, 2.0, 2.0, 3.0)); // sqrt(12) > 3
    }

    @Test
    void radiusCheckRejectsNegativeRadius() {
        assertFalse(MapEventRules.isInRadius(0.0, 0.0, 0.0, -1.0));
    }

    @Test
    void percentDamageRoundsToNearestAndNeverDropsBelowOne() {
        assertEquals(100, MapEventRules.percentDamage(1000, 0.10));
        assertEquals(10, MapEventRules.percentDamage(100, 0.10));
        assertEquals(2, MapEventRules.percentDamage(3, 0.5));
        assertEquals(1, MapEventRules.percentDamage(1, 0.5));
        assertEquals(0, MapEventRules.percentDamage(0, 0.5));
    }

    @Test
    void percentDamageIsClampedToZeroThroughOne() {
        assertEquals(100, MapEventRules.percentDamage(100, 1.5));
        assertEquals(0, MapEventRules.percentDamage(100, -0.5));
        assertEquals(0, MapEventRules.percentDamage(100, Double.NaN));
        assertEquals(0, MapEventRules.percentDamage(100, 0.0));
    }
}
