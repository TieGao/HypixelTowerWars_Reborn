package io.github.pako25.towerWars.content.skill;

/** Port for playing a stable sound-cue id to a lane or player. */
@FunctionalInterface
public interface SoundPlayer {

    void play(String laneId, String cueId);
}
