package io.github.pako25.towerWars.tower.TowerSchemas;

import io.github.pako25.towerWars.arena.TWMob;
import io.github.pako25.towerWars.arena.Track;
import io.github.pako25.towerWars.config.CustomConfig;
import io.github.pako25.towerWars.player.Listeners.EndermanTeleportListener;
import io.github.pako25.towerWars.tower.ParticleTrail;
import io.github.pako25.towerWars.tower.Tower;
import io.github.pako25.towerWars.tower.TowerType;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Mob;
import org.bukkit.util.Vector;

import java.util.Set;

public class EndermanTower extends Tower {

    public EndermanTower(Location location, int level, int prestige, Track track) {
        super(location, level, prestige, track);
    }

    public void spawn() {
        Mob enderman = (Mob) location.getWorld().spawnEntity(location.clone().add(0.5, 1, 0.5), EntityType.ENDERMAN);
        entities.add(enderman);
        EndermanTeleportListener.getListener().addEntityUUID(enderman.getUniqueId());
        applyStats(TowerType.ENDERMAN);
    }

    @Override
    public void attackMobs(Set<TWMob> mobSet) {
        TWMob target = getClosestToExit(mobSet);
        if (target.isWalkingBack()) {
            return; //mob hodi nazaj, naslednji tick ponovi napad na naslednjega
        }
        // Death Rider is immune to teleport. Level II still deals 10% current
        // health damage ("immune to Teleport" is an immunity to the teleport
        // effect, not to the tower's damage).
        boolean teleported = !target.isImmuneToTeleport();
        if (teleported) {
            target.getMobNavigation().teleportBack();
        }
        if (level == 2) {
            // 0.3/namu: Enderman II deals 10% of the target's current health.
            // Compute the amount before takeDamage() (which may kill it and
            // then drop health) and only count damage that actually landed.
            FileConfiguration effects = CustomConfig.getFileConfiguration("effects");
            double currentHealthPercent = effects.getDouble("enderman.current_health_percent", 0.1);
            int dealt = (int) (target.getHealth() * currentHealthPercent);
            if (dealt > 0) {
                boolean success = target.takeDamage(dealt, this, AttackType.MAGIC);
                if (success) damageDealt += dealt;
            }
        }
        shots++;
        if (teleported) animateAttack(target);
        resetCooldown();
    }

    public void animateAttack(TWMob mob) {
        Location targetLocation = mob.getEyeLocation();
        Mob creature = entities.iterator().next();
        Location sourceLocation = creature.getEyeLocation();
        Vector dir = targetLocation.toVector().subtract(sourceLocation.toVector()).normalize();

        // compute yaw/pitch (Bukkit uses degrees)
        float yaw = (float) Math.toDegrees(Math.atan2(-dir.getX(), dir.getZ()));
        float pitch = (float) Math.toDegrees(Math.asin(dir.getY()));

        // apply rotation
        creature.setBodyYaw(yaw);
        creature.setRotation(yaw, pitch);

        ParticleTrail.spawnParticleTrail(sourceLocation, targetLocation, 0.8, 5, Particle.PORTAL);
    }

    public void cleanup() {
        // sell() calls cleanup() before removing the entity set. Iterate all
        // entries rather than next(): the old next() call threw
        // NoSuchElementException during closeTrack and aborted the whole lane
        // cleanup (leaking the previous match in the arena).
        for (Mob entity : entities) {
            EndermanTeleportListener.getListener().removeEntityUUID(entity.getUniqueId());
        }
    }

    @Override
    protected void setSlownessIndicatorHeight() {
        slownessIndicatorLocation = location.clone().add(0, 4, 0);
    }
}
