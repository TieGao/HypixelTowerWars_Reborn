package io.github.pako25.towerWars.arena;

import io.github.pako25.towerWars.arena.MobData.MobBuilder;
import io.github.pako25.towerWars.arena.MobData.MobState;
import io.github.pako25.towerWars.arena.MobData.MobStates;
import io.github.pako25.towerWars.audio.GameSounds;
import io.github.pako25.towerWars.audio.SoundCue;
import io.github.pako25.towerWars.config.CustomConfig;
import io.github.pako25.towerWars.game.Game;
import io.github.pako25.towerWars.player.Sidebar;
import io.github.pako25.towerWars.player.TWPlayer;
import io.github.pako25.towerWars.config.Settings;
import io.github.pako25.towerWars.companion.CompanionTowerPlacement;
import io.github.pako25.towerWars.domain.mode.RoundResetRules;
import io.github.pako25.towerWars.domain.mode.StealLifeCompensationRules;
import io.github.pako25.towerWars.application.event.GameEvents;
import io.github.pako25.towerWars.tower.Tower;
import io.github.pako25.towerWars.tower.TowerType;
import io.github.pako25.towerWars.player.DisplayNames;
import io.github.pako25.towerWars.lang.Lang;
import io.github.pako25.towerWars.team.TeamMode;
import io.github.pako25.towerWars.team.TeamRules;
import io.github.pako25.towerWars.team.TeamState;
import io.github.pako25.towerWars.util.RefundPolicy;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Vector;

import java.util.*;


public class Track {
    private final int maxTowers = Settings.getInt("game.max_towers_per_lane");
    private final Location trackSpawn;
    /** Optional arena {@code playerSpawn: [x, y, z]}; null = legacy trackSpawn + 2. */
    private final Location playerSpawn;
    private final Map<io.github.pako25.towerWars.domain.ownership.BlockKey, Tower> placedTowers = new HashMap<>();
    /** Cached tower-pad locations of this lane; built lazily on the first companion decision. */
    private List<Location> towerSpotCache;
    /** Cached points sampled along every configured monster path for companion placement. */
    private List<CompanionTowerPlacement.Point> towerRouteSampleCache;

    private static io.github.pako25.towerWars.domain.ownership.BlockKey key(Location location) {
        return io.github.pako25.towerWars.infrastructure.ownership.BlockKeys.of(location);
    }
    private final ArrayList<ArrayList<Vector>> paths = new ArrayList<>();
    private final Set<TWMob> activeMobs = new HashSet<>();
    private final MobQueue mobQueue = new MobQueue();
    private final List<ArmorStand> mobKillDisplays = new ArrayList<>();
    private final MobStates mobStates = new MobStates();
    private final Plugin plugin;
    /** All players sharing this lane/team. Solo is a one-member list. */
    private final List<TWPlayer> members;
    /** Shared gold/income pool of this lane/team (one instance per track). */
    private final TeamState teamState;
    private final TeamMode mode;
    private final Game game;
    private final UUID uuid = UUID.randomUUID();
    private final Vector[] trackBounds = new Vector[4];
    private final String arenaName;
    private final NamedTextColor color;
    /** Which config section this lane's paths came from: shared or perLane[index]. */
    private String pathSource = "unknown";
    private int lives = RoundResetRules.initialLives(Settings.getInt("game.lives"));
    /** True while this lane can still tick, place towers and win the round. */
    private boolean alive = true;
    /**
     * True once every member still attached to this lane has had its session
     * settled exactly once (gameEnd / enterSpectator / abortGame). Multi-round
     * round eliminations deliberately leave this false so players stay in the
     * match and can be revived for the next round.
     */
    private boolean membersSettled = false;
    /** Full-price tower sales already used by this lane this game. */
    private int fullPriceSalesUsed = 0;
    /** Round-robin cursor for lanes with more than one path (Imperial). */
    private int nextPathIndex = 0;

    /**
     * Index of this track among the arena's tracks, in the order the arena lists
     * its trackSpawns. Needed because per-lane bounds are selected by that index.
     */
    private final int trackIndex;

    public Track(Location trackSpawn, Plugin plugin, TWPlayer twPlayer, Game game, String arenaName, NamedTextColor color) {
        this(trackSpawn, plugin, twPlayer, game, arenaName, color, -1);
    }

    public Track(Location trackSpawn, Plugin plugin, TWPlayer twPlayer, Game game, String arenaName, NamedTextColor color, int trackIndex) {
        this(trackSpawn, plugin, List.of(twPlayer), game, arenaName, color, trackIndex);
    }

    /**
     * Team-aware constructor: one Track is one lane = one team. Solo games pass
     * a one-element member list; team games pass all players of that team.
     * Shared gold/income are initialised exactly once here (per team), never
     * per member.
     */
    public Track(Location trackSpawn, Plugin plugin, List<TWPlayer> members, Game game, String arenaName, NamedTextColor color, int trackIndex) {
        if (members == null) members = List.of();
        // Companion lanes have no TWPlayer at all: they are driven by
        // CompanionLane and still need a normal Track with its own economy.
        this.trackSpawn = trackSpawn;
        this.plugin = plugin;
        this.members = new ArrayList<>(members);
        this.arenaName = arenaName;
        this.game = game;
        this.color = color;
        this.trackIndex = trackIndex;
        this.mode = game.getMode();
        this.teamState = new TeamState(
                TeamRules.startingGold(mode, Settings.getInt("game.starting_gold"), Settings.getInt("teams.starting_gold")),
                TeamRules.startingIncome(mode, Settings.getInt("game.starting_income"), Settings.getInt("teams.starting_income")));
        this.teamState.setStock(TeamRules.startingStock(mode,
                Settings.getInt("game.starting_stock"), Settings.getInt("teams.starting_stock")));
        this.playerSpawn = loadPlayerSpawn();
        loadBounds();
        loadPaths();
    }

    /**
     * Reads the optional {@code playerSpawn: [x, y, z]} arena field. It holds
     * absolute world coordinates (not an offset from trackSpawn). Missing or
     * malformed values fall back to the legacy {@code trackSpawn + 2} behaviour
     * by returning null.
     */
    private Location loadPlayerSpawn() {
        FileConfiguration config = CustomConfig.getFileConfiguration(arenaName);
        List<?> raw = config.getList("playerSpawn");
        if (raw == null) return null;
        if (raw.size() != 3
                || !(raw.get(0) instanceof Number)
                || !(raw.get(1) instanceof Number)
                || !(raw.get(2) instanceof Number)) {
            plugin.getLogger().warning("Arena '" + arenaName + "': invalid 'playerSpawn' (expected [x, y, z]); "
                    + "falling back to track spawn + 2.");
            return null;
        }
        World world = trackSpawn.getWorld();
        if (world == null) return null;
        return new Location(world,
                ((Number) raw.get(0)).doubleValue(),
                ((Number) raw.get(1)).doubleValue(),
                ((Number) raw.get(2)).doubleValue());
    }

    public void gameStart() {
        for (TWPlayer member : members) {
            member.gameStart(this, game);
        }
    }

    /**
     * Loads the tower-placement rectangle for this lane.
     *
     * The arena file may carry either:
     *
     *   trackBounds:            one rectangle, shared by all six lanes (legacy)
     *   trackBoundsPerLane:     one rectangle per lane, indexed like trackSpawns
     *
     * The shared form is only correct when every lane is a pure translation of
     * the others. Real Hypixel maps are not: Battlehold's upper and lower rows
     * are mirrored, so a single rectangle leaves most of the lower row's grass
     * pads unreachable (measured: 181 of 193 per lane). trackBoundsPerLane fixes
     * that; the legacy key keeps every existing arena working unchanged.
     */
    private void loadBounds() {
        FileConfiguration config = CustomConfig.getFileConfiguration(arenaName);

        String problem = null;
        if (config.getList("trackBoundsPerLane") != null) {
            problem = tryLoadPerLaneBounds(config.getList("trackBoundsPerLane"));
            if (problem == null) {
                return;
            }
            plugin.getLogger().warning(problem + "; falling back to shared trackBounds.");
        }

        List<?> boundsRaw = config.getList("trackBounds");
        if (boundsRaw == null) throw new IllegalStateException("Missing 'trackBounds' section in arena config.");

        Vector[] shared = parseRect(boundsRaw);
        if (shared == null) {
            throw new IllegalStateException("Invalid 'trackBounds' section in " + arenaName + ".yml");
        }
        System.arraycopy(shared, 0, trackBounds, 0, trackBounds.length);
    }

    /**
     * Applies trackBoundsPerLane[trackIndex] to this track's bounds.
     *
     * @return null on success, otherwise a human-readable reason for the fallback
     */
    private String tryLoadPerLaneBounds(List<?> perLane) {
        if (perLane.isEmpty()) return "trackBoundsPerLane is empty";
        if (trackIndex < 0 || trackIndex >= perLane.size()) {
            return "trackBoundsPerLane has " + perLane.size()
                    + " entries but this track has index " + trackIndex;
        }
        if (!(perLane.get(trackIndex) instanceof List<?> laneBounds)) {
            return "trackBoundsPerLane[" + trackIndex + "] is not a list";
        }
        Vector[] parsed = parseRect(laneBounds);
        if (parsed == null) {
            return "trackBoundsPerLane[" + trackIndex + "] is not " + trackBounds.length
                    + " valid [x, y, z] points";
        }
        System.arraycopy(parsed, 0, trackBounds, 0, trackBounds.length);
        return null;
    }

    /**
     * Parses a list of exactly four [x, y, z] integer lists into a rectangle.
     * Thin wrapper over TrackBoundsParser, which stays free of Bukkit types so it
     * can be unit tested.
     */
    private static Vector[] parseRect(List<?> raw) {
        int[][] coords = TrackBoundsParser.parseRect(raw);
        if (coords == null) return null;
        Vector[] out = new Vector[coords.length];
        for (int i = 0; i < coords.length; i++) {
            out[i] = new Vector(coords[i][0], coords[i][1], coords[i][2]);
        }
        return out;
    }

    /**
     * Loads this lane's paths.
     *
     * Real Hypixel maps do not use the same path on all six lanes: the lanes are
     * mirrored/rotated, so each one has its own spawn gate and route. The arena
     * file may therefore carry either:
     *
     *   paths:          one path list shared by every lane (legacy)
     *   pathsPerLane:   one path list per lane, indexed like trackSpawns
     *
     * Per-lane paths win when present and valid; otherwise the legacy shared
     * section is used exactly as before, with a warning naming the problem.
     */
    private void loadPaths() {
        FileConfiguration config = CustomConfig.getFileConfiguration(arenaName);

        String perLaneProblem = null;
        List<?> perLaneRaw = config.getList("pathsPerLane");
        if (perLaneRaw != null) {
            perLaneProblem = tryLoadPerLanePaths(perLaneRaw);
            if (perLaneProblem == null) {
                return;
            }
            plugin.getLogger().warning("Arena '" + arenaName + "' lane " + trackIndex + ": "
                    + perLaneProblem + "; falling back to shared 'paths'.");
        }

        List<?> rawPaths = config.getList("paths");
        if (rawPaths == null) {
            String detail = perLaneRaw == null
                    ? "Missing 'paths' section in " + arenaName + ".yml and no 'pathsPerLane' section"
                    : "Missing 'paths' section in " + arenaName + ".yml and pathsPerLane is unusable: "
                    + perLaneProblem;
            throw new IllegalStateException(detail);
        }

        loadSharedPaths(rawPaths);
    }

    /**
     * Applies pathsPerLane[trackIndex] to this track's paths.
     *
     * @return null on success, otherwise a human-readable reason for the fallback
     */
    private String tryLoadPerLanePaths(List<?> perLaneRaw) {
        if (perLaneRaw.isEmpty()) return "pathsPerLane is empty";
        if (trackIndex < 0 || trackIndex >= perLaneRaw.size()) {
            return "pathsPerLane has " + perLaneRaw.size()
                    + " entries but this track has index " + trackIndex;
        }
        if (!(perLaneRaw.get(trackIndex) instanceof List<?> laneRaw)) {
            return "pathsPerLane[" + trackIndex + "] is not a list";
        }

        List<List<int[]>> parsed = TrackPathsParser.parsePaths(laneRaw);
        if (parsed == null) {
            return "pathsPerLane[" + trackIndex + "] has no valid paths"
                    + " (each path needs at least 2 [x, y, z] waypoints)";
        }

        for (List<int[]> path : parsed) {
            ArrayList<Vector> converted = new ArrayList<>(path.size());
            for (int[] point : path) {
                converted.add(new Vector(point[0], point[1], point[2]));
            }
            paths.add(converted);
        }
        pathSource = "perLane[" + trackIndex + "]";
        return null;
    }

    /**
     * The legacy parser. Kept byte-for-byte compatible with the old behaviour:
     * malformed entries are warned about and skipped, never fatal.
     */
    private void loadSharedPaths(List<?> rawPaths) {
        for (Object rawPathObj : rawPaths) {
            if (!(rawPathObj instanceof List<?> rawPathList)) {
                plugin.getLogger().warning("Invalid path entry, skipping: " + rawPathObj);
                continue;
            }

            ArrayList<Vector> path = new ArrayList<>();
            for (Object coordObj : rawPathList) {
                if (!(coordObj instanceof List<?> coordList) || coordList.size() != 3) {
                    plugin.getLogger().warning("  Invalid coordinate, skipping: " + coordObj);
                    continue;
                }

                path.add(new Vector((int) coordList.get(0), (int) coordList.get(1), (int) coordList.get(2)));
            }

            if (!path.isEmpty()) {
                paths.add(path);
            }
        }
        if (paths.isEmpty()) {
            throw new IllegalStateException("Invalid 'paths' section in " + arenaName
                    + ".yml: no usable path found (and no valid pathsPerLane entry for lane " + trackIndex + ")");
        }
        pathSource = "shared";
    }

    public void summonMob(MobType mobType, MobSummoner summoner) {
        int index = nextPathIndexFor(mobType);
        ArrayList<Vector> path = paths.get(index);

        TWMob mob = MobBuilder.buildMob(this, path, mobType, summoner);
        mobQueue.add(mob);
    }

    /**
     * Picks a path for a summoned mob.
     *
     * The original game alternates between a lane's routes: "Each consecutive
     * monster purchase by a player will spawn a monster in one of these lanes
     * in an alternating pattern" (Full Guide, Imperial). Imperial is the only
     * map with two paths per lane, so a round-robin cursor reproduces that; a
     * lane with a single path always returns index 0.
     */
    private int nextPathIndexFor(MobType mobType) {
        if (paths.isEmpty()) {
            throw new IllegalStateException("Arena '" + arenaName + "' lane " + trackIndex
                    + " has no paths; cannot summon " + mobType);
        }
        int index = Math.floorMod(nextPathIndex, paths.size());
        nextPathIndex = Math.floorMod(nextPathIndex + 1, paths.size());
        return index;
    }

    public void summonMob(MobType mobType, ArrayList<Vector> customPath, MobSummoner summoner) {
        TWMob mob = MobBuilder.buildMob(this, customPath, mobType, summoner);
        mobQueue.add(mob);
    }

    private void tickMobs() {
        int epochAtStart = game.getRoundEpoch();
        // Snapshot first: mob.tick() can reach the lane exit, which calls
        // loseLive() -> closeTrack(); closeTrack() calls gameEnd() on every
        // active mob and clears the set. Iterating the live set here would
        // throw ConcurrentModificationException on the next iterator step.
        List<TWMob> snapshot;
        synchronized (activeMobs) {
            snapshot = new ArrayList<>(activeMobs);
        }
        boolean fullSecond = game.getTickCounter() % 4 == 0;
        for (TWMob mob : snapshot) {
            // A multi-round reset revives this lane and clears the old mobs
            // mid-loop; the remaining snapshot mobs belong to the previous
            // round and must not take lives from the freshly reset lane.
            if (!alive || game.getRoundEpoch() != epochAtStart) break;
            mob.tick(fullSecond);
        }
        synchronized (activeMobs) {
            activeMobs.removeIf(mob -> !mob.isAlive());
        }
    }

    void loseLive(TWMob cause) {
        lives--;
        UUID summonerTrackUUID = cause.getSummonerTrackUUID();
        NamedTextColor summonerColor = cause.getSummonerColor();
        MobType causeType = cause.getMobType();
        // 0.4: compensate a lower-income thief once per steal event, including
        // Death Rider's two-life steal (one event, one compensation).
        if (summonerTrackUUID != null
                && game.getModeDefinition().rulesetPolicy().stealLifeIncomeCompensation()) {
            Track thief = null;
            for (Track candidate : game.getTrackList()) {
                if (candidate.getUUID().equals(summonerTrackUUID)) {
                    thief = candidate;
                    break;
                }
            }
            if (thief != null) {
                int bonus = StealLifeCompensationRules.compensation(
                        thief.getTeamState().getIncome(), getTeamState().getIncome());
                if (bonus > 0) thief.getTeamState().addIncome(bonus);
            }
        }
        if (cause.getMobType() == MobType.DEATH_RIDER) {
            // 0.4: "Death Rider removes 1 extra life from the player when
            // reaching the end of the path. This extra life is not stolen, so
            // the player will lose 2 lives but you will only gain 1 life."
            lives--;
            if (summonerTrackUUID != null) {
                game.giveLiveToOthers(summonerTrackUUID, color, causeType);
            }
            for (TWPlayer member : members) {
                if (!member.isOnline()) continue;
                Player player = member.getPlayer();
                player.sendMessage(Lang.c(player, "track.lost_two",
                        Sidebar.colorNameComponent(player, summonerColor),
                        DisplayNames.mob(player, causeType, mobFallbackName(causeType))));
            }
        } else {
            if (summonerTrackUUID != null) {
                game.giveLiveToOthers(summonerTrackUUID, color, causeType);
            }
            for (TWPlayer member : members) {
                if (!member.isOnline()) continue;
                Player player = member.getPlayer();
                player.sendMessage(Lang.c(player, "track.gave_one",
                        Sidebar.colorNameComponent(player, summonerColor)));
            }
        }
        // Original player report: losing a life has a sound (missing on 1.16
        // clients). Play it for the whole lane; a double-life Death Rider still
        // produces one cue so it does not double up with the defeat cue.
        playSound(SoundCue.LIFE_LOST);
        if (lives < 1) {
            closeTrack();
        }
    }

    public boolean isLocationInsideTrackBounds(Location location) {
        int[] bounds = getBlockBounds();
        int checkX = location.getBlockX();
        int checkZ = location.getBlockZ();
        return checkX >= bounds[0] && checkX <= bounds[1] && checkZ >= bounds[2] && checkZ <= bounds[3];
    }

    /**
     * Inclusive block bounds of this lane's tower-placement rectangle.
     *
     * @return a fresh {@code [minX, maxX, minZ, maxZ]} array
     */
    public int[] getBlockBounds() {
        int x1 = trackSpawn.clone().add(trackBounds[0]).getBlockX();
        int x2 = trackSpawn.clone().add(trackBounds[1]).getBlockX();
        int x3 = trackSpawn.clone().add(trackBounds[2]).getBlockX();
        int x4 = trackSpawn.clone().add(trackBounds[3]).getBlockX();
        int z1 = trackSpawn.clone().add(trackBounds[0]).getBlockZ();
        int z2 = trackSpawn.clone().add(trackBounds[1]).getBlockZ();
        int z3 = trackSpawn.clone().add(trackBounds[2]).getBlockZ();
        int z4 = trackSpawn.clone().add(trackBounds[3]).getBlockZ();
        int minX = Math.min(Math.min(x1, x2), Math.min(x3, x4));
        int maxX = Math.max(Math.max(x1, x2), Math.max(x3, x4));
        int minZ = Math.min(Math.min(z1, z2), Math.min(z3, z4));
        int maxZ = Math.max(Math.max(z1, z2), Math.max(z3, z4));
        return new int[]{minX, maxX, minZ, maxZ};
    }

    /**
     * Places a tower after validating the whole placement in the domain layer.
     *
     * @return true only when the tower was created and registered; callers
     *         must not charge the player when this returns false
     */
    public boolean placeTower(TowerType towerType, Location location, int level, int prestige) {
        if (!alive) {
            for (TWPlayer member : members) {
                if (!member.isOnline()) continue;
                member.getPlayer().sendMessage(Lang.c(member.getPlayer(), "track.dead"));
            }
            return false;
        }
        if (!canPlaceTower(location)) {
            return false;
        }
        Tower tower = Tower.summonTower(location, towerType, level, prestige, this);
        if (tower != null) {
            placedTowers.put(key(location), tower);
            playSound(SoundCue.TOWER_PLACE);
            return true;
        }
        return false;
    }

    /**
     * True when {@code location} is a legal, free tower spot on this lane.
     * Covers arena/world/bounds/occupancy/limit checks that used to be copied
     * between menu rendering and the interaction listener.
     */
    public boolean canPlaceTower(Location location) {
        if (!alive || location == null || trackSpawn.getWorld() == null) return false;
        if (location.getWorld() == null || !location.getWorld().equals(trackSpawn.getWorld())) return false;
        if (!isLocationInsideTrackBounds(location)) return false;
        if (placedTowers.containsKey(key(location))) return false;
        return hasSpaceLeft();
    }

    /**
     * Buys and places a tower on behalf of the lane itself (companion lanes).
     *
     * <p>The lane's shared gold pool pays and no {@code TWPlayer} is involved:
     * the companion has no inventory, no messages and no player statistics. All
     * placement rules are identical to the player path, and a failed placement
     * refunds the pool in full.</p>
     *
     * @return true only when the tower is standing and paid for
     */
    public boolean placeTowerForLane(TowerType towerType, Location location, int level, int prestige) {
        if (!alive || towerType == null || location == null) return false;
        if (!canPlaceTower(location)) return false;
        int cost = Tower.getTowerBuyCost(towerType, level, prestige);
        if (cost <= 0 || cost == Integer.MAX_VALUE) return false;
        if (!teamState.spend(cost)) return false;
        if (!placeTower(towerType, location, level, prestige)) {
            teamState.addCoin(cost);
            return false;
        }
        return true;
    }

    /**
     * Buys and queues a monster on behalf of the lane itself (companion lanes).
     *
     * <p>Mirrors {@code TWPlayer.summonMobResult}: opening summon protection,
     * gold, stock and the API event all apply, but the payer is the lane's
     * shared pool instead of a player.</p>
     *
     * @return true only when gold/stock were spent and the monster was queued
     */
    public boolean summonMobForLane(MobType mobType, MobSummoner summoner, int cost, int income) {
        if (!alive || mobType == null || summoner == null) return false;
        if (game != null && game.isSummonProtected()) return false;
        if (cost < 0 || cost > teamState.getCoin()) return false;
        boolean infiniteStock = mobType == MobType.DEATH_RIDER;
        if (!infiniteStock && teamState.getStock() < 1) return false;
        if (!GameEvents.fireCancellable(new io.github.pako25.towerWars.api.event.TowerWarsMobSummonEvent(
                summoner.summonerId(), game == null ? uuid : game.getMatchId(), arenaName, uuid,
                mobType.name(), cost, income))) {
            return false;
        }
        if (!infiniteStock && !teamState.spendStock(1)) return false;
        if (!teamState.spend(cost)) {
            if (!infiniteStock) teamState.addStock(1, Settings.getInt("stock.cap"));
            return false;
        }
        teamState.addIncome(income);
        MobState mobState = mobStates.getMobState(mobType);
        if (mobState != null) mobState.incrementSummon();
        game.sendMonstersFrom(uuid, mobType, summoner);
        return true;
    }

    /**
     * Legal, unoccupied tower spots of this lane, ordered from the lane spawn
     * side so a companion builds towards the incoming monsters.
     *
     * <p>Only blocks of the arena's {@code towerPlaceMaterial} are returned,
     * exactly like the player-facing aim check in {@code PlaceTowerListener}.</p>
     */
    public List<Location> findTowerSpots(int limit) {
        List<Location> spots = new ArrayList<>();
        if (limit <= 0 || !alive || trackSpawn.getWorld() == null) return spots;
        World world = trackSpawn.getWorld();
        Material placeMaterial = resolvePlaceMaterial();
        // Without the arena's configured placement block there is no safe spot:
        // accepting any block would let a companion build on the path itself.
        if (placeMaterial == null) return spots;
        int[] bounds = getBlockBounds();
        int baseY = trackSpawn.getBlockY();
        // Spread new towers: require a minimum gap from every existing tower so
        // a lane does not end up with a solid block of identical towers in one
        // corner. When the pad is nearly full the gap shrinks instead of
        // refusing to build at all.
        for (int gap = 4; gap >= 1 && spots.size() < limit; gap--) {
            for (Location candidate : towerSpotCandidates(world, placeMaterial, bounds, baseY)) {
                if (spots.size() >= limit) break;
                if (!canPlaceTower(candidate)) continue;
                if (isTooCloseToExistingTower(candidate, gap)) continue;
                boolean duplicate = false;
                for (Location chosen : spots) {
                    if (chosen.distanceSquared(candidate) < (double) gap * gap) {
                        duplicate = true;
                        break;
                    }
                }
                if (duplicate) continue;
                spots.add(candidate);
            }
        }
        return spots;
    }

    /**
     * Picks a legal, well-placed tower spot for a companion lane.
     *
     * <p>Unlike {@link #findTowerSpots(int)}, which always walks outward from
     * {@code trackSpawn} and therefore clusters towers at one end of the lane,
     * this method scores every legal pad block by how much of the monsters'
     * route the tower's actual range would newly cover (see
     * {@link CompanionTowerPlacement}). Towers therefore spread along the whole
     * path, fill gaps between standing towers and favour bends / parallel legs
     * where one tower can hit the route several times.</p>
     */
    public Location findTowerSpotForCompanion(int towerRange, int minSpacing) {
        if (!alive || trackSpawn.getWorld() == null || !hasSpaceLeft()) return null;
        World world = trackSpawn.getWorld();
        Material placeMaterial = resolvePlaceMaterial();
        if (placeMaterial == null) return null;
        int[] bounds = getBlockBounds();
        int baseY = trackSpawn.getBlockY();

        List<Location> legal = new ArrayList<>();
        List<CompanionTowerPlacement.Point> candidatePoints = new ArrayList<>();
        for (Location candidate : towerSpotCandidates(world, placeMaterial, bounds, baseY)) {
            if (!canPlaceTower(candidate)) continue;
            legal.add(candidate);
            candidatePoints.add(toPlacementPoint(candidate));
        }
        if (legal.isEmpty()) return null;

        List<CompanionTowerPlacement.StandingTower> standing = new ArrayList<>();
        for (Tower tower : placedTowers.values()) {
            if (tower == null || tower.getLocation() == null) continue;
            standing.add(new CompanionTowerPlacement.StandingTower(
                    toPlacementPoint(tower.getLocation()), tower.getRange()));
        }
        int index = CompanionTowerPlacement.chooseIndex(
                candidatePoints, routeSamplePoints(), standing, towerRange, minSpacing);
        if (index >= 0 && index < legal.size()) return legal.get(index);
        // No spot in range of the route (unusual geometry): keep the old safe fallback.
        List<Location> fallback = findTowerSpots(1);
        return fallback.isEmpty() ? null : fallback.get(0);
    }

    private static CompanionTowerPlacement.Point toPlacementPoint(Location location) {
        return new CompanionTowerPlacement.Point(location.getX(), location.getY(), location.getZ());
    }

    /** Uniformly sampled points along every configured monster path, cached per lane. */
    private List<CompanionTowerPlacement.Point> routeSamplePoints() {
        if (towerRouteSampleCache != null) return towerRouteSampleCache;
        List<CompanionTowerPlacement.Point> samples = new ArrayList<>();
        double baseX = trackSpawn.getX();
        double baseY = trackSpawn.getY();
        double baseZ = trackSpawn.getZ();
        for (ArrayList<Vector> path : paths) {
            if (path == null || path.isEmpty()) continue;
            for (int i = 0; i < path.size(); i++) {
                Vector current = path.get(i);
                if (i > 0) {
                    Vector previous = path.get(i - 1);
                    double dx = current.getX() - previous.getX();
                    double dy = current.getY() - previous.getY();
                    double dz = current.getZ() - previous.getZ();
                    double length = Math.sqrt(dx * dx + dy * dy + dz * dz);
                    int steps = Math.max(0, (int) Math.floor(length));
                    for (int step = 1; step < steps; step++) {
                        double t = (double) step / (double) steps;
                        samples.add(new CompanionTowerPlacement.Point(
                                baseX + previous.getX() + dx * t,
                                baseY + previous.getY() + dy * t,
                                baseZ + previous.getZ() + dz * t));
                    }
                }
                samples.add(new CompanionTowerPlacement.Point(
                        baseX + current.getX(), baseY + current.getY(), baseZ + current.getZ()));
            }
        }
        towerRouteSampleCache = List.copyOf(samples);
        return towerRouteSampleCache;
    }

    /** True when an already placed tower stands within {@code gap} blocks (horizontally). */
    private boolean isTooCloseToExistingTower(Location candidate, int gap) {
        double min = (double) gap * gap;
        for (Tower tower : placedTowers.values()) {
            Location existing = tower.getLocation();
            double dx = existing.getX() - candidate.getX();
            double dz = existing.getZ() - candidate.getZ();
            if (dx * dx + dz * dz < min) return true;
        }
        return false;
    }

    /**
     * Cached placement-pad positions of this lane (world, material and bounds
     * are immutable for the lifetime of a Track), so a companion decision does
     * not rescan thousands of blocks every second.
     */
    private List<Location> towerSpotCandidates(World world, Material placeMaterial, int[] bounds, int baseY) {
        List<Location> cached = towerSpotCache;
        if (cached != null) return cached;
        List<Location> found = new ArrayList<>();
        for (int x = bounds[0]; x <= bounds[1]; x++) {
            for (int z = bounds[2]; z <= bounds[3]; z++) {
                for (int y = baseY - 3; y <= baseY + 8; y++) {
                    Location candidate = new Location(world, x, y, z);
                    if (candidate.getBlock().getType() != placeMaterial) continue;
                    found.add(candidate);
                }
            }
        }
        // Build outwards from the lane spawn instead of from the rectangle's
        // corner, so companions spread their towers along the visible pad
        // instead of stacking several on adjacent blocks in one corner.
        found.sort(java.util.Comparator
                .comparingDouble((Location location) -> location.distanceSquared(trackSpawn))
                .thenComparingDouble(Location::getX)
                .thenComparingDouble(Location::getZ));
        towerSpotCache = found;
        return found;
    }

    private Material resolvePlaceMaterial() {
        try {
            return game == null ? null : game.getTowerPlaceMaterial();
        } catch (RuntimeException ex) {
            return null;
        }
    }

    /** True when {@code tower} is still the live registered tower at its location. */
    public boolean isTowerActive(Tower tower) {
        if (tower == null) return false;
        return placedTowers.get(key(tower.getLocation())) == tower && !tower.isSold();
    }

    /**
     * Aborts this lane without win/loss accounting. Used when a match failed
     * to start or hit an internal error: every member whose session was not
     * settled yet is released and all battlefield entities are removed, but no
     * stats or result title are written.
     *
     * <p>Also settles lanes that were only eliminated for the current round in
     * a multi-round match (alive=false but players still attached).</p>
     */
    public void abort() {
        alive = false;
        if (!membersSettled) {
            membersSettled = true;
            for (TWPlayer member : new ArrayList<>(members)) {
                try {
                    member.abortGame();
                } catch (RuntimeException ex) {
                    plugin.getLogger().warning("Player abort cleanup failed in '" + arenaName + "': " + ex);
                }
            }
        }
        cleanupBattlefield();
    }

    public void tickTrack() {
        if (!alive) return;
        int epochAtStart = game.getRoundEpoch();
        synchronized (activeMobs) {
            activeMobs.addAll(mobQueue.tick());
        }
        tickMobs();
        // tickMobs() can close this lane (the last mob just reached the exit).
        // In a multi-round match that may also reset and revive it for the next
        // round within the same tick; everything below assumes the same round
        // and a live lane, so stop when the round changed or the lane died.
        if (!alive || game.getRoundEpoch() != epochAtStart) return;
        boolean noMobs = activeMobs.isEmpty();
        for (Map.Entry<io.github.pako25.towerWars.domain.ownership.BlockKey, Tower> entry : placedTowers.entrySet()) {
            Tower tower = entry.getValue();
            Location location = tower.getLocation();
            if (tower instanceof io.github.pako25.towerWars.content.tower.SupportTower support) {
                support.buffTowers();
                continue;
            }
            if (tower.isOnCooldown() || noMobs) continue;
            Set<TWMob> mobSet = getMobsInRange(location, tower.getRange());
            if (mobSet.isEmpty()) {
                if (tower instanceof io.github.pako25.towerWars.content.tower.EmptyRangeTower empty) {
                    empty.nothingInRange();
                }
                continue;
            }
            tower.attackMobs(mobSet);
        }
        if (game.getTickCounter() % 4 == 0) {
            boolean sharedStock = game.getModeDefinition().rulesetPolicy().sharedStock();
            if (sharedStock) {
                // One shared pool per lane: refill it once, not once per member.
                if (!members.isEmpty()) members.get(0).increaseStock();
                else refillTeamStock();
                for (TWPlayer member : members) member.updateSidebar(false);
            } else {
                // Legacy/0.3: every member owns and refills a personal stock.
                for (TWPlayer member : members) {
                    member.increaseStock();
                    member.updateSidebar(false);
                }
                // A companion lane has no member to own a personal stock, so it
                // always refills the shared pool instead.
                if (members.isEmpty()) refillTeamStock();
            }
        }
        Iterator<ArmorStand> iterator = mobKillDisplays.iterator();
        while (iterator.hasNext()) {
            ArmorStand killDisplay = iterator.next();
            if (killDisplay.getTicksLived() > 20) {
                killDisplay.remove();
                iterator.remove();
            }
        }
    }

    /**
     * Refills this lane's shared stock pool for a lane without players
     * (companion lane). Uses the same formula as {@code TWPlayer.increaseStock}
     * so the pace stays identical to a manned lane.
     */
    public void refillTeamStock() {
        if (game == null || teamState == null) return;
        int cap = Settings.getInt("stock.cap");
        int perSecond = Settings.getInt("stock.refill_per_second");
        int speedupEverySeconds = Math.max(1, Settings.getInt("stock.refill_speedup_every_seconds"));
        int eliminationBonus = Settings.getInt("stock.refill_elimination_bonus");
        int maxPerTick = Settings.getInt("stock.refill_max_per_tick");
        int amount = perSecond
                + (game.getTickCounter() / (speedupEverySeconds * 4))
                + game.getRoundEliminations() * eliminationBonus;
        amount = Math.min(amount, maxPerTick);
        teamState.addStock(amount, cap);
    }

    public Set<TWMob> getMobsInRange(Location location, int range) {
        Set<TWMob> mobSet = new HashSet<>();
        for (TWMob mob : activeMobs) {
            if (mob.isAlive() && mob.getLocation().distanceSquared(location) <= range * range) {
                mobSet.add(mob);
            }
        }
        return mobSet;
    }

    public boolean isBlockOccupiedByTower(Location targetBlock) {
        return placedTowers.containsKey(key(targetBlock));
    }

    public void cleanupSoldTower(Tower tower) {
        // Ownership-safe removal first: two menus selling the same tower, or a
        // stale menu pointing at a tower that was already replaced, must never
        // refund twice or delete the new tower registered at that location.
        if (!placedTowers.remove(key(tower.getLocation()), tower)) {
            return;
        }
        // Only a tower the player sells while the lane is still alive is
        // refunded. closeTrack() sets alive=false before selling every tower,
        // so towers torn down when a lane dies / the game ends pay nothing.
        if (alive) {
            int cost = tower.getCost();
            boolean fullPrice = RefundPolicy.canFullPrice(
                    Settings.getBoolean("economy.sell_full_price_enabled"),
                    tower.getPlacedTick(),
                    game.getTickCounter(),
                    Settings.getInt("economy.sell_full_price_window_seconds"),
                    4,
                    fullPriceSalesUsed,
                    Settings.getInt("economy.sell_full_price_uses_per_game"));
            if (fullPrice) {
                fullPriceSalesUsed++;
                teamState.addCoin(cost);
            } else {
                teamState.addCoin(RefundPolicy.refund(cost, false, Settings.getDouble("economy.sell_refund_ratio")));
            }
        }
        // closeTrack() mass-sells every tower after alive=false, so only a
        // deliberate in-game sale clicks here.
        if (alive) playSound(SoundCue.TOWER_SELL);
    }

    /**
     * Refund the player would receive if this tower were sold right now, using
     * exactly the same rules as {@link #cleanupSoldTower(Tower)} without
     * changing any state. Used by the cancellable sell event.
     */
    public int previewRefund(Tower tower) {
        if (tower == null || game == null) return 0;
        boolean fullPrice = RefundPolicy.canFullPrice(
                Settings.getBoolean("economy.sell_full_price_enabled"),
                tower.getPlacedTick(),
                game.getTickCounter(),
                Settings.getInt("economy.sell_full_price_window_seconds"),
                4,
                fullPriceSalesUsed,
                Settings.getInt("economy.sell_full_price_uses_per_game"));
        return RefundPolicy.refund(tower.getCost(), fullPrice,
                Settings.getDouble("economy.sell_refund_ratio"));
    }

    public void closeTrack() {
        closeTrack(null);
    }

    /**
     * Closes this lane for the current round/match. Which of the three exit
     * paths runs depends on the match state:
     *
     * <ol>
     *   <li><b>Round elimination</b> (multi-round, {@code forfeitingPlayer == null}):
     *       the lane is out of this round only. The track stays in the match's
     *       track list with {@code alive=false} and its members stay in the
     *       match - no lobby return, no spectator mode, no snapshot restore.
     *       {@link Game#trackDied(Track, boolean)} records the round and either
     *       revives every remaining lane for the next round or settles the
     *       whole match (crowning the champion by round wins).</li>
     *   <li><b>Forfeit</b> ({@code forfeitingPlayer != null}): the lane leaves
     *       the match for good. The forfeiting player returns to the lobby with
     *       a loss; a lane that was already out of the current round is removed
     *       from the match instead of being revived next round.</li>
     *   <li><b>Legacy teardown / win</b>: single-round elimination (original
     *       spectator behaviour), the single-round last-lane-standing winner,
     *       and bulk teardown via timeout / admin abort keep the original
     *       settlement path.</li>
     * </ol>
     *
     * @param forfeitingPlayer a player who already chose to leave
     *                        ({@code /towerwars leave} or expired reconnect
     *                        grace) and must therefore go back to the lobby
     *                        instead of becoming a spectator; null for normal
     *                        elimination
     */
    public void closeTrack(TWPlayer forfeitingPlayer) {
        if (!alive) {
            // A lane eliminated for the current round keeps its players in the
            // match; only an explicit forfeit removes it for good.
            if (forfeitingPlayer != null) forfeitRetiredLane();
            return;
        }
        boolean lost = lives < 1;
        // Multi-round normal elimination: keep the track and its members in the
        // match so the next round can revive them (or the match can settle them).
        boolean roundElimination = lost && forfeitingPlayer == null
                && !membersSettled && game.isRoundResetActive();
        // Mark the lane dead before notifying Game, so a re-entrant
        // gameEnd()/closeTrack() (for example when this was the last lane)
        // cannot clean the same battlefield twice or abort halfway through.
        alive = false;
        try {
            if (lost && isTeam()) {
                for (TWPlayer member : members) {
                    if (!member.isOnline()) continue;
                    member.getPlayer().sendMessage(Lang.c(member.getPlayer(), "teams.team_eliminated"));
                }
            }
            if (roundElimination) {
                // Failures bubble to Game.tickGame(), which tears the whole
                // match down as INTERNAL_ERROR instead of leaving an unresolved
                // round behind.
                game.trackDied(this, true);
                return;
            }
            // Decide once for the whole lane (a team shares its lives): while
            // at least two other lanes remain alive the match goes on and the
            // eliminated members watch it. A member who is leaving on their
            // own volition always returns to the lobby.
            boolean spectate = lost && game.shouldSpectateAfterElimination(this);
            for (TWPlayer member : new ArrayList<>(members)) {
                try {
                    // A member still offline inside the reconnect grace cannot
                    // watch as a spectator: settle them as a loss (and drop
                    // their grace record) so a later login is a fresh lobby player.
                    if (spectate && member != forfeitingPlayer && !member.isReconnecting()) {
                        member.enterSpectator(game);
                    } else {
                        member.gameEnd(lost);
                    }
                } catch (RuntimeException ex) {
                    plugin.getLogger().warning("Player game-end cleanup failed in '"
                            + arenaName + "': " + ex);
                }
            }
            membersSettled = true;
            if (lost) {
                try {
                    game.trackDied(this, false);
                } catch (RuntimeException ex) {
                    // Still tear the battlefield down below; otherwise the
                    // arena stays occupied and the next match inherits mobs,
                    // towers and displays from the previous one.
                    plugin.getLogger().warning("Track elimination cleanup failed in '"
                            + arenaName + "': " + ex);
                }
            }
        } finally {
            cleanupBattlefield();
        }
    }

    /**
     * A lane already eliminated for the current round loses its last/only
     * member to a voluntary leave or an expired reconnect grace: settle the
     * member and remove the lane from the match for good (it must not be
     * revived next round). The round's alive count is unchanged, so this can
     * never end the round.
     */
    private void forfeitRetiredLane() {
        settleRemainingMembers(true);
        game.forgetRetiredTrack(this);
        cleanupBattlefield();
    }

    /**
     * Final match teardown for a multi-round match: settles every member still
     * attached to this lane as a winner (champion lane) or loser and cleans the
     * battlefield. Safe for lanes already eliminated for the current round.
     */
    public void finishMatch(boolean won) {
        alive = false;
        settleRemainingMembers(!won);
        cleanupBattlefield();
    }

    /** Settles all still-attached members exactly once through {@link TWPlayer#gameEnd(boolean)}. */
    private void settleRemainingMembers(boolean lost) {
        if (membersSettled) return;
        membersSettled = true;
        for (TWPlayer member : new ArrayList<>(members)) {
            try {
                member.gameEnd(lost);
            } catch (RuntimeException ex) {
                plugin.getLogger().warning("Player match-end cleanup failed in '"
                        + arenaName + "': " + ex);
            }
        }
    }

    /**
     * Resets round-scoped state for the next round of a multi-round match.
     *
     * <p><b>Cleared:</b> monsters (active + queued + kill displays), towers,
     * power creep and per-track summon counters ({@code MobStates}), skill
     * effects and the path cursor. <b>Restored:</b> initial lives, the alive
     * flag and the in-arena spawn state of every online member.
     * <b>Preserved:</b> team membership, {@link #teamState} (gold, income,
     * shared stock), personal stock, inventory, skill, the full-price sale
     * counter (per match) and the player's session (still PLAYING).</p>
     */
    public void resetForNextRound(int initialLives) {
        // Clear while marked dead so tower teardown can never refund gold into
        // the preserved team economy.
        alive = false;
        cleanupBattlefield();
        mobStates.reset();
        nextPathIndex = 0;
        lives = Math.max(1, initialLives);
        alive = true;
        TWPlayer skillOwner = members.isEmpty() ? null : members.get(0);
        if (skillOwner != null && skillOwner.getSkillManager() != null) {
            try {
                skillOwner.getSkillManager().onRoundReset(this);
            } catch (RuntimeException ex) {
                plugin.getLogger().warning("Skill round reset failed in '" + arenaName + "': " + ex);
            }
        }
        for (TWPlayer member : new ArrayList<>(members)) {
            try {
                member.beginNextRound(this);
            } catch (RuntimeException ex) {
                plugin.getLogger().warning("Player round reset failed in '" + arenaName + "': " + ex);
            }
        }
        updateSidebar();
    }

    private void cleanupBattlefield() {
        List<TWMob> queuedMobs = mobQueue.clear();
        for (TWMob mob : queuedMobs) {
            try {
                mob.gameEnd();
            } catch (RuntimeException ex) {
                plugin.getLogger().warning("Queued mob cleanup failed in '" + arenaName + "': " + ex);
            }
        }
        synchronized (activeMobs) {
            for (TWMob mob : new ArrayList<>(activeMobs)) {
                try {
                    mob.gameEnd();
                } catch (RuntimeException ex) {
                    plugin.getLogger().warning("Active mob cleanup failed in '" + arenaName + "': " + ex);
                }
            }
            activeMobs.clear();
        }
        for (ArmorStand display : new ArrayList<>(mobKillDisplays)) {
            try {
                display.remove();
            } catch (RuntimeException ignored) {
                // A display entity already removed by vanilla is harmless.
            }
        }
        mobKillDisplays.clear();

        List<Tower> snapshot = new ArrayList<>(placedTowers.values());
        for (Tower tower : snapshot) {
            try {
                tower.sell();
            } catch (RuntimeException ex) {
                plugin.getLogger().warning("Tower cleanup failed in '" + arenaName
                        + "' at " + tower.getLocation() + ": " + ex);
                placedTowers.remove(key(tower.getLocation()));
            }
        }
        placedTowers.clear();
    }

    public void powerCreep() {
        double multiplier = game != null && game.getModeDefinition() != null
                ? game.getModeDefinition().rulesetPolicy().powerCreepMultiplier()
                : Settings.getDouble("power_creep.multiplier");
        mobStates.multiplyPowerCreepMultiplyer((float) multiplier);
        for (TWPlayer member : members) {
            if (!member.isOnline()) continue;
            member.getPlayer().sendMessage(Lang.c(member.getPlayer(), "track.power_creep"));
        }
        playSound(SoundCue.POWER_CREEP);
    }

    public Plugin getPlugin() {
        return plugin;
    }

    public UUID getUUID() {
        return uuid;
    }

    public NamedTextColor getColor() {
        return color;
    }

    public Map<Location, Tower> getTowers() {
        Map<Location, Tower> view = new LinkedHashMap<>();
        for (Tower tower : placedTowers.values()) {
            view.put(tower.getLocation(), tower);
        }
        return Collections.unmodifiableMap(view);
    }

    public Set<TWMob> getActiveMobs() {
        return activeMobs;
    }

    public List<ArmorStand> getMobKillDisplays() {
        return mobKillDisplays;
    }

    public int getLives() {
        return lives;
    }

    public Location getTrackSpawn() {
        return trackSpawn;
    }

    /**
     * Optional per-arena player spawn ({@code playerSpawn: [x, y, z]} in the
     * arena file), or null when the arena does not define one.
     */
    public Location getPlayerSpawn() {
        return playerSpawn;
    }

    /** Number of full-price tower sales already used by this lane this game. */
    public int getFullPriceSalesUsed() {
        return fullPriceSalesUsed;
    }

    public void giveIncome() {
        // Shared income is added to the team pool once; every member is told
        // about the payment (never once per member into the pool).
        int amount = teamState.getIncome();
        teamState.addCoin(amount);
        for (TWPlayer member : members) {
            if (!member.isOnline()) continue;
            member.sendIncomeMessage(amount);
            GameSounds.play(member.getPlayer(), SoundCue.INCOME);
        }
    }

    /** First member, kept for legacy callers that only need one representative. */
    public TWPlayer getTwPlayer() {
        return members.isEmpty() ? null : members.get(0);
    }

    /** All players sharing this lane/team, in queue order (unmodifiable view). */
    public List<TWPlayer> getMembers() {
        return Collections.unmodifiableList(members);
    }

    /** True when this lane is played as a team (configured team mode). */
    public boolean isTeam() {
        return mode == TeamMode.TEAM;
    }

    /** Number of players still on this lane/team (2 at start, 1 after a mate leaves). */
    public int teamSize() {
        return members.size();
    }

    public TeamState getTeamState() {
        return teamState;
    }

    public TeamMode getMode() {
        return mode;
    }

    /**
     * Removes a player from this team when they leave mid-game or disconnect.
     * Towers and shared resources stay with the team; the caller is
     * responsible for ending that player's game state.
     *
     * @return true when the player was a member
     */
    public boolean removeMember(TWPlayer member) {
        return members.remove(member);
    }

    /**
     * Attaches a mid-match member (forcejoin). The caller runs
     * {@link TWPlayer#gameStart(Track, Game)} afterwards to give the new
     * member session state, lease, inventory, sidebar and skill.
     */
    public void addMember(TWPlayer member) {
        if (member != null) members.add(member);
    }

    public MobStates getMobStates() {
        return mobStates;
    }

    public Game getGame() {
        return game;
    }

    public boolean isAlive() {
        return alive;
    }

    public void gainLive(NamedTextColor fromColor, MobType causeType) {
        String fallback = mobFallbackName(causeType);
        for (TWPlayer member : members) {
            if (!member.isOnline()) continue;
            Player player = member.getPlayer();
            player.sendMessage(Lang.c(player, "track.stole_one",
                    Sidebar.colorNameComponent(player, fromColor),
                    DisplayNames.mob(player, causeType, fallback)));
        }
        lives++;
        playSound(SoundCue.LIFE_STOLEN);
    }

    /** Config display name for a mob type, used when no translation key exists. */
    private String mobFallbackName(MobType type) {
        if (type == null) return "?";
        MobState state = mobStates.getMobState(type);
        return state != null ? state.getName() : type.name();
    }

    public ArrayList<Vector> getRandomPath() {
        // Peek without consuming the round-robin cursor; SplitAbility now uses
        // the parent mob's own path instead of drawing a fresh one.
        int index = paths.isEmpty() ? 0 : Math.floorMod(nextPathIndex, paths.size());
        ArrayList<Vector> path = paths.get(index);
        return path;
    }

    public boolean hasSpaceLeft() {
        return placedTowers.size() < maxTowers;
    }

    public void updateSidebar() {
        for (TWPlayer member : members) {
            member.updateSidebar(true);
        }
    }

    /** Online listeners of this lane, ready for the Audio facade (no domain types there). */
    public List<Player> getOnlinePlayers() {
        List<Player> out = new ArrayList<>(members.size());
        for (TWPlayer member : members) {
            if (member != null && member.isOnline() && member.getPlayer() != null) {
                out.add(member.getPlayer());
            }
        }
        return out;
    }

    /** First online member, or null when the lane has no connected player (companion lane). */
    public Player getFirstOnlinePlayer() {
        for (TWPlayer member : members) {
            if (member != null && member.isOnline() && member.getPlayer() != null) {
                return member.getPlayer();
            }
        }
        return null;
    }

    /** Plays a cue to every online member of this lane. */
    public void playSound(SoundCue cue) {
        GameSounds.playToPlayers(getOnlinePlayers(), cue);
    }

    public void setLives(int lives) {
        this.lives = lives;
    }

    public int getMaxTowers() {
        return maxTowers;
    }

    /**
     * Read-only view of this lane's paths, for diagnostics such as
     * {@code towerwars boundscheck}.
     */
    public List<? extends List<Vector>> getPaths() {
        return Collections.unmodifiableList(paths);
    }

    /** Which config section this lane's paths came from: {@code shared} or {@code perLane[n]}. */
    public String getPathSource() {
        return pathSource;
    }

    /** Zero-based position of this lane in the arena's {@code trackSpawns} order. */
    public int getTrackIndex() {
        return trackIndex;
    }

    /** Arena this lane belongs to. */
    public String getArenaName() {
        return arenaName;
    }
}
