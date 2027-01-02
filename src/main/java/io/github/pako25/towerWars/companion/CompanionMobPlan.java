package io.github.pako25.towerWars.companion;

import io.github.pako25.towerWars.arena.MobType;

/**
 * One monster purchase the companion AI wants to make.
 *
 * @param type   monster to send
 * @param cost   gold the summon will charge
 * @param income income the summon will award
 */
public record CompanionMobPlan(MobType type, int cost, int income) {

    public CompanionMobPlan {
        if (type == null) throw new IllegalArgumentException("type is required");
        if (cost < 0) cost = 0;
        if (income < 0) income = 0;
    }
}
