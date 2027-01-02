package io.github.pako25.towerWars.companion;

import io.github.pako25.towerWars.tower.TowerType;

import java.util.ArrayList;
import java.util.List;

/**
 * Read-only price list the companion brain works against.
 *
 * <p>Production fills this from {@code towerConfig.yml} / {@code mobConfig.yml}
 * (through {@code LiveCompanionMarket}); tests supply fixed numbers so the
 * decision rules stay verifiable without a Bukkit runtime.</p>
 */
public interface CompanionMarket {

    /** Safety bound for tier scans; built-in towers use at most level 3 + 2 prestige branches. */
    int MAX_TIER_SCAN = 10;

    /** Gold price of a tower at the given normal level / prestige branch.
     *  {@link Integer#MAX_VALUE} or a non-positive value means the tier does not exist. */
    int towerCost(TowerType type, int level, int prestige);

    /** Monsters a lane with this income may buy, already resolved to their shop form. */
    List<MobOffer> mobOffers(int income);

    /**
     * Attack range used to score tower placement spots. Production reads the
     * live towerConfig; other markets fall back to a conservative default.
     */
    default int towerRange(TowerType type, int level, int prestige) {
        return 8;
    }

    /** Last normal level of a tower type, or 0 when the type is unavailable. */
    default int towerMaxLevel(TowerType type) {
        if (type == null) return 0;
        int maxLevel = 0;
        for (int level = 1; level <= MAX_TIER_SCAN; level++) {
            if (!isAvailableCost(towerCost(type, level, 0))) break;
            maxLevel = level;
        }
        return maxLevel;
    }

    /** Gold needed to advance a normal tower from {@code currentLevel} to the next level. */
    default int towerUpgradeCost(TowerType type, int currentLevel) {
        if (type == null || currentLevel < 1) return Integer.MAX_VALUE;
        int current = towerCost(type, currentLevel, 0);
        int next = towerCost(type, currentLevel + 1, 0);
        if (!isAvailableCost(current) || !isAvailableCost(next) || next <= current) {
            return Integer.MAX_VALUE;
        }
        return next - current;
    }

    /** Prestige branches available to a max-level, non-prestiged tower. */
    default List<Integer> towerPrestigeBranches(TowerType type, int maxLevel) {
        if (type == null || maxLevel < 1) return List.of();
        List<Integer> branches = new ArrayList<>();
        for (int branch = 1; branch <= MAX_TIER_SCAN; branch++) {
            if (isAvailableCost(towerCost(type, maxLevel + 1, branch))) {
                branches.add(branch);
            }
        }
        return List.copyOf(branches);
    }

    /** Gold needed to specialize a max-level tower into one prestige branch. */
    default int towerPrestigeCost(TowerType type, int maxLevel, int branch) {
        if (type == null || maxLevel < 1 || branch < 1) return Integer.MAX_VALUE;
        int current = towerCost(type, maxLevel, 0);
        int target = towerCost(type, maxLevel + 1, branch);
        if (!isAvailableCost(current) || !isAvailableCost(target) || target <= current) {
            return Integer.MAX_VALUE;
        }
        return target - current;
    }

    private static boolean isAvailableCost(int cost) {
        return cost > 0 && cost != Integer.MAX_VALUE;
    }
}
