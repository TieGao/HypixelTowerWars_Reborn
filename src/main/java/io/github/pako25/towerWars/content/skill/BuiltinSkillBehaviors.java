package io.github.pako25.towerWars.content.skill;

import io.github.pako25.towerWars.audio.SoundCue;
import io.github.pako25.towerWars.skill.SkillRules;
import io.github.pako25.towerWars.application.skill.FireballSkillHandler;
import io.github.pako25.towerWars.application.skill.OverChargeBuffService;
import io.github.pako25.towerWars.application.skill.PortalSkillHandler;
import io.github.pako25.towerWars.domain.skill.SkillIds;
import io.github.pako25.towerWars.domain.skill.SkillTarget;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Built-in behaviours wired by stable id from {@code SkillDefinition.behaviorId()}.
 * Effect logic uses only the Bukkit-free context ports; stateful Bukkit
 * collaborators are reached via {@code unwrap}.
 */
public final class BuiltinSkillBehaviors {

    private static final SkillBehavior FIREBALL = new SkillBehavior() {
        @Override
        public boolean cast(SkillCastContext context) {
            FireballSkillHandler handler = context.unwrap(FireballSkillHandler.class);
            return handler != null && handler.cast(context);
        }

        @Override
        public void tick(SkillTickContext context) {
            FireballSkillHandler handler = context.unwrap(FireballSkillHandler.class);
            if (handler != null) handler.tick(context);
        }

        @Override
        public void cleanup(SkillCleanupContext context) {
            FireballSkillHandler handler = context.unwrap(FireballSkillHandler.class);
            if (handler != null && "game_end".equals(context.reason())) handler.clear();
        }
    };

    private static final SkillBehavior FREEZE = new SkillBehavior() {
        @Override
        public boolean cast(SkillCastContext context) {
            List<SkillTarget> targets = context.targets().find("lane_alive", 0, 0, 0, 0);
            int seconds = Math.max(1, context.configInt("freeze.duration_seconds", 5));
            int count = 0;
            for (SkillTarget target : targets) {
                context.status().stun(target.id(), seconds);
                count++;
            }
            if (count == 0) {
                context.messages().send(context.casterId(), "skill.no_targets");
                return false;
            }
            context.messages().send(context.casterId(), "skill.freeze.cast", count, seconds);
            context.sounds().play(context.laneId(), SoundCue.SKILL_FREEZE.id());
            return true;
        }
    };

    private static final SkillBehavior NUKE = new SkillBehavior() {
        @Override
        public boolean cast(SkillCastContext context) {
            List<SkillTarget> targets = context.targets().find("lane_alive", 0, 0, 0, 0);
            double maxHealthPercent = SkillRules.clampFraction(
                    context.configDouble("nuke.max_health_percent", 0.5));
            double deathRiderFraction = SkillRules.clampFraction(
                    context.configDouble("nuke.death_rider_multiplier", 0.0));
            boolean ghastImmune = context.configBoolean("nuke.ghast_immune", true);

            int affected = 0;
            for (SkillTarget target : targets) {
                if (target.maxHealth() <= 0) continue;
                int damage = SkillRules.nukeDamageForMob(
                        target.maxHealth(),
                        maxHealthPercent,
                        "DEATH_RIDER".equals(target.subtype()),
                        deathRiderFraction,
                        "GHAST".equals(target.subtype()),
                        ghastImmune);
                if (damage <= 0) continue;
                // Nuke bypasses absorbers; boss immunity is decided above by config.
                if (context.damage().damage(target.id(), damage, true)) affected++;
            }
            if (affected == 0) {
                context.messages().send(context.casterId(), "skill.no_targets");
                return false;
            }
            context.messages().send(context.casterId(), "skill.nuke.cast", affected);
            context.sounds().play(context.laneId(), SoundCue.SKILL_NUKE.id());
            return true;
        }
    };

    private static final SkillBehavior COSMIC_ANOMALY = new SkillBehavior() {
        @Override
        public boolean cast(SkillCastContext context) {
            PortalSkillHandler handler = context.unwrap(PortalSkillHandler.class);
            return handler != null && handler.cast(context);
        }

        @Override
        public void tick(SkillTickContext context) {
            PortalSkillHandler handler = context.unwrap(PortalSkillHandler.class);
            if (handler != null) handler.tick(context);
        }

        @Override
        public void cleanup(SkillCleanupContext context) {
            PortalSkillHandler handler = context.unwrap(PortalSkillHandler.class);
            if (handler != null) handler.clear();
        }
    };

    private static final SkillBehavior OVERCHARGE = new SkillBehavior() {
        @Override
        public boolean cast(SkillCastContext context) {
            OverChargeBuffService service = context.unwrap(OverChargeBuffService.class);
            return service != null && service.cast(context);
        }
    };

    private static final Map<String, SkillBehavior> BEHAVIORS = Map.of(
            SkillIds.FIREBALL, FIREBALL,
            SkillIds.FREEZE, FREEZE,
            SkillIds.NUKE, NUKE,
            SkillIds.COSMIC_ANOMALY, COSMIC_ANOMALY,
            SkillIds.OVERCHARGE, OVERCHARGE);

    private BuiltinSkillBehaviors() {
    }

    public static SkillBehavior get(String id) {
        return id == null ? SkillBehavior.NONE : BEHAVIORS.getOrDefault(id, SkillBehavior.NONE);
    }

    public static Set<String> ids() {
        return BEHAVIORS.keySet();
    }
}
