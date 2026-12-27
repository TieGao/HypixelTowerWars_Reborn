package io.github.pako25.towerWars.arena.MobData.MobAbilities;

public interface DeathAbility extends MobAbility {
    boolean onDeath(boolean killed);
}
