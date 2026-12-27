package io.github.pako25.towerWars.arena;

import io.github.pako25.towerWars.config.CustomConfig;
import io.github.pako25.towerWars.domain.arena.ArenaSlot;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Keeps the chunks around every arena's lane spawns loaded for the whole
 * server lifetime.
 *
 * Why this exists: a game can run in an arena while all players are elsewhere
 * (spectating, lobby, another arena). Vanilla then unloads the arena's chunks,
 * which removes every entity in them - towers, monsters, health displays. Even
 * with {@code setPersistent(true)} a mob cannot survive a chunk unload, so the
 * plugin has to hold a chunk ticket on the play area.
 *
 * A radius of 4 chunks (a 9x9 square per lane spawn) covers the full lane plus
 * the tower rows around it; neighbouring lanes overlap, and duplicates are
 * skipped so each chunk gets at most one ticket per arena.
 */
public final class ArenaChunkKeeper {

    /** Radius in chunks around each track spawn to keep loaded. */
    public static final int RADIUS_CHUNKS = 4;

    private ArenaChunkKeeper() {
    }

    /**
     * Adds plugin chunk tickets for every arena in {@code arenaNames}.
     *
     * @return the total number of chunk tickets that were newly added
     */
    public static int keepArenasLoaded(JavaPlugin plugin, List<String> arenaNames) {
        if (plugin == null || arenaNames == null || arenaNames.isEmpty()) return 0;

        int total = 0;
        int slotCount = 0;
        for (String arenaName : arenaNames) {
            List<ArenaSlot> slots = ArenaWorlds.slotsFor(plugin, arenaName);
            FileConfiguration config;
            try {
                config = CustomConfig.getFileConfiguration(arenaName);
            } catch (RuntimeException ex) {
                plugin.getLogger().warning("Arena '" + arenaName + "': cannot read config for chunk tickets: "
                        + ex.getMessage());
                continue;
            }
            if (config == null) {
                plugin.getLogger().warning("Arena '" + arenaName + "': config not loaded, chunk tickets skipped.");
                continue;
            }
            for (ArenaSlot slot : slots) {
                int added = keepSlotLoaded(plugin, arenaName, slot, config);
                plugin.getLogger().info("Arena chunk tickets for '" + arenaName + "' slot '"
                        + slot.slotId() + "' (" + slot.worldName() + "): " + added + " chunk(s)");
                total += added;
                slotCount++;
            }
        }
        plugin.getLogger().info("Arena chunk keeper: " + total + " chunk ticket(s) across "
                + slotCount + " slot(s) in " + arenaNames.size() + " arena(s)");
        return total;
    }

    private static int keepSlotLoaded(JavaPlugin plugin, String arenaName, ArenaSlot slot,
                                      FileConfiguration config) {
        String worldName = slot.worldName();
        World world = Bukkit.getWorld(worldName);
        if (world == null) {
            plugin.getLogger().warning("Arena '" + arenaName + "' slot '" + slot.slotId() + "': world '" + worldName
                    + "' is not loaded, chunk tickets skipped.");
            return 0;
        }

        List<?> spawns = config.getList("trackSpawns");
        if (spawns == null || spawns.isEmpty()) {
            plugin.getLogger().warning("Arena '" + arenaName + "': missing trackSpawns, chunk tickets skipped.");
            return 0;
        }

        Set<Long> visitedChunks = new HashSet<>();
        int added = 0;
        for (int lane = 0; lane < spawns.size(); lane++) {
            Object spawnObj = spawns.get(lane);
            if (!(spawnObj instanceof List<?> coords) || coords.size() != 3
                    || !(coords.get(0) instanceof Number)
                    || !(coords.get(2) instanceof Number)) {
                plugin.getLogger().warning("Arena '" + arenaName + "': trackSpawns[" + lane
                        + "] is not [x, y, z], chunk tickets skipped for this lane.");
                continue;
            }
            int chunkX = ((Number) coords.get(0)).intValue() >> 4;
            int chunkZ = ((Number) coords.get(2)).intValue() >> 4;

            for (int dx = -RADIUS_CHUNKS; dx <= RADIUS_CHUNKS; dx++) {
                for (int dz = -RADIUS_CHUNKS; dz <= RADIUS_CHUNKS; dz++) {
                    int x = chunkX + dx;
                    int z = chunkZ + dz;
                    long key = (((long) x) << 32) ^ (z & 0xFFFFFFFFL);
                    if (visitedChunks.add(key) && world.addPluginChunkTicket(x, z, plugin)) {
                        added++;
                    }
                }
            }
        }
        return added;
    }
}
