package io.github.pako25.towerWars.Arena;

import io.github.pako25.towerWars.config.CustomConfig;
import io.github.pako25.towerWars.domain.arena.ArenaSlot;
import io.github.pako25.towerWars.domain.arena.ArenaSlotCatalog;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.configuration.file.FileConfiguration;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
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
            for (ArenaSlot slot : slotsFor(plugin, arenaName)) {
                wanted.add(slot.worldName());
            }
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

    /**
     * Resolves the configured slots of one arena template. A legacy arena
     * without {@code slots:} gets exactly one slot (id = template name, world =
     * {@code worldName}); a malformed explicit section falls back to that
     * single slot after a warning so the server still starts.
     */
    public static List<ArenaSlot> slotsFor(org.bukkit.plugin.Plugin plugin, String arenaName) {
        String fallbackWorldName = null;
        try {
            FileConfiguration cfg = CustomConfig.getFileConfiguration(arenaName);
            if (cfg == null) {
                plugin.getLogger().warning("Arena '" + arenaName + "' has no config; skipping slot resolution.");
                return List.of();
            }
            fallbackWorldName = cfg.getString("worldName");
            return ArenaSlotCatalog.resolve(arenaName, fallbackWorldName, cfg.getList("slots"));
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("Arena '" + arenaName + "' has invalid world/slots config: "
                    + ex.getMessage());
            if (fallbackWorldName != null && !fallbackWorldName.isBlank()) {
                return List.of(new ArenaSlot(arenaName, arenaName, fallbackWorldName));
            }
            return List.of();
        }
    }

    private static World loadOrReport(org.bukkit.plugin.Plugin plugin, String worldName) {
        File worldDir = new File(worldName);
        if (!worldDir.isAbsolute()) {
            // Bukkit resolves relative world folders against the server root.
            worldDir = new File(plugin.getServer().getWorldContainer(), worldName);
        }
        boolean topLevelWorld = new File(worldDir, "level.dat").exists();
        File migratedDimension = migratedDimensionDir(plugin, worldName);
        boolean migratedWorld = migratedDimension != null
                && (new File(migratedDimension, "region").isDirectory()
                || new File(migratedDimension, "data").isDirectory());
        if (!topLevelWorld && !migratedWorld) {
            plugin.getLogger().warning("Arena world '" + worldName + "' has no level.dat at "
                    + worldDir.getPath() + " and no migrated dimension at "
                    + (migratedDimension == null ? "<unknown>" : migratedDimension.getPath())
                    + "; arenas using it will not be playable.");
            return null;
        }
        if (!topLevelWorld) {
            plugin.getLogger().info("Arena world '" + worldName
                    + "' lives in Paper's migrated dimension folder " + migratedDimension.getPath());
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
     * Paper 26.x moves additional overworld dimensions into
     * {@code <main-world>/dimensions/minecraft/<lowercase-world-name>/} after
     * their first load. Return that candidate directory so a second boot can
     * still find and load the arena world. The directory may not exist yet;
     * callers decide whether it contains world data.
     */
    private static File migratedDimensionDir(org.bukkit.plugin.Plugin plugin, String worldName) {
        if (worldName == null || worldName.isEmpty()) {
            return null;
        }
        List<World> worlds = plugin.getServer().getWorlds();
        if (worlds.isEmpty()) {
            return null;
        }
        String mainWorldName = worlds.get(0).getName();
        File mainWorldFolder = new File(plugin.getServer().getWorldContainer(), mainWorldName);
        return new File(mainWorldFolder, "dimensions/minecraft/" + worldName.toLowerCase(Locale.ROOT));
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
