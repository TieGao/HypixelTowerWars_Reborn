package io.github.pako25.towerWars.content.mapevent;

import io.github.pako25.towerWars.Arena.TWMob;
import io.github.pako25.towerWars.Arena.Track;
import io.github.pako25.towerWars.Audio.SoundCue;
import io.github.pako25.towerWars.GameManagment.Game;
import io.github.pako25.towerWars.GameManagment.MapEventRules;
import io.github.pako25.towerWars.Player.TWPlayer;
import io.github.pako25.towerWars.Tower.Tower;
import io.github.pako25.towerWars.domain.mapevent.MapEventContext;
import io.github.pako25.towerWars.domain.mapevent.MapEventType;
import io.github.pako25.towerWars.domain.mapevent.ScheduledEvent;
import io.github.pako25.towerWars.lang.Lang;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Built-in {@code fall} falling-block hazard.
 *
 * <p>Picks a random alive lane and a target (a random tower pad, or a random
 * path waypoint when the lane has no towers yet), warns that lane's players,
 * then after {@code warning_seconds} stuns towers and damages/stuns monsters
 * inside {@code radius}. The effects, messages and sound cues match the
 * original {@code MapEventManager} implementation.</p>
 */
public final class FallMapEvent {

    public static final String ID = "fall";

    private FallMapEvent() {
    }

    /** Builds the SPI definition registered by {@link MapEventCatalog}. */
    public static MapEventType type() {
        return new MapEventType(ID, configSpec(),
                FallMapEvent::selectTarget, FallMapEvent::announceWarning, FallMapEvent::impact);
    }

    /** Config keys and defaults, matching {@code settings.yml -> map_events}. */
    public static Map<String, Object> configSpec() {
        Map<String, Object> spec = new LinkedHashMap<>();
        spec.put("first_delay_seconds", 45);
        spec.put("interval_seconds", 90);
        spec.put("warning_seconds", 3);
        spec.put("radius", 3.0);
        spec.put("tower_stun_seconds", 5);
        spec.put("monster_damage_percent", 0.10);
        spec.put("monster_stun_seconds", 2);
        return spec;
    }

    // ------------------------------------------------------------------
    // TargetSelector
    // ------------------------------------------------------------------

    private static Map<String, Object> selectTarget(MapEventContext context, Map<String, Object> config) {
        Game game = context.match(Game.class);
        if (game == null) return null;
        Random random = context.random();
        List<Track> alive = new ArrayList<>();
        for (Track track : game.getTrackList()) {
            if (track.isAlive()) alive.add(track);
        }
        if (alive.isEmpty()) return null;
        Track track = alive.get(random.nextInt(alive.size()));
        Location target = pickTarget(track, random);
        if (target == null) return null;

        Map<String, Object> params = new LinkedHashMap<>();
        params.put("track", track);
        params.put("target", target.clone());
        params.put("radius", Math.max(0.0, MapEventContext.doubleValue(config, "radius", 3.0)));
        params.put("tower_stun_seconds", Math.max(0, MapEventContext.intValue(config, "tower_stun_seconds", 5)));
        params.put("monster_damage_percent", MapEventContext.doubleValue(config, "monster_damage_percent", 0.10));
        params.put("monster_stun_seconds", Math.max(0, MapEventContext.intValue(config, "monster_stun_seconds", 2)));
        params.put("warning_seconds", Math.max(0, MapEventContext.intValue(config, "warning_seconds", 3)));
        return params;
    }

    /**
     * Picks the impact point: a random tower pad of the lane, or — when the
     * lane has no towers yet — a random point of one of its paths (absolute
     * position = trackSpawn + relative waypoint).
     */
    private static Location pickTarget(Track track, Random random) {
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

    // ------------------------------------------------------------------
    // OnWarning
    // ------------------------------------------------------------------

    private static void announceWarning(MapEventContext context, ScheduledEvent event) {
        Track track = event.param("track", Track.class);
        Location target = event.param("target", Location.class);
        int warningSeconds = paramInt(event, "warning_seconds", 0);
        if (track == null || target == null) return;

        World world = target.getWorld();
        if (world != null) {
            world.spawnParticle(Particle.SMOKE, target, 20, 0.6, 0.4, 0.6, 0.02);
            world.spawnParticle(Particle.CLOUD, target.clone().add(0, 4, 0), 10, 0.3, 0.6, 0.3, 0.01);
        }
        track.playSound(SoundCue.MAP_EVENT_WARNING);
        for (TWPlayer member : track.getMembers()) {
            if (!member.isOnline()) continue;
            Player player = member.getPlayer();
            player.sendMessage(Lang.c(player, "events.fall.warning", warningSeconds));
        }
    }

    // ------------------------------------------------------------------
    // OnImpact
    // ------------------------------------------------------------------

    private static void impact(MapEventContext context, ScheduledEvent event) {
        Track track = event.param("track", Track.class);
        Location target = event.param("target", Location.class);
        if (track == null || target == null || !track.isAlive()) return;
        double radius = paramDouble(event, "radius", 3.0);
        int towerStunSeconds = paramInt(event, "tower_stun_seconds", 5);
        double monsterDamagePercent = paramDouble(event, "monster_damage_percent", 0.10);
        int monsterStunSeconds = paramInt(event, "monster_stun_seconds", 2);

        World world = target.getWorld();
        if (world != null) {
            world.spawnParticle(Particle.EXPLOSION_EMITTER, target, 1, 0.0, 0.0, 0.0, 0.0);
            world.spawnParticle(Particle.BLOCK, target, 80,
                    radius / 2.0, 0.4, radius / 2.0, 0.1,
                    Material.ANVIL.createBlockData());
        }
        track.playSound(SoundCue.MAP_EVENT_IMPACT);

        int stunnedTowers = 0;
        if (towerStunSeconds > 0) {
            for (Tower tower : new ArrayList<>(track.getTowers().values())) {
                if (tower == null) continue;
                Location location = tower.getLocation();
                if (!sameWorld(location, target)) continue;
                if (MapEventRules.isInRadius(
                        location.getX() - target.getX(),
                        location.getY() - target.getY(),
                        location.getZ() - target.getZ(),
                        radius)) {
                    tower.applyStun(towerStunSeconds);
                    stunnedTowers++;
                }
            }
        }

        int hitMonsters = 0;
        for (TWMob mob : new ArrayList<>(track.getActiveMobs())) {
            if (mob == null || !mob.isAlive()) continue;
            Location location = mob.getLocation();
            if (!sameWorld(location, target)) continue;
            if (!MapEventRules.isInRadius(
                    location.getX() - target.getX(),
                    location.getY() - target.getY(),
                    location.getZ() - target.getZ(),
                    radius)) {
                continue;
            }
            int damage = MapEventRules.percentDamage(mob.getMaxHealth(), monsterDamagePercent);
            boolean damaged = damage > 0 && mob.takeSkillDamage(damage, true);
            if (monsterStunSeconds > 0) mob.applySkillStun(monsterStunSeconds);
            if (damaged || monsterStunSeconds > 0) hitMonsters++;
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

    private static int paramInt(ScheduledEvent event, String key, int fallback) {
        Object value = event.params().get(key);
        return value instanceof Number number ? number.intValue() : fallback;
    }

    private static double paramDouble(ScheduledEvent event, String key, double fallback) {
        Object value = event.params().get(key);
        return value instanceof Number number && Double.isFinite(number.doubleValue())
                ? number.doubleValue() : fallback;
    }
}
