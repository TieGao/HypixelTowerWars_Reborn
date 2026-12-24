package io.github.pako25.towerWars.content.tower;

import io.github.pako25.towerWars.Arena.TWMob;
import io.github.pako25.towerWars.Tower.Tower;

import java.util.Set;

/**
 * Behaviour hooks attached to a {@link io.github.pako25.towerWars.domain.tower.TowerDefinition}.
 *
 * <p>The engine calls these hooks by id and never casts to a concrete tower
 * subclass, so new towers with continuous attacks, support auras or custom
 * cleanup can be registered without editing {@code Tower} or {@code Track}.</p>
 */
public interface TowerBehavior {

    /** No-op behaviour for ordinary towers. */
    TowerBehavior NONE = new TowerBehavior() {
    };

    default void onContinuousTick(Tower tower) {
    }

    default void onSupportTick(Tower tower) {
    }

    default void onAttack(Tower tower, Set<TWMob> mobs) {
    }

    default void onCleanup(Tower tower) {
    }
}
