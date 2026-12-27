package io.github.pako25.towerWars.api;

import org.jetbrains.annotations.NotNull;

import java.util.Objects;

/**
 * Immutable snapshot of one placed tower.
 *
 * @param towerType   tower type identifier (for example {@code ARCHER})
 * @param level       current level
 * @param prestige    current prestige/specialisation tier, 0 when none
 * @param cost        gold this tower cost when it was placed
 * @param kills       monsters killed by this tower so far
 * @param damageDealt total damage dealt by this tower so far
 * @param shots       attacks fired by this tower so far
 * @param worldName   name of the arena world holding the tower
 * @param x           block X coordinate
 * @param y           block Y coordinate
 * @param z           block Z coordinate
 */
public record TowerSnapshot(
        @NotNull String towerType,
        int level,
        int prestige,
        int cost,
        int kills,
        int damageDealt,
        int shots,
        @NotNull String worldName,
        int x,
        int y,
        int z) {

    public TowerSnapshot {
        Objects.requireNonNull(towerType, "towerType");
        Objects.requireNonNull(worldName, "worldName");
    }
}
