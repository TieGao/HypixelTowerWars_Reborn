package io.github.pako25.towerWars.infrastructure.ownership;

import io.github.pako25.towerWars.domain.ownership.BlockKey;
import org.bukkit.Location;

/** Bukkit adapter for {@link BlockKey}. */
public final class BlockKeys {

    private BlockKeys() {
    }

    public static BlockKey of(Location location) {
        if (location == null || location.getWorld() == null) {
            throw new IllegalArgumentException("BlockKey requires a location with a loaded world");
        }
        return BlockKey.of(location.getWorld().getName(),
                location.getBlockX(), location.getBlockY(), location.getBlockZ());
    }
}
