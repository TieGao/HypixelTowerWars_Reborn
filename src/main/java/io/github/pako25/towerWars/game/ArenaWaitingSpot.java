package io.github.pako25.towerWars.game;

import io.github.pako25.towerWars.config.CustomConfig;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.file.FileConfiguration;

import java.util.List;

/**
 * Resolves the spot inside an arena map where players wait after picking the
 * map and during the preparation phase. Players now enter the selected map
 * directly; no sky preparation platform is built anymore.
 *
 * <p>Priority: optional {@code lobbyLocation: [x, y, z]} (lands two blocks
 * above the point, legacy semantics), then optional {@code playerSpawn:
 * [x, y, z]}, then the first {@code trackSpawns} entry + 2 blocks, and finally
 * the arena world spawn + 1 block.</p>
 */
public final class ArenaWaitingSpot {

    private ArenaWaitingSpot() {
    }

    public static Location resolve(String arenaName, World world) {
        if (world == null) return null;
        FileConfiguration cfg = CustomConfig.getFileConfiguration(arenaName);
        if (cfg != null) {
            Location configuredLobby = point(cfg, world, "lobbyLocation", 2.0);
            if (configuredLobby != null) return configuredLobby;
            Location playerSpawn = point(cfg, world, "playerSpawn", 0.0);
            if (playerSpawn != null) return playerSpawn;
            Location firstTrack = firstTrackSpawn(cfg, world);
            if (firstTrack != null) return firstTrack.clone().add(0, 2, 0);
        }
        return world.getSpawnLocation().clone().add(0, 1, 0);
    }

    private static Location firstTrackSpawn(FileConfiguration cfg, World world) {
        List<?> raw = cfg.getList("trackSpawns");
        if (raw == null || raw.isEmpty()) return null;
        return pointValue(raw.get(0), world, 0.0);
    }

    private static Location point(FileConfiguration cfg, World world, String path, double yOffset) {
        List<?> raw = cfg.getList(path);
        if (raw == null || raw.size() != 3) return null;
        return pointValue(raw, world, yOffset);
    }

    private static Location pointValue(Object raw, World world, double yOffset) {
        if (!(raw instanceof List<?> coords) || coords.size() != 3) return null;
        try {
            return new Location(world,
                    ((Number) coords.get(0)).doubleValue(),
                    ((Number) coords.get(1)).doubleValue() + yOffset,
                    ((Number) coords.get(2)).doubleValue());
        } catch (RuntimeException ignored) {
            return null;
        }
    }
}
