package io.github.pako25.towerWars.domain.tower;

/** Pure growth-tier rules, replacing hardcoded level 3 / prestige 4 assumptions. */
public final class TowerStatsRules {

    private TowerStatsRules() {
    }

    /** Cost to buy a tower at its initial level (normally 1). */
    public static int buyCost(TowerDefinition definition, int level, int prestige) {
        TowerTier tier = definition.tier(level, prestige);
        return tier == null ? Integer.MAX_VALUE : tier.cost();
    }

    /** True when the tower can advance to its next normal level. */
    public static boolean canUpgrade(TowerDefinition definition, int level, int prestige) {
        return prestige == 0 && level >= 1 && level < definition.maxLevel()
                && definition.hasTier(level + 1, 0);
    }

    /** Difference between the next tier's cost and the current tier's cost. */
    public static int upgradeCost(TowerDefinition definition, int level) {
        if (!canUpgrade(definition, level, 0)) return Integer.MAX_VALUE;
        return definition.tier(level + 1, 0).cost() - definition.tier(level, 0).cost();
    }

    /** True when a max-level, non-prestige tower can specialize into a prestige branch. */
    public static boolean canPrestige(TowerDefinition definition, int level, int prestige) {
        return prestige == 0 && level == definition.maxLevel()
                && (definition.hasTier(level + 1, 1) || definition.hasTier(level + 1, 2));
    }

    /** Available prestige branch ids (1, 2, ...) for a max-level tower. */
    public static java.util.List<Integer> prestigeBranches(TowerDefinition definition) {
        java.util.List<Integer> branches = new java.util.ArrayList<>();
        int level = definition.maxLevel();
        for (int prestige = 1; definition.hasTier(level + 1, prestige); prestige++) {
            branches.add(prestige);
        }
        return java.util.List.copyOf(branches);
    }

    public static int prestigeCost(TowerDefinition definition, int level, int prestige) {
        TowerTier current = definition.tier(level, 0);
        TowerTier target = definition.tier(level + 1, prestige);
        if (current == null || target == null) return Integer.MAX_VALUE;
        return Math.max(0, target.cost() - current.cost());
    }

    /** Minimum additional cost across all prestige branches (used for the upgradable hint). */
    public static int minPrestigeCost(TowerDefinition definition, int level) {
        int min = Integer.MAX_VALUE;
        for (int branch : prestigeBranches(definition)) {
            min = Math.min(min, prestigeCost(definition, level, branch));
        }
        return min;
    }
}
