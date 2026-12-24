package io.github.pako25.towerWars.content.mob;

/**
 * Explicit aggregation of every {@link DeathAbilityHandler} result for one death.
 *
 * <ul>
 *   <li>{@code cancelDespawn}: any respawn-style handler keeps the mob on the lane;</li>
 *   <li>{@code spawnSplits}: split-style handlers contribute a sum of child spawns;</li>
 *   <li>{@code priority}: highest handler priority wins (useful for tie-breaking or logging).</li>
 * </ul>
 */
public record DeathOutcome(boolean cancelDespawn, int spawnSplits, int priority) {

    public static final int PRIORITY_EFFECT = 0;
    public static final int PRIORITY_SPLIT = 10;
    public static final int PRIORITY_RESPAWN = 100;

    public static final DeathOutcome NONE = new DeathOutcome(false, 0, PRIORITY_EFFECT);

    public DeathOutcome {
        if (spawnSplits < 0) throw new IllegalArgumentException("spawnSplits must be non-negative");
    }

    public static DeathOutcome none() {
        return NONE;
    }

    public static DeathOutcome effect(int priority) {
        return new DeathOutcome(false, 0, priority);
    }

    public static DeathOutcome spawnSplits(int count, int priority) {
        return new DeathOutcome(false, count, priority);
    }

    public static DeathOutcome spawnSplits(int count) {
        return spawnSplits(count, PRIORITY_SPLIT);
    }

    public static DeathOutcome cancelDespawn(int priority) {
        return new DeathOutcome(true, 0, priority);
    }

    public static DeathOutcome keepAlive() {
        return cancelDespawn(PRIORITY_RESPAWN);
    }

    /** Order-independent, associative merge of two outcomes. */
    public DeathOutcome mergedWith(DeathOutcome other) {
        if (other == null) return this;
        return new DeathOutcome(cancelDespawn || other.cancelDespawn,
                spawnSplits + other.spawnSplits,
                Math.max(priority, other.priority));
    }

    public static DeathOutcome merge(DeathOutcome first, DeathOutcome second) {
        return (first == null ? NONE : first).mergedWith(second);
    }
}
