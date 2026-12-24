package io.github.pako25.towerWars.content.skill;

/**
 * Bukkit-free teardown input for {@link SkillBehavior#cleanup(SkillCleanupContext)}.
 * The reason is one of {@code stop}, {@code game_end}, {@code player_leave}.
 */
public interface SkillCleanupContext {

    String reason();

    ParticleSpawner particles();

    MessageSender messages();

    default <T> T unwrap(Class<T> type) {
        return null;
    }
}
