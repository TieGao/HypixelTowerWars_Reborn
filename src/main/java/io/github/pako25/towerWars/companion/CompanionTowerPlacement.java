package io.github.pako25.towerWars.companion;

import java.util.List;

/**
 * Pure placement scoring for companion lanes.
 *
 * <p>The old companion path always took the legal block nearest to
 * {@code trackSpawn}, which piled every tower at one end of the lane. This
 * helper instead scores every legal pad block by how much of the monsters'
 * route the new tower's range would cover:</p>
 * <ol>
 *   <li>maximise route samples not already covered by standing towers, so
 *       consecutive towers spread along the whole lane and fill gaps;</li>
 *   <li>then prefer spots covering more route samples in total (bends and
 *       parallel route legs where one tower can hit the path several times);</li>
 *   <li>then prefer the spot farthest from existing towers so late towers do
 *       not bunch up once the route is already covered;</li>
 *   <li>keep a minimum horizontal spacing, relaxing it only when the pad is
 *       nearly full.</li>
 * </ol>
 *
 * <p>Pure Java on purpose: the Bukkit-free scoring can be unit tested without
 * a server.</p>
 */
public final class CompanionTowerPlacement {

    private CompanionTowerPlacement() {
    }

    /** Minimal Bukkit-free position. */
    public record Point(double x, double y, double z) {
        public double distanceSquared(Point other) {
            double dx = x - other.x;
            double dy = y - other.y;
            double dz = z - other.z;
            return dx * dx + dy * dy + dz * dz;
        }

        public double horizontalDistanceSquared(Point other) {
            double dx = x - other.x;
            double dz = z - other.z;
            return dx * dx + dz * dz;
        }
    }

    /** A tower already standing on the lane, with its actual attack range. */
    public record StandingTower(Point position, int range) {
        public StandingTower {
            if (position == null) throw new IllegalArgumentException("position is required");
            if (range < 1) range = 1;
        }
    }

    /**
     * Chooses the best candidate index for the next companion tower.
     *
     * @param candidates    legal tower pad positions on the lane
     * @param routeSamples  points sampled along every configured monster path
     * @param existingTowers towers already standing on the lane
     * @param newRange      attack range of the tower about to be placed
     * @param minSpacing    preferred minimum horizontal gap to existing towers
     * @return index into {@code candidates}, or -1 when no candidate covers the
     *         route while respecting spacing
     */
    public static int chooseIndex(List<Point> candidates,
                                  List<Point> routeSamples,
                                  List<StandingTower> existingTowers,
                                  int newRange,
                                  int minSpacing) {
        if (candidates == null || candidates.isEmpty()) return -1;
        if (routeSamples == null || routeSamples.isEmpty()) return -1;
        int range = Math.max(1, newRange);
        double rangeSq = (double) range * range;

        boolean[] covered = new boolean[routeSamples.size()];
        if (existingTowers != null) {
            for (StandingTower tower : existingTowers) {
                if (tower == null || tower.position() == null) continue;
                double r = Math.max(1, tower.range());
                double rSq = r * r;
                for (int i = 0; i < routeSamples.size(); i++) {
                    if (!covered[i] && tower.position().distanceSquared(routeSamples.get(i)) <= rSq) {
                        covered[i] = true;
                    }
                }
            }
        }

        int maxSpacing = Math.max(1, minSpacing);
        for (int spacing = maxSpacing; spacing >= 1; spacing--) {
            double spacingSq = (double) spacing * spacing;
            int bestIndex = -1;
            int bestUncovered = -1;
            int bestTotal = -1;
            double bestSpread = -1.0;
            for (int c = 0; c < candidates.size(); c++) {
                Point candidate = candidates.get(c);
                if (candidate == null) continue;
                if (tooClose(candidate, existingTowers, spacingSq)) continue;

                int total = 0;
                int uncovered = 0;
                for (int i = 0; i < routeSamples.size(); i++) {
                    if (candidate.distanceSquared(routeSamples.get(i)) <= rangeSq) {
                        total++;
                        if (!covered[i]) uncovered++;
                    }
                }
                if (total == 0) continue;

                double spread = nearestHorizontalSquared(candidate, existingTowers);
                if (uncovered > bestUncovered
                        || (uncovered == bestUncovered && total > bestTotal)
                        || (uncovered == bestUncovered && total == bestTotal && spread > bestSpread)) {
                    bestIndex = c;
                    bestUncovered = uncovered;
                    bestTotal = total;
                    bestSpread = spread;
                }
            }
            if (bestIndex >= 0) return bestIndex;
        }
        return -1;
    }

    private static boolean tooClose(Point candidate, List<StandingTower> existingTowers, double spacingSq) {
        if (existingTowers == null) return false;
        for (StandingTower tower : existingTowers) {
            if (tower == null || tower.position() == null) continue;
            if (candidate.horizontalDistanceSquared(tower.position()) < spacingSq) return true;
        }
        return false;
    }

    private static double nearestHorizontalSquared(Point candidate, List<StandingTower> existingTowers) {
        if (existingTowers == null || existingTowers.isEmpty()) return Double.MAX_VALUE;
        double nearest = Double.MAX_VALUE;
        for (StandingTower tower : existingTowers) {
            if (tower == null || tower.position() == null) continue;
            double d = candidate.horizontalDistanceSquared(tower.position());
            if (d < nearest) nearest = d;
        }
        return nearest;
    }
}
