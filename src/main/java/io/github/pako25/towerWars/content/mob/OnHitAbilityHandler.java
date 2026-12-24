package io.github.pako25.towerWars.content.mob;

/** Multicast handler for on-hit abilities. */
@FunctionalInterface
public interface OnHitAbilityHandler {
    void onHit(MobAbilityContext context);
}
