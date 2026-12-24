package io.github.pako25.towerWars.domain.match;

/**
 * Pure rules for the mid-match reconnect grace window.
 *
 * <p>When an active player disconnects, their lane/team membership, gold,
 * towers and inventory are kept for {@code game.reconnect_grace_seconds}
 * (default 300 = 5 minutes). Reconnecting inside the window restores the same
 * participant; letting it expire applies the old disconnect-forfeit path.</p>
 *
 * <p>All time values are <b>server ticks</b> from the single monotonic server
 * tick clock ({@code Bukkit.getCurrentTick()}). Wall-clock milliseconds are
 * deliberately not used, so expiry tasks and reconnect checks share one clock.
 * No Bukkit types here so the time math can be unit tested.</p>
 */
public final class ReconnectRules {

    /** Default grace shown in settings.yml: five minutes. */
    public static final int DEFAULT_GRACE_SECONDS = 300;
    public static final int TICKS_PER_SECOND = 20;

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
                                     long nowTick, long expiresAtTick) {
        return reconnecting && stillInGame && nowTick < expiresAtTick;
    }

    /** Whole seconds left in the window, rounded up; 0 once expired. */
    public static int remainingSeconds(long nowTick, long expiresAtTick) {
        long remainingTicks = expiresAtTick - nowTick;
        if (remainingTicks <= 0) return 0;
        return (int) ((remainingTicks + TICKS_PER_SECOND - 1L) / TICKS_PER_SECOND);
    }
}
