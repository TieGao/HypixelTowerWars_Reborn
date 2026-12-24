package io.github.pako25.towerWars.content.skill;

/**
 * Bukkit-free input for {@link SkillBehavior#cast(SkillCastContext)}.
 *
 * <p>All side effects go through the functional ports; {@link #unwrap(Class)}
 * is an explicit escape hatch used only by Bukkit adapters that own stateful
 * entities such as projectiles, portals and tower buffs.</p>
 */
public interface SkillCastContext {

    String skillId();

    String casterId();

    String laneId();

    int currentTick();

    int configInt(String path, int fallback);

    double configDouble(String path, double fallback);

    boolean configBoolean(String path, boolean fallback);

    ParticleSpawner particles();

    TargetFinder targets();

    DamageDealer damage();

    MessageSender messages();

    StatusEffectApplier status();

    SoundPlayer sounds();

    /** Returns an adapter-specific object (e.g. a handler) or null when unavailable. */
    default <T> T unwrap(Class<T> type) {
        return null;
    }
}
