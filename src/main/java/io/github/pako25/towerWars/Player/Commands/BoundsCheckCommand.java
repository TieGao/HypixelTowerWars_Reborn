package io.github.pako25.towerWars.Player.Commands;

import io.github.pako25.towerWars.Arena.TrackBoundsParser;
import io.github.pako25.towerWars.Arena.TrackPathsParser;
import io.github.pako25.towerWars.config.CustomConfig;
import io.github.pako25.towerWars.lang.Lang;
import net.kyori.adventure.text.Component;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;

import java.util.List;

/**
 * Read-only diagnostic for tower-placement bounds, usable from the console.
 *
 * MainCommand refuses every non-player sender, so the console can never run
 * /towerwars and there was no way to check an arena's bounds without two clients
 * actually starting a game. This subcommand exists so the generated config can be
 * verified on a live server with nobody connected.
 *
 * It prints, per lane, the resolved rectangle in relative and absolute
 * coordinates, the source it came from (perLane vs shared fallback), and how many
 * tower pads the rectangle actually contains in the loaded world. That last
 * number is the whole question: a shared rectangle on a mirrored map leaves most
 * pads outside the bounds, so the count collapses to nearly zero.
 */
public final class BoundsCheckCommand {

    private BoundsCheckCommand() {
    }

    public static void run(CommandSender sender, String arenaName) {
        FileConfiguration config;
        try {
            config = CustomConfig.getFileConfiguration(arenaName);
        } catch (RuntimeException ex) {
            sender.sendMessage(Lang.c(sender, "bounds.unknown_arena", arenaName));
            return;
        }
        if (config == null) {
            sender.sendMessage(Lang.c(sender, "bounds.not_loaded", arenaName));
            return;
        }

        String worldName = config.getString("worldName");
        List<?> spawnsRaw = config.getList("trackSpawns");
        List<?> perLaneRaw = config.getList("trackBoundsPerLane");
        List<?> sharedRaw = config.getList("trackBounds");
        List<?> pathsPerLaneRaw = config.getList("pathsPerLane");

        Component perLaneSummary = perLaneRaw == null
                ? Lang.c(sender, "bounds.absent")
                : Lang.c(sender, "bounds.lanes", perLaneRaw.size());
        Component sharedSummary = sharedRaw == null
                ? Lang.c(sender, "bounds.absent")
                : Lang.c(sender, "bounds.present");
        Component pathsPerLaneSummary = pathsPerLaneRaw == null
                ? Lang.c(sender, "bounds.absent")
                : Lang.c(sender, "bounds.lanes", pathsPerLaneRaw.size());

        sender.sendMessage(Lang.c(sender, "bounds.header", arenaName));
        sender.sendMessage(Lang.c(sender, "bounds.summary",
                String.valueOf(worldName),
                spawnsRaw == null ? 0 : spawnsRaw.size(),
                perLaneSummary,
                sharedSummary,
                pathsPerLaneSummary));

        if (spawnsRaw == null || spawnsRaw.isEmpty()) {
            sender.sendMessage(Lang.c(sender, "bounds.fail_no_track_spawns"));
            return;
        }

        int[][] sharedRect = TrackBoundsParser.parseRect(sharedRaw);
        List<List<int[]>> sharedPaths = TrackPathsParser.parsePaths(config.getList("paths"));
        String towerMaterial = config.getString("towerPlaceMaterial", "GRASS_BLOCK");
        World world = sender.getServer().getWorld(worldName);
        if (world == null) {
            sender.sendMessage(Lang.c(sender, "bounds.warn_world_not_loaded", String.valueOf(worldName)));
        }

        int failing = 0;
        int lanes = spawnsRaw.size();
        for (int lane = 0; lane < lanes; lane++) {
            if (!(spawnsRaw.get(lane) instanceof List<?> spawnCoords) || spawnCoords.size() != 3) {
                sender.sendMessage(Lang.c(sender, "bounds.lane_unreadable_spawn", lane));
                failing++;
                continue;
            }
            int sx = (int) spawnCoords.get(0);
            int sy = (int) spawnCoords.get(1);
            int sz = (int) spawnCoords.get(2);

            int[][] rect = null;
            Component source = Lang.c(sender, "bounds.source.shared");
            if (perLaneRaw != null && lane < perLaneRaw.size()
                    && perLaneRaw.get(lane) instanceof List<?> laneRaw) {
                int[][] parsed = TrackBoundsParser.parseRect(laneRaw);
                if (parsed != null) {
                    rect = parsed;
                    source = Lang.c(sender, "bounds.source.per_lane", lane);
                } else {
                    source = Lang.c(sender, "bounds.source.shared_invalid", lane);
                }
            } else if (perLaneRaw != null) {
                source = Lang.c(sender, "bounds.source.shared_missing", lane);
            }
            if (rect == null) {
                rect = sharedRect;
            }
            if (rect == null) {
                sender.sendMessage(Lang.c(sender, "bounds.lane_no_bounds", lane));
                failing++;
                continue;
            }

            int minX = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE;
            int minZ = Integer.MAX_VALUE, maxZ = Integer.MIN_VALUE;
            for (int[] c : rect) {
                minX = Math.min(minX, c[0]);
                maxX = Math.max(maxX, c[0]);
                minZ = Math.min(minZ, c[2]);
                maxZ = Math.max(maxZ, c[2]);
            }

            // Path provenance and shape: this is what proves pathsPerLane was
            // picked up correctly when there is no client to playtest with.
            List<List<int[]>> lanePaths = null;
            Component pathSource = Lang.c(sender, "bounds.source.shared");
            if (pathsPerLaneRaw != null) {
                if (lane < pathsPerLaneRaw.size() && pathsPerLaneRaw.get(lane) instanceof List<?> lanePathsRaw) {
                    lanePaths = TrackPathsParser.parsePaths(lanePathsRaw);
                    pathSource = lanePaths != null
                            ? Lang.c(sender, "bounds.source.per_lane", lane)
                            : Lang.c(sender, "bounds.source.shared_invalid", lane);
                } else {
                    pathSource = Lang.c(sender, "bounds.source.shared_missing", lane);
                }
            }
            if (lanePaths == null) {
                lanePaths = sharedPaths;
            }

            Component line = Lang.c(sender, "bounds.lane_line",
                    lane,
                    sx + "," + sy + "," + sz,
                    minX, maxX, minZ, maxZ,
                    sx + minX, sx + maxX, sz + minZ, sz + maxZ,
                    source, pathSource);

            if (lanePaths == null) {
                line = line.append(Lang.c(sender, "bounds.path_none"));
            } else {
                int[] nodeCounts = TrackPathsParser.nodeCounts(lanePaths);
                StringBuilder nodes = new StringBuilder("[");
                for (int i = 0; i < nodeCounts.length; i++) {
                    if (i > 0) nodes.append(',');
                    nodes.append(nodeCounts[i]);
                }
                nodes.append(']');
                List<int[]> firstPath = lanePaths.get(0);
                int[] first = firstPath.get(0);
                int[] last = firstPath.get(firstPath.size() - 1);
                line = line.append(Lang.c(sender, "bounds.path_detail",
                        lanePaths.size(), nodes,
                        first[0] + "," + first[1] + "," + first[2],
                        last[0] + "," + last[1] + "," + last[2]));
            }

            if (world != null) {
                long cells = io.github.pako25.towerWars.domain.arena.BoundsBudget.cellCount(minX, maxX, minZ, maxZ);
                int chunkX0 = (sx + minX) >> 4, chunkX1 = (sx + maxX) >> 4;
                int chunkZ0 = (sz + minZ) >> 4, chunkZ1 = (sz + maxZ) >> 4;
                if (cells > 0
                        && io.github.pako25.towerWars.domain.arena.BoundsBudget.withinAreaBudget(minX, maxX, minZ, maxZ)
                        && io.github.pako25.towerWars.domain.arena.BoundsBudget.withinChunkBudget(
                                chunkX0, chunkX1, chunkZ0, chunkZ1)) {
                    // getBlockAt() loads chunks lazily, which is fast in a warm world
                    // but can block the main thread for seconds on a cold one (and
                    // this ran with the whole arena cold: 13s with no output).
                    // Force-load the footprint once, then scan; report the count and
                    // the time it took so a slow map is visible instead of silent.
                    long t0 = System.currentTimeMillis();
                    for (int cx = chunkX0; cx <= chunkX1; cx++) {
                        for (int cz = chunkZ0; cz <= chunkZ1; cz++) {
                            world.getChunkAt(cx, cz);
                        }
                    }
                    int pads = 0;
                    for (int z = sz + minZ; z <= sz + maxZ; z++) {
                        for (int x = sx + minX; x <= sx + maxX; x++) {
                            // The plugin only compares X and Z, so pads may sit a few
                            // layers above the road; scan a small band.
                            for (int y = sy - 1; y <= sy + 4; y++) {
                                if (world.getBlockAt(x, y, z).getType().name().equalsIgnoreCase(towerMaterial)) {
                                    pads++;
                                    break;
                                }
                            }
                        }
                    }
                    long ms = System.currentTimeMillis() - t0;
                    line = line.append(Lang.c(sender, "bounds.pads", pads, ms));
                    if (pads == 0) {
                        line = line.append(Lang.c(sender, "bounds.pads_fail", towerMaterial));
                        failing++;
                    }
                } else {
                    line = line.append(Lang.c(sender, "bounds.pads_skipped"));
                }
            }
            sender.sendMessage(line);
        }

        sender.sendMessage(failing == 0
                ? Lang.c(sender, "bounds.result_passed", lanes)
                : Lang.c(sender, "bounds.result_failed", failing, lanes));
    }
}
