package io.github.pako25.towerWars.content.tower;

import io.github.pako25.towerWars.tower.Tower;

import java.util.Map;

/** Built-in behaviours wired by stable id from {@code TowerDefinition}. */
public final class BuiltinTowerBehaviors {

    public static final String TESLA = "tesla_continuous";
    public static final String VILLAGER = "villager_support";

    private static final Map<String, TowerBehavior> BEHAVIORS = Map.of(
            TESLA, new TowerBehavior() {
                @Override
                public void onContinuousTick(Tower tower) {
                    if (tower instanceof ContinuousAttackTower continuous) {
                        continuous.continuouslyAttack();
                    }
                }
            },
            VILLAGER, new TowerBehavior() {
                @Override
                public void onSupportTick(Tower tower) {
                    if (tower instanceof SupportTower support) {
                        support.buffTowers();
                    }
                }
            }
    );

    private BuiltinTowerBehaviors() {
    }

    public static TowerBehavior get(String id) {
        return id == null ? TowerBehavior.NONE : BEHAVIORS.getOrDefault(id, TowerBehavior.NONE);
    }
}
