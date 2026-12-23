package io.github.pako25.towerWars.Arena;

public enum MobType {
    // Basic Mobs
    SILVERFISH,
    CHICKEN,
    SHEEP,
    CAVE_SPIDER,
    ZOMBIE,
    WOLF,
    BLACK_SPIDER,
    LEATHER_ZOMBIE,
    RABBIT,
    PRIEST,
    ZOMBIE_PIGMAN,
    WILD_CAT,
    CREEPER,

    // Advanced Mobs
    ENDERMITE,
    PIGGY_BANK,
    RAINBOW_SHEEP,
    SQUID,
    GOLD_ZOMBIE,
    MAD_COW,
    SPIDER_JOCKEY,
    DIAMOND_ZOMBIE,
    WILD_HORSE,
    HIGH_PRIEST,
    WITHER_SKELETON,
    RUNNING_IRON_GOLEM,
    CHARGED_CREEPER,

    // Boss Mobs
    GHAST,
    DEATH_RIDER,

    //special
    MINI_ZOMBIE;

    /**
     * Whether this mob is driven by the custom navigation mount instead of its
     * own pathfinder.
     *
     * Why: vanilla pathfinders for these mobs are unusable here. Ghast/squid
     * float away from the lane, rabbits hop over walls, and spiders/cave spiders
     * climb walls and spin in place. Each one therefore rides an invisible
     * silverfish that follows the configured waypoints while the mob itself is
     * only a passenger.
     */
    public boolean usesCustomNavigator() {
        return this == GHAST
                || this == SQUID
                || this == RABBIT
                || this == CAVE_SPIDER
                || this == BLACK_SPIDER
                || this == SPIDER_JOCKEY;
    }
}
