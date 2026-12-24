package io.github.pako25.towerWars.infrastructure.persistence;

import java.util.Objects;
import java.util.UUID;

/**
 * Immutable, thread-safe unit of stat accounting submitted from the main thread.
 *
 * <p>The repository accumulates deltas in memory and persists batched upserts
 * asynchronously; callers never touch JDBC or mutable stats objects.</p>
 */
public record StatsDelta(
        UUID uuid,
        String name,
        int gamesWonDelta,
        int gamesLostDelta,
        int mobKillsDelta,
        int towersPlacedDelta,
        int goldSpentDelta,
        int mobsSentDelta
) {
    public StatsDelta {
        Objects.requireNonNull(uuid, "uuid");
        name = name == null ? "" : name;
    }

    public static StatsDelta of(UUID uuid, String name, int gamesWonDelta, int gamesLostDelta,
                                int mobKillsDelta, int towersPlacedDelta, int goldSpentDelta,
                                int mobsSentDelta) {
        return new StatsDelta(uuid, name, gamesWonDelta, gamesLostDelta, mobKillsDelta,
                towersPlacedDelta, goldSpentDelta, mobsSentDelta);
    }

    /** True when all six counter changes are zero. */
    public boolean isZero() {
        return gamesWonDelta == 0 && gamesLostDelta == 0 && mobKillsDelta == 0
                && towersPlacedDelta == 0 && goldSpentDelta == 0 && mobsSentDelta == 0;
    }

    /**
     * Combines two deltas for the same player; a later non-empty name wins.
     *
     * @throws IllegalArgumentException if the deltas belong to different UUIDs
     */
    public StatsDelta plus(StatsDelta other) {
        Objects.requireNonNull(other, "other");
        if (!uuid.equals(other.uuid())) {
            throw new IllegalArgumentException(
                    "Cannot combine deltas for different UUIDs: " + uuid + " and " + other.uuid());
        }
        return new StatsDelta(
                uuid,
                other.name().isEmpty() ? name : other.name(),
                StatsSnapshot.saturatedAdd(gamesWonDelta, other.gamesWonDelta()),
                StatsSnapshot.saturatedAdd(gamesLostDelta, other.gamesLostDelta()),
                StatsSnapshot.saturatedAdd(mobKillsDelta, other.mobKillsDelta()),
                StatsSnapshot.saturatedAdd(towersPlacedDelta, other.towersPlacedDelta()),
                StatsSnapshot.saturatedAdd(goldSpentDelta, other.goldSpentDelta()),
                StatsSnapshot.saturatedAdd(mobsSentDelta, other.mobsSentDelta())
        );
    }
}
