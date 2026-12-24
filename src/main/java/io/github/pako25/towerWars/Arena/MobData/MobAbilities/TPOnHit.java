package io.github.pako25.towerWars.Arena.MobData.MobAbilities;

import io.github.pako25.towerWars.Arena.TWMob;
import io.github.pako25.towerWars.Audio.GameSounds;
import io.github.pako25.towerWars.Audio.SoundCue;

public class TPOnHit implements OnHitAbility {

    private final TWMob twMob;
    private final int distance;

    public TPOnHit(int distance, TWMob twMob) {
        this.twMob = twMob;
        this.distance = distance;
    }

    @Override
    public void onHit() {
        // Fast-firing towers can hit an Endermite several times per second;
        // cap the teleport cue to two per ~50 ms window.
        GameSounds.playThrottled(twMob.getTrack().getOnlinePlayers(), SoundCue.MOB_BLINK, 2);
        twMob.getMobNavigation().skipBlocks(distance);
    }

    @Override
    public boolean isAbilityType(AbilityTypes abilityType) {
        return abilityType == AbilityTypes.HIT;
    }
}
