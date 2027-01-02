package io.github.pako25.towerWars.companion;

import io.github.pako25.towerWars.tower.TowerType;

/**
 * One tower purchase the companion AI wants to make.
 *
 * <p>Three kinds of plans share this record:</p>
 * <ul>
 *   <li>new tower: {@code level == 1 && prestige == 0};</li>
 *   <li>normal level upgrade: {@code level == currentLevel + 1 && prestige == 0};</li>
 *   <li>prestige specialization: {@code prestige > 0} and
 *       {@code level == maxLevel + 1}.</li>
 * </ul>
 *
 * @param type     tower to buy/upgrade
 * @param level    target level of the tier being bought
 * @param prestige prestige branch, 0 for none
 * @param cost     gold the purchase will charge
 */
public record CompanionTowerPlan(TowerType type, int level, int prestige, int cost) {

    public CompanionTowerPlan {
        if (type == null) throw new IllegalArgumentException("type is required");
        if (level < 1) level = 1;
        if (prestige < 0) prestige = 0;
        if (cost < 0) cost = 0;
    }

    /** True only when this plan places a brand-new level-1, non-prestige tower. */
    public boolean isBaseTower() {
        return level == 1 && prestige == 0;
    }

    /** True when this plan specializes a max-level tower into a prestige branch. */
    public boolean isPrestige() {
        return prestige > 0;
    }
}
