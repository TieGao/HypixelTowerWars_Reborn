package io.github.pako25.towerWars.Tower.TowerSchemas;

import io.github.pako25.towerWars.Arena.TWMob;
import io.github.pako25.towerWars.Arena.Track;
import io.github.pako25.towerWars.config.CustomConfig;
import io.github.pako25.towerWars.Tower.ParticleTrail;
import io.github.pako25.towerWars.Tower.Tower;
import io.github.pako25.towerWars.Tower.TowerType;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.MagmaCube;

import java.util.Random;
import java.util.Set;

public class MagmaTower extends Tower {

    // static final: spawn() runs from the Tower constructor before instance
    // field initialisers, where these were still 0.
    private static final int infernalTowerPrestige = 1;
    private static final int volcanoPrestige = 2;
    /** Per-shot stun probability (Volcano config: stun: 0.05). */
    // No initialisers here: spawn() runs inside super() and writes the config
    // values, then instance field initialisers would overwrite them again.
    private float stunChance;
    /** Stun duration in seconds; the config only gives the chance. */
    private int stunDuration;
    private final Random random = new Random();

    public MagmaTower(Location location, int level, int prestige, Track track) {
        super(location, level, prestige, track);
    }

    public void spawn() {
        MagmaCube magma = (MagmaCube) location.getWorld().spawnEntity(location.clone().add(0.5, 1, 0.5), EntityType.MAGMA_CUBE);
        magma.setSize(2);
        entities.add(magma);
        if (level > 1 && prestige == 0) {
            MagmaCube magma2 = (MagmaCube) location.getWorld().spawnEntity(location.clone().add(0.5, 1, 0.5), EntityType.MAGMA_CUBE);
            magma.addPassenger(magma2);
            magma2.setSize(1);
            entities.add(magma2);
            if (level == 3) {
                MagmaCube magma3 = (MagmaCube) location.getWorld().spawnEntity(location.clone().add(0.5, 1, 0.5), EntityType.MAGMA_CUBE);
                magma2.addPassenger(magma3);
                magma3.setSize(1);
                MagmaCube magma4 = (MagmaCube) location.getWorld().spawnEntity(location.clone().add(0.5, 1, 0.5), EntityType.MAGMA_CUBE);
                magma3.addPassenger(magma4);
                magma4.setSize(1);
                entities.add(magma3);
                entities.add(magma4);
            }
        }
        if (prestige == infernalTowerPrestige) {
            MagmaCube magma2 = (MagmaCube) location.getWorld().spawnEntity(location.clone().add(0.5, 1, 0.5), EntityType.MAGMA_CUBE);
            magma.addPassenger(magma2);
            magma2.setSize(2);
            MagmaCube magma3 = (MagmaCube) location.getWorld().spawnEntity(location.clone().add(0.5, 1, 0.5), EntityType.MAGMA_CUBE);
            magma2.addPassenger(magma3);
            magma3.setSize(2);
            MagmaCube magma4 = (MagmaCube) location.getWorld().spawnEntity(location.clone().add(0.5, 1, 0.5), EntityType.MAGMA_CUBE);
            magma3.addPassenger(magma4);
            magma4.setSize(2);
            entities.add(magma2);
            entities.add(magma3);
            entities.add(magma4);
        }
        if (prestige == volcanoPrestige) {
            magma.setSize(3);
        }

        applyStats(TowerType.MAGMA);
        FileConfiguration cfg = CustomConfig.getFileConfiguration("towerConfig");
        double configuredChance = cfg.getDouble("MAGMA.prestiges.2.stun", 0.05);
        stunChance = (float) configuredChance;
        if (stunChance <= 0F) stunChance = 0.05F;
        stunDuration = cfg.getInt("MAGMA.prestiges.2.stun_duration", 2);
        if (stunDuration <= 0) stunDuration = 2;
    }

    @Override
    public void attackMobs(Set<TWMob> mobSet) {
        Set<TWMob> inAttackRadius = defaultAttackMobs(mobSet);
        for (TWMob mob : inAttackRadius) {
            boolean success = mob.takeDamage(damage, this, AttackType.AOE);
            // A dodged AOE hit misses the monster entirely: no burn/stun either.
            if (!success) continue;
            damageDealt += damage;
            if (prestige == infernalTowerPrestige) {
                mob.applyBurn(5);
            }
            if (prestige == volcanoPrestige) {
                // "Low chance to stun monsters / Stunned monsters can't move
                // or act". The config says stun: 0.05; the shipped
                // implementation had a 25% slow instead of a 5% stun. Roll
                // the configured chance directly (no extra 1-in-4 gate).
                if (random.nextFloat() < stunChance) {
                    mob.applyStun(stunDuration);
                }
            }
        }
        shots++;
        resetCooldown();
    }

    public void animateAttack(TWMob mob) {
        Location source = location.clone();
        Location goal = mob.getEyeLocation();


        ParticleTrail.spawnParticleTrail(source, goal, 1, 5, Particle.SMOKE);
    }

    public void cleanup() {
    }

    @Override
    protected void setSlownessIndicatorHeight() {
        int height = 3;
        if (level == 3) height = 4;
        if (prestige == infernalTowerPrestige) height = 5;
        slownessIndicatorLocation = location.clone().add(0, height, 0);
    }
}
