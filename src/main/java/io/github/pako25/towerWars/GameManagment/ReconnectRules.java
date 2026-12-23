package io.github.pako25.towerWars.GameManagment;

/**
 * Pure rules for the mid-match reconnect grace window.
 *
 * <p>When an active player disconnects, their lane/team membership, gold,
 * towers and inventory are kept for {@code game.reconnect_grace_seconds}
 * (default 300 = 5 minutes). Reconnecting inside the window restores the same
 * participant; letting it expire applies the old disconnect-forfeit path.</p>
 *
 * <p>No Bukkit types here so the time math can be unit tested.</p>
 */
public final class ReconnectRules {

    /** Default grace shown in settings.yml: five minutes. */
    public static final int DEFAULT_GRACE_SECONDS = 300;
    private static final int TICKS_PER_SECOND = 20;

    private ReconnectRules() {
    }

    /** Negative config values behave like 0 (grace disabled). */
    public static int effectiveGraceSeconds(int configuredSeconds) {
        return Math.max(0, configuredSeconds);
    }

    /** {@code 0} disables the grace window and restores immediate forfeit. */
    public static boolean isEnabled(int configuredSeconds) {
        return effectiveGraceSeconds(configuredSeconds) > 0;
    }

    /** Bukkit scheduler delay in server ticks for the configured window. */
    public static long graceTicks(int configuredSeconds) {
        return (long) effectiveGraceSeconds(configuredSeconds) * TICKS_PER_SECOND;
    }

    /** True while the stored participant may still be restored on rejoin. */
    public static boolean canRestore(boolean reconnecting, boolean stillInGame,
                                     long nowMillis, long expiresAtMillis) {
        return reconnecting && stillInGame && nowMillis < expiresAtMillis;
    }

    /** Whole seconds left in the window, rounded up; 0 once expired. */
    public static int remainingSeconds(long nowMillis, long expiresAtMillis) {
        long remainingMillis = expiresAtMillis - nowMillis;
        if (remainingMillis <= 0) return 0;
        return (int) ((remainingMillis + 999L) / 1000L);
    }
}
