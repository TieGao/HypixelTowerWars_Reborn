package io.github.pako25.towerWars.application.navigation;

/**
 * Pure index selection for resuming a mob that stopped between waypoints.
 *
 * <p>Restarting from the nearest waypoint looks natural, but a mob that has
 * stopped just before a waypoint often cannot build a usable path to a goal
 * less than a block away: vanilla navigation finishes immediately and the
 * recovery loop repeats at the same spot. Starting from the <em>next</em>
 * waypoint gives the pathfinder a real target; the remaining nodes are then
 * appended unchanged, so the mob stays on its configured route.</p>
 */
public final class NavigationResumeRules {

    private NavigationResumeRules() {
    }

    /**
     * Returns the waypoint index to resume from.
     *
     * @param nearestIndex nearest waypoint reported by the navigator, may be -1
     * @param pathSize     number of waypoints in the configured route
     * @return next waypoint index, clamped to the last waypoint; -1 for an empty route
     */
    public static int nextResumeIndex(int nearestIndex, int pathSize) {
        if (pathSize <= 0) return -1;
        if (nearestIndex < 0) return 0;
        int clamped = Math.min(nearestIndex, pathSize - 1);
        return Math.min(clamped + 1, pathSize - 1);
    }
}
