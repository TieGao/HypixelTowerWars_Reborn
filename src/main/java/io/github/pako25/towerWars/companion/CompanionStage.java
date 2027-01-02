package io.github.pako25.towerWars.companion;

/**
 * Match stage a companion uses to pick different tower plans.
 * <p>EARLY: rush cheap defence (ignores the gold reserve until the early tower floor).
 * MID: complete the core tower roster and upgrade it.
 * LATE: rich economy, supports and prestige specialisations.</p>
 */
public enum CompanionStage {
    EARLY,
    MID,
    LATE;

    public static CompanionStage of(CompanionSituation situation, CompanionDifficulty difficulty) {
        if (situation == null || difficulty == null) return EARLY;
        LaneEconomyView lane = situation.lane();
        int target = Math.min(difficulty.targetTowers(),
                Math.min(difficulty.towerCap(), lane.maxTowers()));
        int own = lane.towers();
        int earlyFloor = Math.min(difficulty.earlyTowerFloor(), target);
        if (own < earlyFloor) return EARLY;

        int upgrades = 0;
        boolean anyPrestige = false;
        java.util.EnumSet<io.github.pako25.towerWars.tower.TowerType> owned =
                java.util.EnumSet.noneOf(io.github.pako25.towerWars.tower.TowerType.class);
        for (CompanionTowerState tower : situation.towers()) {
            owned.add(tower.type());
            upgrades += Math.max(0, tower.level() - 1);
            if (tower.prestige() > 0) anyPrestige = true;
        }
        boolean allCoreOwned = owned.containsAll(CompanionTowerDoctrine.CORE_TYPES);
        boolean upgradedEnough = upgrades >= CompanionTowerDoctrine.CORE_TYPES.size()
                || anyPrestige || lane.income() >= 100;
        if ((allCoreOwned || own >= target) && upgradedEnough) return LATE;
        return MID;
    }
}
