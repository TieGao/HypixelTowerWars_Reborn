package io.github.pako25.towerWars.domain.tower;

/**
 * Immutable stats for one growth tier of a tower.
 *
 * @param level    normal level (1, 2, 3, ...), or {@code maxLevel + 1} for prestige tiers
 * @param prestige 0 for normal levels, 1/2 for prestige branches
 */
public record TowerTier(int level, int prestige, int damage, double reload,
                        int range, int splash, int cost) {

    public TowerTier {
        if (level < 1 || prestige < 0 || damage < 0 || reload < 0 || range < 0
                || splash < 0 || cost < 0 || !Double.isFinite(reload)) {
            throw new IllegalArgumentException("Invalid tower tier: " + level + "/" + prestige);
        }
    }

    public String configPath(String id) {
        return prestige == 0 ? id + ".levels." + level : id + ".prestiges." + prestige;
    }
}
