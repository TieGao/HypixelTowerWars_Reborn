package io.github.pako25.towerWars.companion;

import io.github.pako25.towerWars.tower.TowerType;

/**
 * Minimal, Bukkit-free description of one tower already standing on a lane.
 *
 * @param type     tower kind
 * @param level    current level (normal 1..maxLevel, or maxLevel+1 once prestiged)
 * @param prestige current prestige branch, 0 for none
 */
public record CompanionTowerState(TowerType type, int level, int prestige) {

    public CompanionTowerState {
        if (type == null) throw new IllegalArgumentException("type is required");
        if (level < 1) level = 1;
        if (prestige < 0) prestige = 0;
    }
}
