package io.github.pako25.towerWars.util;

/**
 * Pure decision logic for the "full-price sell window" feature.
 *
 * The original game lets a player sell a freshly built tower for its full cost
 * within a short window, a limited number of times per game. Everything here is
 * plain arithmetic so it can be unit-tested without a server.
 */
public final class RefundPolicy {

    private RefundPolicy() {
    }

    /** True while the tower is still inside the full-refund window. */
    public static boolean withinWindow(int placedTick, int nowTick, int windowSeconds, int ticksPerSecond) {
        if (windowSeconds <= 0 || ticksPerSecond <= 0) return false;
        long elapsed = (long) nowTick - (long) placedTick;
        return elapsed >= 0 && elapsed <= (long) windowSeconds * ticksPerSecond;
    }

    /** Whether this particular sale qualifies for a full refund. */
    public static boolean canFullPrice(boolean enabled, int placedTick, int nowTick,
                                       int windowSeconds, int ticksPerSecond,
                                       int alreadyUsed, int maxPerGame) {
        if (!enabled) return false;
        if (alreadyUsed >= maxPerGame) return false;
        return withinWindow(placedTick, nowTick, windowSeconds, ticksPerSecond);
    }

    /** Refund amount: full cost inside the window, otherwise cost * ratio (floor). */
    public static int refund(int cost, boolean fullPrice, double ratio) {
        if (cost <= 0) return 0;
        if (fullPrice) return cost;
        int refund = (int) Math.floor(cost * ratio);
        return Math.max(0, refund);
    }
}
