package io.github.pako25.towerWars.content.skill;

/** Port for status effects that are neither plain damage nor particles. */
public interface StatusEffectApplier {

    void stun(String targetId, int seconds);

    void swallow(String targetId, boolean rewardOnSwallow);
}
