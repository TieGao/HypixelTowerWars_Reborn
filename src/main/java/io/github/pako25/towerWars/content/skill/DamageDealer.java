package io.github.pako25.towerWars.content.skill;

/** Port for applying skill damage to a target id; returns true when damage landed. */
@FunctionalInterface
public interface DamageDealer {

    boolean damage(String targetId, int amount, boolean bypassAbsorber);
}
