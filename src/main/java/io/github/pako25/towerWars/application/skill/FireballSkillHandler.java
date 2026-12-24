package io.github.pako25.towerWars.application.skill;

import io.github.pako25.towerWars.Arena.TWMob;
import io.github.pako25.towerWars.Arena.Track;
import io.github.pako25.towerWars.Audio.GameSounds;
import io.github.pako25.towerWars.Audio.SoundCue;
import io.github.pako25.towerWars.content.skill.SkillCastContext;
import io.github.pako25.towerWars.content.skill.SkillTickContext;
import io.github.pako25.towerWars.GameManagment.Game;
import io.github.pako25.towerWars.Skill.SkillRules;
import io.github.pako25.towerWars.lang.Lang;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Fireball;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.ExplosionPrimeEvent;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * Owns Fireball projectiles and resolves their explosion exactly once.
 *
 * <p>{@code ExplosionPrimeEvent} is cancelled before the mobGriefing check so
 * custom skill damage applies in arena worlds; {@code EntityExplodeEvent} is
 * cancelled as a fallback. Both paths remove the projectile id from the map
 * first, making explosion resolution idempotent.</p>
 */
public final class FireballSkillHandler {

    private static final long FIREBALL_MAX_LIFETIME_MILLIS = 15000L;

    private final Map<UUID, FireballData> fireballs = new HashMap<>();

    /** Behaviour-facing entry point: resolves Bukkit objects from the context. */
    public boolean cast(SkillCastContext context) {
        if (context == null) return false;
        return cast(context.unwrap(Player.class),
                context.unwrap(Track.class),
                context.unwrap(Game.class),
                context.unwrap(SkillConfigAccess.class));
    }

    public boolean cast(Player player, Track track, Game game, SkillConfigAccess config) {
        if (player == null || track == null || game == null || config == null) return false;

        int damage = Math.max(1, config.intValue("fireball.damage", 100000));
        double radius = Math.max(0.5, config.doubleValue("fireball.radius", 4.0));
        double speed = Math.max(0.1, config.doubleValue("fireball.speed", 1.2));

        Location eye = player.getEyeLocation();
        Vector direction = eye.getDirection().clone().normalize();
        Location spawn = eye.clone().add(direction.clone().multiply(1.0));
        World world = spawn.getWorld();
        if (world == null) return false;

        Entity spawned = world.spawnEntity(spawn, EntityType.FIREBALL);
        if (!(spawned instanceof Fireball fireball)) {
            spawned.remove();
            return false;
        }
        fireball.setShooter(player);
        fireball.setDirection(direction);
        fireball.setIsIncendiary(false);
        fireball.setYield(1.0F);
        fireball.setVelocity(direction.clone().multiply(speed));
        fireballs.put(fireball.getUniqueId(), new FireballData(
                fireball, player.getUniqueId(), track, damage, radius, System.currentTimeMillis()));
        GameSounds.play(player, SoundCue.SKILL_FIREBALL_CAST);
        return true;
    }

    public void onExplosionPrime(ExplosionPrimeEvent event) {
        Entity entity = event.getEntity();
        FireballData data = fireballs.remove(entity.getUniqueId());
        if (data == null) return;
        event.setCancelled(true);
        Location center = entity.getLocation().clone();
        if (entity.isValid()) entity.remove();
        resolveFireball(data, center);
    }

    public void onEntityExplode(EntityExplodeEvent event) {
        Entity entity = event.getEntity();
        FireballData data = fireballs.remove(entity.getUniqueId());
        if (data == null) return;
        event.setCancelled(true);
        if (entity.isValid()) entity.remove();
        resolveFireball(data, event.getLocation());
    }

    /** Removes expired or dead-lane projectiles; called from the repeating skill task. */
    public void tick() {
        long now = System.currentTimeMillis();
        Iterator<Map.Entry<UUID, FireballData>> iterator = fireballs.entrySet().iterator();
        while (iterator.hasNext()) {
            FireballData data = iterator.next().getValue();
            if (now - data.createdAtMillis > FIREBALL_MAX_LIFETIME_MILLIS
                    || data.track == null || !data.track.isAlive()) {
                removeProjectile(data.projectile);
                iterator.remove();
            }
        }
    }

    public void tick(SkillTickContext context) {
        tick();
    }

    public void removeForTrack(Track track) {
        if (track == null) return;
        Iterator<Map.Entry<UUID, FireballData>> iterator = fireballs.entrySet().iterator();
        while (iterator.hasNext()) {
            FireballData data = iterator.next().getValue();
            if (data.track == track || data.track.getUUID().equals(track.getUUID())) {
                removeProjectile(data.projectile);
                iterator.remove();
            }
        }
    }

    public void clear() {
        for (FireballData data : fireballs.values()) removeProjectile(data.projectile);
        fireballs.clear();
    }

    private void resolveFireball(FireballData data, Location center) {
        Track track = data.track;
        if (track == null || !track.isAlive()) return;

        int hits = 0;
        for (TWMob mob : SkillLaneSupport.snapshotActiveMobs(track)) {
            if (mob == null || !mob.isAlive()) continue;
            Location location = mob.getLocation();
            if (location.getWorld() == null || center.getWorld() == null
                    || !location.getWorld().equals(center.getWorld())) {
                continue;
            }
            if (!SkillRules.isInRadius(
                    location.getX() - center.getX(),
                    location.getY() - center.getY(),
                    location.getZ() - center.getZ(),
                    data.radius)) {
                continue;
            }
            // Flat skill damage: nearby Ghasts may absorb part of it, but it
            // never counts as a tower hit/kill.
            if (mob.takeSkillDamage(data.damage, false)) hits++;
        }

        renderExplosion(center);
        track.playSound(SoundCue.SKILL_FIREBALL_IMPACT);
        Player caster = Bukkit.getPlayer(data.casterId);
        if (caster != null && caster.isOnline()) {
            if (hits > 0) {
                caster.sendMessage(Lang.c(caster, "skill.fireball.hit", hits));
            } else {
                caster.sendMessage(Lang.c(caster, "skill.fireball.miss"));
            }
        }
    }

    private static void renderExplosion(Location center) {
        World world = center.getWorld();
        if (world == null) return;
        world.spawnParticle(Particle.EXPLOSION_EMITTER, center, 1, 0.0, 0.0, 0.0, 0.0);
        world.spawnParticle(Particle.FLAME, center, 20, 1.0, 0.5, 1.0, 0.02);
        world.spawnParticle(Particle.SMOKE, center, 20, 1.2, 0.6, 1.2, 0.02);
    }

    private static void removeProjectile(Fireball fireball) {
        if (fireball != null && fireball.isValid()) {
            fireball.remove();
        }
    }

    private static final class FireballData {
        private final Fireball projectile;
        private final UUID casterId;
        private final Track track;
        private final int damage;
        private final double radius;
        private final long createdAtMillis;

        private FireballData(Fireball projectile, UUID casterId, Track track,
                             int damage, double radius, long createdAtMillis) {
            this.projectile = projectile;
            this.casterId = casterId;
            this.track = track;
            this.damage = damage;
            this.radius = radius;
            this.createdAtMillis = createdAtMillis;
        }
    }
}
