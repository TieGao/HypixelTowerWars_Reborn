package io.github.pako25.towerWars.companion;

import io.github.pako25.towerWars.companion.CompanionTowerPlacement.Point;
import io.github.pako25.towerWars.companion.CompanionTowerPlacement.StandingTower;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Pure tests for the companion tower placement scoring, ensuring towers are
 * spread along the whole route instead of clustering near one end.
 */
class CompanionTowerPlacementTest {

    private static List<Point> straightRoute(int from, int to, double z) {
        List<Point> route = new ArrayList<>();
        for (int x = from; x <= to; x++) {
            route.add(new Point(x, 0, z));
        }
        return route;
    }

    @Test
    void spreadsTowersAlongTheWholeRoute() {
        List<Point> route = straightRoute(0, 100, 0);
        List<Point> candidates = new ArrayList<>();
        for (int x = 5; x <= 95; x += 5) {
            candidates.add(new Point(x, 0, 0));
        }
        List<StandingTower> standing = new ArrayList<>();
        List<Point> chosen = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            int index = CompanionTowerPlacement.chooseIndex(candidates, route, standing, 10, 4);
            assertTrue(index >= 0, "expected a spot for tower #" + i);
            Point spot = candidates.get(index);
            for (StandingTower tower : standing) {
                assertTrue(spot.horizontalDistanceSquared(tower.position()) >= 16.0 - 1e-9,
                        "towers must respect the minimum spacing");
                assertNotEquals(tower.position(), spot);
            }
            standing.add(new StandingTower(spot, 10));
            chosen.add(spot);
        }
        double minX = chosen.stream().mapToDouble(Point::x).min().orElseThrow();
        double maxX = chosen.stream().mapToDouble(Point::x).max().orElseThrow();
        assertTrue(minX <= 15.0, "towers must also cover the route start, minX=" + minX);
        assertTrue(maxX >= 85.0, "towers must also cover the route end, maxX=" + maxX);
    }

    @Test
    void prefersUncoveredStretchOverOverlappingTheExistingTower() {
        List<Point> route = straightRoute(0, 60, 0);
        List<StandingTower> standing = List.of(new StandingTower(new Point(10, 0, 0), 10));
        List<Point> candidates = List.of(new Point(15, 0, 0), new Point(50, 0, 0));
        int index = CompanionTowerPlacement.chooseIndex(candidates, route, standing, 10, 1);
        assertEquals(1, index, "the uncovered end of the route must be chosen");
    }

    @Test
    void prefersASpotCoveringParallelRouteLegs() {
        List<Point> route = new ArrayList<>();
        for (int x = 0; x <= 40; x++) {
            route.add(new Point(x, 0, 0));
            route.add(new Point(x, 0, 10));
        }
        List<Point> candidates = List.of(
                new Point(20, 0, 0),
                new Point(20, 0, 5));
        int index = CompanionTowerPlacement.chooseIndex(candidates, route, List.of(), 8, 1);
        assertEquals(1, index, "between two parallel legs a tower hits both of them");
    }

    @Test
    void keepsMinimumSpacingFromStandingTowers() {
        List<Point> route = straightRoute(0, 40, 0);
        List<StandingTower> standing = List.of(new StandingTower(new Point(10, 0, 0), 8));
        List<Point> candidates = List.of(
                new Point(10, 0, 0),
                new Point(13, 0, 0),
                new Point(20, 0, 0));
        int index = CompanionTowerPlacement.chooseIndex(candidates, route, standing, 8, 4);
        assertEquals(2, index, "only the spot at least 4 blocks away is legal");
    }

    @Test
    void ignoresCandidatesThatCoverNoRoute() {
        List<Point> route = straightRoute(0, 30, 0);
        List<Point> candidates = List.of(new Point(10, 50, 0), new Point(20, 50, 0));
        assertEquals(-1, CompanionTowerPlacement.chooseIndex(candidates, route, List.of(), 5, 1));
    }
}
