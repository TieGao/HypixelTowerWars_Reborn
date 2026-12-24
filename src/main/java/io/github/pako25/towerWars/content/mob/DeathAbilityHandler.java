package io.github.pako25.towerWars.content.mob;

/** Multicast handler for death abilities; return {@link DeathOutcome#none()} for pure effects. */
@FunctionalInterface
public interface DeathAbilityHandler {
    DeathOutcome onDeath(MobAbilityContext context);
}
