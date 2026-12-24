package io.github.pako25.towerWars.Arena;

import io.github.pako25.towerWars.config.CustomConfig;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.configuration.file.FileConfiguration;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Loads every world an arena refers to.
 *
 * Why this exists: Bukkit only creates the world named by server.properties'
 * `level-name` (plus nether/end). Game.initialiseTracks() resolves the arena's
 * world with {@code plugin.getServer().getWorld(worldName)} and builds the lane
 * spawn Locations from it -- so an arena whose worldName is not the level-name
 * yields null worlds and null Locations. Any second arena in config.yml was
 * therefore dead on arrival: only one arena could ever be played per boot.
 *
 * The fix is to create the missing worlds at startup. Bukkit.createWorld on an
 * already-populated folder loads that folder in place (it does not generate a new
 * world), which is exactly what a captured map needs.
 */
public final class ArenaWorlds {

    private ArenaWorlds() {
    }

    /**
     * Loads every distinct worldName referenced by the arenas in config.yml.
     *
     * @param arenas arena names as listed in config.yml
     * @return the world names that ended up loaded
     */
    public static List<String> loadForArenas(org.bukkit.plugin.Plugin plugin, List<String> arenas) {
        Set<String> wanted = new LinkedHashSet<>();
        for (String arenaName : arenas) {
            String worldName = null;
            try {
                FileConfiguration cfg = CustomConfig.getFileConfiguration(arenaName);
                if (cfg != null) worldName = cfg.getString("worldName");
            } catch (RuntimeException ex) {
                plugin.getLogger().warning("Arena '" + arenaName + "' could not be read while resolving its world: "
                        + ex.getMessage());
            }
            if (worldName == null || worldName.isEmpty()) {
                plugin.getLogger().warning("Arena '" + arenaName + "' has no worldName; skipping world load.");
                continue;
            }
            wanted.add(worldName);
        }

        List<String> loaded = new ArrayList<>();
        for (String worldName : wanted) {
            World world = Bukkit.getWorld(worldName);
            if (world == null) {
                world = loadOrReport(plugin, worldName);
            }
            if (world != null) {
                loaded.add(worldName);
            }
        }
        return loaded;
    }

    private static World loadOrReport(org.bukkit.plugin.Plugin plugin, String worldName) {
        File worldDir = new File(worldName);
        if (!worldDir.isAbsolute()) {
            // Bukkit resolves relative world folders against the server root.
            worldDir = new File(plugin.getServer().getWorldContainer(), worldName);
        }
        if (!new File(worldDir, "level.dat").exists()) {
            plugin.getLogger().warning("Arena world '" + worldName + "' has no level.dat at "
                    + worldDir.getPath() + "; arenas using it will not be playable.");
            return null;
        }

        try {
            World world = Bukkit.createWorld(new WorldCreator(worldName));
            if (world == null) {
                plugin.getLogger().warning("Bukkit refused to load arena world '" + worldName + "'.");
                return null;
            }
            plugin.getLogger().info("Loaded arena world '" + worldName + "' from " + worldDir.getPath());
            return world;
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("Failed to load arena world '" + worldName + "': " + ex);
            return null;
        }
    }

    /**
     * Tells the caller whether a world is available, so an arena can be reported
     * as unplayable up front instead of throwing a NullPointerException when a
     * player tries to join it.
     */
    public static boolean isAvailable(String worldName) {
        return worldName != null && !worldName.isEmpty() && Bukkit.getWorld(worldName) != null;
    }
}
