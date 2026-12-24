package io.github.pako25.towerWars.infrastructure.persistence;

import java.util.Objects;
import java.util.UUID;

/**
 * Immutable point-in-time view of a player's Tower Wars statistics.
 *
 * <p>Instances are produced and consumed on the main thread and never hold a
 * JDBC connection or mutable state, so they can be cached and read freely.</p>
 */
public record StatsSnapshot(
        UUID uuid,
        String name,
        int gamesWon,
        int gamesLost,
        int mobKills,
        int towersPlaced,
        int goldSpent,
        int mobsSent
) {
    public StatsSnapshot {
        Objects.requireNonNull(uuid, "uuid");
        name = name == null ? "" : name;
    }

    /** Zero-valued snapshot returned for a UUID with no loaded or recorded stats yet. */
    public static StatsSnapshot empty(UUID uuid) {
        return new StatsSnapshot(uuid, "", 0, 0, 0, 0, 0, 0);
    }

    /**
     * Returns a new snapshot with {@code delta} applied. Never mutates this
     * instance. An empty {@code delta.name()} keeps the current {@link #name()}.
     *
     * @throws IllegalArgumentException if the delta belongs to another UUID
     */
    public StatsSnapshot plus(StatsDelta delta) {
        Objects.requireNonNull(delta, "delta");
        if (!uuid.equals(delta.uuid())) {
            throw new IllegalArgumentException(
                    "Delta UUID " + delta.uuid() + " does not match snapshot UUID " + uuid);
        }
        return new StatsSnapshot(
                uuid,
                delta.name().isEmpty() ? name : delta.name(),
                saturatedAdd(gamesWon, delta.gamesWonDelta()),
                saturatedAdd(gamesLost, delta.gamesLostDelta()),
                saturatedAdd(mobKills, delta.mobKillsDelta()),
                saturatedAdd(towersPlaced, delta.towersPlacedDelta()),
                saturatedAdd(goldSpent, delta.goldSpentDelta()),
                saturatedAdd(mobsSent, delta.mobsSentDelta())
        );
    }

    /** True when all six counters are zero; {@link #uuid()} and {@link #name()} are ignored. */
    public boolean isZero() {
        return gamesWon == 0 && gamesLost == 0 && mobKills == 0
                && towersPlaced == 0 && goldSpent == 0 && mobsSent == 0;
    }

    /** Clamped addition so pathological counter overflow cannot wrap around. */
    static int saturatedAdd(int left, int right) {
        long sum = (long) left + right;
        if (sum > Integer.MAX_VALUE) return Integer.MAX_VALUE;
        if (sum < Integer.MIN_VALUE) return Integer.MIN_VALUE;
        return (int) sum;
    }
}
