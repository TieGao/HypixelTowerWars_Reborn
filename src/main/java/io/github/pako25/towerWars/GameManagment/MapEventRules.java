package io.github.pako25.towerWars.GameManagment;

/**
 * Pure-Java rules for the optional replica-only map events (currently the
 * "fall" falling-block hazard). No Bukkit types are referenced here so the
 * scheduling, radius and damage maths can be unit tested without a server.
 *
 * <p>Like {@code Game.tickCounter}, time is measured in game ticks: the game
 * advances its counter once every 5 server ticks and treats 4 counter
 * increments as one second.</p>
 */
public final class MapEventRules {

    /** Game ticks per second (see {@code Game.tickGame}). */
    public static final int TICKS_PER_SECOND = 4;

    private MapEventRules() {
    }

    public static int secondsToTicks(int seconds) {
        return Math.max(0, seconds) * TICKS_PER_SECOND;
    }

    /**
     * Tick counter at which the first automatic event of a game is due.
     * Always at least 1 so an event can never fire before the game ticked once.
     */
    public static int firstEventTick(int firstDelaySeconds) {
        return Math.max(1, secondsToTicks(firstDelaySeconds));
    }

    /** Tick counter at which the next automatic event is due after an event fired at {@code currentTick}. */
    public static int nextEventTick(int currentTick, int intervalSeconds) {
        return currentTick + Math.max(1, secondsToTicks(intervalSeconds));
    }

    /** True once the due tick has been reached. The due tick itself is due. */
    public static boolean isDue(int dueTick, int currentTick) {
        return currentTick >= dueTick;
    }

    /** True when the offset lies inside (or exactly on) the sphere of {@code radius}. */
    public static boolean isInRadius(double dx, double dy, double dz, double radius) {
        if (radius < 0.0) return false;
        return dx * dx + dy * dy + dz * dz <= radius * radius;
    }

    /**
     * Damage dealt to a monster: a fraction of its maximum health, rounded to
     * the nearest integer, at least 1 when the fraction is positive and never
     * more than the monster's maximum health. Fractions are clamped to [0, 1].
     */
    public static int percentDamage(int maxHealth, double percent) {
        if (maxHealth <= 0) return 0;
        double fraction = Double.isNaN(percent) ? 0.0 : Math.max(0.0, Math.min(1.0, percent));
        if (fraction <= 0.0) return 0;
        long rounded = Math.round(maxHealth * fraction);
        return (int) Math.max(1L, Math.min(maxHealth, rounded));
    }
}
