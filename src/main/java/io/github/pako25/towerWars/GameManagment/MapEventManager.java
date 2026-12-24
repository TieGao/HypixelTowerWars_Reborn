package io.github.pako25.towerWars.GameManagment;

import io.github.pako25.towerWars.Arena.TWMob;
import io.github.pako25.towerWars.Arena.Track;
import io.github.pako25.towerWars.Audio.GameSounds;
import io.github.pako25.towerWars.Audio.SoundCue;
import io.github.pako25.towerWars.Player.TWPlayer;
import io.github.pako25.towerWars.config.Settings;
import io.github.pako25.towerWars.Tower.Tower;
import io.github.pako25.towerWars.lang.Lang;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Optional, replica-only map events (currently the "fall" falling-block hazard).
 *
 * <p>Original Hypixel TowerWars had no periodic map hazards; this system is an
 * extension. It is disabled by default ({@code settings.yml -> map_events.enabled})
 * and can be triggered manually with {@code /towerwars mapevent <arena> [fall]}
 * for testing even while automatic events are disabled.</p>
 *
 * <p>Each running game schedules events independently on its own tick counter
 * (4 game ticks = 1 second). A "fall" event picks a random alive lane and a
 * target (a random tower pad, or a random path waypoint when the lane has no
 * towers yet), warns that lane's players, then after
 * {@code warning_seconds} stuns towers and damages/stuns monsters inside
 * {@code radius}.</p>
 */
public final class MapEventManager {

    private final Map<Game, EventState> states = new HashMap<>();
    private final Random random = new Random();
    private final GameManager gameManager;
    private JavaPlugin plugin;
    private BukkitTask task;

    public MapEventManager(GameManager gameManager) {
        this.gameManager = gameManager;
    }

    // ------------------------------------------------------------------
    // Lifecycle
    // ------------------------------------------------------------------

    public void start(JavaPlugin plugin) {
        this.plugin = plugin;
        if (task != null && !task.isCancelled()) return;
        task = plugin.getServer().getScheduler().runTaskTimer(plugin, this::tickAll, 5L, 5L);
    }

    public void stop() {
        if (task != null) {
            task.cancel();
            task = null;
        }
        states.clear();
    }

    // ------------------------------------------------------------------
    // Scheduling
    // ------------------------------------------------------------------

    private void tickAll() {
        try {
            tickAllInternal();
        } catch (RuntimeException ex) {
            // A broken map event must never kill the global scheduler task and
            // silently disable every later event for the whole server.
            if (plugin != null) {
                plugin.getLogger().severe("Map event tick failed: " + ex);
                ex.printStackTrace();
            }
        }
    }

    private void tickAllInternal() {
        List<Game> games = gameManager.getGames();
        if (games.isEmpty()) {
            states.clear();
            return;
        }
        states.keySet().removeIf(game -> !games.contains(game));
        boolean autoEnabled = Settings.getBoolean("map_events.enabled");
        for (Game game : games) {
            EventState state = states.computeIfAbsent(game, g -> new EventState());
            int now = game.getTickCounter();
            if (state.nextEventTick <= 0) {
                state.nextEventTick = MapEventRules.firstEventTick(Settings.getInt("map_events.first_delay_seconds"));
            }
            // A pending event always resolves, even if automatic events were
            // switched off after it was scheduled (e.g. a manual trigger).
            if (state.pending != null) {
                if (MapEventRules.isDue(state.pending.impactTick, now)) {
                    Pending pending = state.pending;
                    state.pending = null;
                    impact(pending);
                    state.nextEventTick = MapEventRules.nextEventTick(now,
                            Settings.getInt("map_events.interval_seconds"));
                }
                continue;
            }
            if (!autoEnabled) continue;
            if (MapEventRules.isDue(state.nextEventTick, now)) {
                if (!schedule(game, state)) {
                    state.nextEventTick = MapEventRules.nextEventTick(now,
                            Settings.getInt("map_events.interval_seconds"));
                }
            }
        }
    }

    /**
     * Schedules one "fall" event on a random alive lane of the game.
     *
     * @return true when a target was found and the warning was sent
     */
    private boolean schedule(Game game, EventState state) {
        List<Track> alive = new ArrayList<>();
        for (Track track : game.getTrackList()) {
            if (track.isAlive()) alive.add(track);
        }
        if (alive.isEmpty()) return false;
        Track track = alive.get(random.nextInt(alive.size()));
        Location target = pickTarget(track);
        if (target == null) return false;

        int warningSeconds = Math.max(0, Settings.getInt("map_events.warning_seconds"));
        Pending pending = new Pending();
        pending.track = track;
        pending.target = target.clone();
        pending.radius = Math.max(0.0, Settings.getDouble("map_events.radius"));
        pending.towerStunSeconds = Math.max(0, Settings.getInt("map_events.tower_stun_seconds"));
        pending.monsterDamagePercent = Settings.getDouble("map_events.monster_damage_percent");
        pending.monsterStunSeconds = Math.max(0, Settings.getInt("map_events.monster_stun_seconds"));
        pending.warningSeconds = warningSeconds;
        pending.impactTick = game.getTickCounter() + MapEventRules.secondsToTicks(warningSeconds);
        state.pending = pending;
        announceWarning(pending);
        return true;
    }

    /**
     * Picks the impact point: a random tower pad of the lane, or — when the
     * lane has no towers yet — a random point of one of its paths (absolute
     * position = trackSpawn + relative waypoint).
     */
    private Location pickTarget(Track track) {
        List<Tower> towers = new ArrayList<>(track.getTowers().values());
        if (!towers.isEmpty()) {
            Tower tower = towers.get(random.nextInt(towers.size()));
            if (tower != null && tower.getLocation() != null) {
                return tower.getLocation().clone().add(0.5, 1.0, 0.5);
            }
        }
        List<? extends List<Vector>> paths = track.getPaths();
        if (paths == null || paths.isEmpty()) return null;
        List<Vector> path = paths.get(random.nextInt(paths.size()));
        if (path == null || path.isEmpty()) return null;
        Vector point = path.get(random.nextInt(path.size()));
        Location spawn = track.getTrackSpawn();
        if (spawn == null || spawn.getWorld() == null || point == null) return null;
        return spawn.clone().add(point);
    }

    /**
     * Manually triggers a fall event in the running game of this arena (used by
     * {@code /towerwars mapevent}). Works even when automatic events are off.
     *
     * @return null on success, otherwise {@code no_game}, {@code pending} or {@code no_target}
     */
    public String trigger(String arenaName) {
        Game game = gameManager.getGame(arenaName);
        if (game == null) return "no_game";
        EventState state = states.computeIfAbsent(game, g -> new EventState());
        if (state.pending != null) return "pending";
        return schedule(game, state) ? null : "no_target";
    }

    // ------------------------------------------------------------------
    // Effects
    // ------------------------------------------------------------------

    private void announceWarning(Pending pending) {
        World world = pending.target.getWorld();
        if (world != null) {
            world.spawnParticle(Particle.SMOKE, pending.target, 20, 0.6, 0.4, 0.6, 0.02);
            world.spawnParticle(Particle.CLOUD, pending.target.clone().add(0, 4, 0), 10, 0.3, 0.6, 0.3, 0.01);
        }
        pending.track.playSound(SoundCue.MAP_EVENT_WARNING);
        for (TWPlayer member : pending.track.getMembers()) {
            if (!member.isOnline()) continue;
            Player player = member.getPlayer();
            player.sendMessage(Lang.c(player, "events.fall.warning", pending.warningSeconds));
        }
    }

    private void impact(Pending pending) {
        Track track = pending.track;
        if (track == null || !track.isAlive()) return;
        World world = pending.target.getWorld();
        if (world != null) {
            world.spawnParticle(Particle.EXPLOSION_EMITTER, pending.target, 1, 0.0, 0.0, 0.0, 0.0);
            world.spawnParticle(Particle.BLOCK, pending.target, 80,
                    pending.radius / 2.0, 0.4, pending.radius / 2.0, 0.1,
                    Material.ANVIL.createBlockData());
        }
        track.playSound(SoundCue.MAP_EVENT_IMPACT);

        int stunnedTowers = 0;
        if (pending.towerStunSeconds > 0) {
            for (Tower tower : new ArrayList<>(track.getTowers().values())) {
                if (tower == null) continue;
                Location location = tower.getLocation();
                if (!sameWorld(location, pending.target)) continue;
                if (MapEventRules.isInRadius(
                        location.getX() - pending.target.getX(),
                        location.getY() - pending.target.getY(),
                        location.getZ() - pending.target.getZ(),
                        pending.radius)) {
                    tower.applyStun(pending.towerStunSeconds);
                    stunnedTowers++;
                }
            }
        }

        int hitMonsters = 0;
        for (TWMob mob : new ArrayList<>(track.getActiveMobs())) {
            if (mob == null || !mob.isAlive()) continue;
            Location location = mob.getLocation();
            if (!sameWorld(location, pending.target)) continue;
            if (!MapEventRules.isInRadius(
                    location.getX() - pending.target.getX(),
                    location.getY() - pending.target.getY(),
                    location.getZ() - pending.target.getZ(),
                    pending.radius)) {
                continue;
            }
            int damage = MapEventRules.percentDamage(mob.getMaxHealth(), pending.monsterDamagePercent);
            boolean damaged = damage > 0 && mob.takeSkillDamage(damage, true);
            if (pending.monsterStunSeconds > 0) mob.applySkillStun(pending.monsterStunSeconds);
            if (damaged || pending.monsterStunSeconds > 0) hitMonsters++;
        }

        for (TWPlayer member : track.getMembers()) {
            if (!member.isOnline()) continue;
            Player player = member.getPlayer();
            player.sendMessage(Lang.c(player, "events.fall.impact", stunnedTowers, hitMonsters));
        }
    }

    private static boolean sameWorld(Location location, Location target) {
        return location != null && location.getWorld() != null && target.getWorld() != null
                && location.getWorld().equals(target.getWorld());
    }

    // ------------------------------------------------------------------
    // State
    // ------------------------------------------------------------------

    private static final class EventState {
        int nextEventTick = -1;
        Pending pending;
    }

    private static final class Pending {
        int impactTick;
        int warningSeconds;
        Track track;
        Location target;
        double radius;
        int towerStunSeconds;
        double monsterDamagePercent;
        int monsterStunSeconds;
    }
}
