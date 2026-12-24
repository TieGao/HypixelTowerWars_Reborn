package io.github.pako25.towerWars.content.mob;

/** Multicast handler for periodic (tick) abilities. */
@FunctionalInterface
public interface TickAbilityHandler {
    void onTick(MobAbilityContext context);
}
