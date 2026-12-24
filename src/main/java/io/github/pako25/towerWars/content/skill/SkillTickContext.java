package io.github.pako25.towerWars.content.skill;

/** Bukkit-free periodic tick input for {@link SkillBehavior#tick(SkillTickContext)}. */
public interface SkillTickContext {

    int currentTick();

    int configInt(String path, int fallback);

    boolean configBoolean(String path, boolean fallback);

    ParticleSpawner particles();

    MessageSender messages();

    SoundPlayer sounds();

    default <T> T unwrap(Class<T> type) {
        return null;
    }
}
