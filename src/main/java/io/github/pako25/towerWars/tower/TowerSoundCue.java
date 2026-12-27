package io.github.pako25.towerWars.tower;

import io.github.pako25.towerWars.audio.SoundCue;

/**
 * Maps tower types to their attack cue. Lives on the tower side so the
 * {@code Audio} package stays free of domain/tower types.
 */
public final class TowerSoundCue {

    private TowerSoundCue() {
    }

    /** Attack cue for a tower type, or {@code null} for a non-attacking support tower. */
    public static SoundCue attackCueFor(TowerType type) {
        if (type == null) return null;
        return switch (type) {
            case ARCHER -> SoundCue.TOWER_ATTACK_ARCHER;
            case SLIME -> SoundCue.TOWER_ATTACK_SLIME;
            case MAGMA -> SoundCue.TOWER_ATTACK_MAGMA;
            case WITCH -> SoundCue.TOWER_ATTACK_WITCH;
            case ENDERMAN -> SoundCue.TOWER_ATTACK_ENDERMAN;
            case GUARDIAN -> SoundCue.TOWER_ATTACK_GUARDIAN;
            case TESLA -> SoundCue.TOWER_ATTACK_TESLA;
            case VILLAGER -> null;
        };
    }
}
