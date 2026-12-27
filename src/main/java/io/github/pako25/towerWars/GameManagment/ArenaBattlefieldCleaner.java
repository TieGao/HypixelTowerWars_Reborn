package io.github.pako25.towerWars.GameManagment;

import io.github.pako25.towerWars.config.CustomConfig;
import io.github.pako25.towerWars.Arena.ArenaWorlds;
import io.github.pako25.towerWars.domain.arena.ArenaSlot;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.List;

/**
 * Removes orphaned battle entities (towers, monsters, indicators, arrows) left
 * in an arena world by an interrupted/older cleanup.
 *
 * <p>All entities spawned by this plugin in battle are either invulnerable
 * persistent {@link Mob}s, invulnerable {@link ArmorStand}s, or projectiles.
 * Normal map decorations are not invulnerable+persistent. The sweep is limited
 * to the arena footprint around the configured track spawns and is only run
 * while no other game uses that world.</p>
 */
public final class ArenaBattlefieldCleaner {

    /** Horizontal radius around each track spawn that covers lanes and tower pads. */
    private static final double RADIUS = 96.0;
    private static final double VERTICAL_RADIUS = 80.0;

    private ArenaBattlefieldCleaner() {
    }

    /**
     * Removes stale battle entities in every loaded arena world. Called once on
     * plugin startup, before any game exists, so even entities leaked by an
     * older jar and saved into the world are removed.
     */
    public static int cleanupAllArenas(JavaPlugin plugin, GameManager gameManager) {
        int removed = 0;
        for (String arenaName : gameManager.getAllArenas()) {
            try {
                FileConfiguration cfg = CustomConfig.getFileConfiguration(arenaName);
                for (ArenaSlot slot : ArenaWorlds.slotsFor(plugin, arenaName)) {
                    World world = plugin.getServer().getWorld(slot.worldName());
                    if (world == null) continue;
                    List<Location> centers = readTrackSpawns(cfg, world);
                    if (centers.isEmpty()) continue;
                    int n = cleanupNear(plugin, world, centers, arenaName);
                    plugin.getLogger().info("Startup battlefield sweep for '" + arenaName
                            + "' slot '" + slot.slotId() + "' (" + slot.worldName() + ") removed "
                            + n + " stale battle entities.");
                    removed += n;
                }
            } catch (RuntimeException ex) {
                plugin.getLogger().warning("Startup battlefield sweep failed for '"
                        + arenaName + "': " + ex);
            }
        }
        return removed;
    }

    private static List<Location> readTrackSpawns(FileConfiguration cfg, World world) {
        List<Location> centers = new ArrayList<>();
        List<?> raw = cfg.getList("trackSpawns");
        if (raw == null) return centers;
        for (Object entry : raw) {
            if (!(entry instanceof List<?> coords) || coords.size() != 3) continue;
            try {
                centers.add(new Location(world,
                        ((Number) coords.get(0)).doubleValue(),
                        ((Number) coords.get(1)).doubleValue(),
                        ((Number) coords.get(2)).doubleValue()));
            } catch (ClassCastException ignored) {
                // Malformed arena entry is validated elsewhere; skip it here.
            }
        }
        return centers;
    }

    private static int cleanupNear(JavaPlugin plugin, World world, List<Location> centers, String arenaName) {
        int removed = 0;
        for (Entity entity : new ArrayList<>(world.getEntities())) {
            if (entity instanceof Player || !entity.isValid()) continue;
            if (!isBattleEntity(entity)) continue;
            Location location = entity.getLocation();
            if (!nearAnyTrack(location, world, centers)) continue;
            try {
                entity.remove();
                removed++;
            } catch (RuntimeException ex) {
                plugin.getLogger().warning("Could not remove stale battle entity near "
                        + location + " in '" + arenaName + "': " + ex);
            }
        }
        return removed;
    }

    /**
     * Sweeps just the given arena footprint. Used before a new preparation
     * phase starts; callers must first make sure no other live game shares the
     * world.
     */
    public static int cleanupArena(JavaPlugin plugin, World world, List<Location> centers, String arenaName) {
        return cleanupNear(plugin, world, centers, arenaName);
    }

    private static boolean isBattleEntity(Entity entity) {
        // Temporary skill displays (e.g. the 3x3 Cosmic Anomaly portal tiles).
        if (entity instanceof Display) return true;
        if (entity instanceof ArmorStand) {
            // Upgrade labels, Guardian/Tesla prestige stands and kill displays.
            return entity.isInvulnerable();
        }
        if (entity instanceof Mob mob) {
            // Tower mobs and TWMob monsters: invulnerable + persistent.
            return mob.isInvulnerable() && mob.isPersistent();
        }
        // Arrows left in flight when the previous match ended.
        return entity instanceof Projectile;
    }

    private static boolean nearAnyTrack(Location location, World world, List<Location> centers) {
        if (location.getWorld() == null || !location.getWorld().equals(world)) return false;
        for (Location center : centers) {
            if (Math.abs(location.getX() - center.getX()) <= RADIUS
                    && Math.abs(location.getZ() - center.getZ()) <= RADIUS
                    && Math.abs(location.getY() - center.getY()) <= VERTICAL_RADIUS) {
                return true;
            }
        }
        return false;
    }
}
