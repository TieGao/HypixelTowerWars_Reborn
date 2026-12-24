package io.github.pako25.towerWars.content.skill;

/** Port for spawning particle effects; effect ids are Bukkit-free strings. */
@FunctionalInterface
public interface ParticleSpawner {

    void spawn(String effectId, double x, double y, double z, int count);
}
