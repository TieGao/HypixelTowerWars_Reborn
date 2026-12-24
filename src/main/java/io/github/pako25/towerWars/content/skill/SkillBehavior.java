package io.github.pako25.towerWars.content.skill;

/**
 * Behaviour hooks attached to a {@link io.github.pako25.towerWars.domain.skill.SkillDefinition}.
 *
 * <p>The application dispatches casts, ticks and teardown by the definition's
 * {@code behaviorId} and never switches on a fixed skill enum. New skills only
 * need a definition and a behaviour registered under a new id.</p>
 */
public interface SkillBehavior {

    /** No-op behaviour for unknown or unimplemented ids. */
    SkillBehavior NONE = new SkillBehavior() {
        @Override
        public boolean cast(SkillCastContext context) {
            return false;
        }
    };

    /**
     * Attempts to cast the skill.
     *
     * @return true when the cast succeeded and the cooldown should be applied
     */
    boolean cast(SkillCastContext context);

    default void tick(SkillTickContext context) {
    }

    default void cleanup(SkillCleanupContext context) {
    }
}
