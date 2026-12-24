package io.github.pako25.towerWars.domain.match;

import java.util.Collection;

/**
 * Pure rules for team-level offline / reconnect grace coordination.
 *
 * <p>Every member of a shared lane/team uses the <b>earliest</b> disconnect
 * tick as the lane's single expiry deadline. Without a shared deadline a
 * two-player team whose members disconnect a few seconds apart would expire
 * their grace staggered, leaving the lane hanging for nearly twice the
 * configured window before the last member's forfeit eliminates it.</p>
 *
 * <p>All time values are server ticks (20 ticks/second) from a single monotonic
 * tick clock; wall-clock milliseconds are never used here.</p>
 */
public final class TeamOfflineRules {

    public static final int TICKS_PER_SECOND = 20;

    private TeamOfflineRules() {
    }

    /** Shared grace deadline for a lane whose first member went offline at {@code firstOfflineTick}. */
    public static long sharedExpiryTick(long firstOfflineTick, long graceTicks) {
        return Math.max(0L, firstOfflineTick) + Math.max(0L, graceTicks);
    }

    /** Earliest offline tick of a lane, or {@code null} when nobody is offline. */
    public static Long earliestOfflineTick(Collection<Long> offlineTicks) {
        if (offlineTicks == null || offlineTicks.isEmpty()) return null;
        Long earliest = null;
        for (Long tick : offlineTicks) {
            if (tick == null) continue;
            if (earliest == null || tick < earliest) earliest = tick;
        }
        return earliest;
    }

    /** True once the shared lane deadline has been reached. */
    public static boolean shouldExpireLane(long nowTick, Long laneExpiryTick) {
        return laneExpiryTick != null && nowTick >= laneExpiryTick;
    }

    /**
     * Whether an all-offline lane should be protected (kept alive and its
     * reconnect window held) instead of forfeiting immediately.
     */
    public static boolean shouldProtectLane(boolean laneAlive, int onlineMembers,
                                            int totalMembers, boolean graceEnabled) {
        return graceEnabled && laneAlive && totalMembers > 0 && onlineMembers == 0;
    }

    /** Whole seconds left before the shared lane deadline, rounded up. */
    public static int remainingSeconds(long nowTick, long laneExpiryTick) {
        long remainingTicks = laneExpiryTick - nowTick;
        if (remainingTicks <= 0) return 0;
        return (int) ((remainingTicks + TICKS_PER_SECOND - 1L) / TICKS_PER_SECOND);
    }

    /** Party seats stay reserved while a member is inside the reconnect grace. */
    public static boolean shouldPreservePartySeat(boolean inReconnectGrace) {
        return inReconnectGrace;
    }
}
