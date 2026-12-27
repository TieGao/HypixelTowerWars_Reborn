package io.github.pako25.towerWars.application.navigation;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class NavigationResumeRulesTest {

    @Test
    void resumesFromTheWaypointAfterTheNearestOne() {
        assertEquals(1, NavigationResumeRules.nextResumeIndex(0, 5));
        assertEquals(30, NavigationResumeRules.nextResumeIndex(29, 65));
        assertEquals(4, NavigationResumeRules.nextResumeIndex(3, 5));
    }

    @Test
    void clampsToTheLastWaypoint() {
        assertEquals(4, NavigationResumeRules.nextResumeIndex(4, 5));
        assertEquals(0, NavigationResumeRules.nextResumeIndex(0, 1));
        assertEquals(0, NavigationResumeRules.nextResumeIndex(-1, 5));
        assertEquals(4, NavigationResumeRules.nextResumeIndex(99, 5));
    }

    @Test
    void emptyRouteHasNoResumeIndex() {
        assertEquals(-1, NavigationResumeRules.nextResumeIndex(0, 0));
        assertEquals(-1, NavigationResumeRules.nextResumeIndex(-1, -3));
    }
}
