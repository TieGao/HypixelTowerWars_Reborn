package io.github.pako25.towerWars.domain.ownership;

/**
 * Immutable world-scoped integer block coordinate key.
 *
 * <p>Replaces {@code Location} as the map key for placed towers so hash codes
 * never depend on a mutable Bukkit World object, and world mismatches are
 * caught by construction instead of silent equality bugs.</p>
 */
public record BlockKey(String worldId, int x, int y, int z) {

    public BlockKey {
        if (worldId == null || worldId.isBlank()) {
            throw new IllegalArgumentException("BlockKey requires a worldId");
        }
    }

    public static BlockKey of(String worldId, int x, int y, int z) {
        return new BlockKey(worldId, x, y, z);
    }
}
