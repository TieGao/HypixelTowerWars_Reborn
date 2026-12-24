package io.github.pako25.towerWars.domain.status;

import io.github.pako25.towerWars.application.status.StatusEffectService;
import io.github.pako25.towerWars.domain.status.DamageRedirectPolicy.RedirectCandidate;
import io.github.pako25.towerWars.domain.status.StatusEffectContainer.AddResult;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StatusEffectContainerTest {

    /** A brand-new debuff unknown to the registry when VillagerAura immunity was granted. */
    private static final StatusEffectType GRAVITY_PULL = new StatusEffectType(
            "GRAVITY_PULL", Set.of(StatusCategories.DEBUFF, StatusCategories.CROWD_CONTROL),
            StackingStrategy.REFRESH, 30);

    @Test
    void debuffCategoryImmunityAutomaticallyCoversNewCrowdControlDebuff() {
        StatusEffectContainer container = new StatusEffectContainer();
        container.grantVillagerAuraImmunity();

        assertEquals(AddResult.IMMUNE, container.add(GRAVITY_PULL, 1, 30, "WITCH"));
        assertEquals(AddResult.IMMUNE, container.add(StatusEffectRegistry.FREEZE, 1, 20, "BLAZE"));
        assertEquals(AddResult.IMMUNE, container.add("WEB", 1, 40, "SPIDER"));
        assertEquals(0, container.size());
        assertFalse(container.hasCategory(StatusCategories.CROWD_CONTROL));
        assertTrue(container.hasImmunity(StatusCategories.VILLAGER_AURA_IMMUNITY));

        // A non-debuff effect is still allowed.
        StatusEffectType auraBuff = new StatusEffectType("AURA_BUFF", Set.of("BUFF"),
                StackingStrategy.REFRESH, 100);
        assertEquals(AddResult.ADDED, container.add(auraBuff, 1, 100, "VILLAGER"));
        assertTrue(container.hasTag("BUFF"));
    }

    @Test
    void stackingStrategiesAndCategoryPriority() {
        StatusEffectContainer container = new StatusEffectContainer();

        // STRONGEST_WINS: weaker slow cannot overwrite a stronger slow.
        assertEquals(AddResult.ADDED, container.add(StatusEffectRegistry.SLOW, 2, 20, "SLIME"));
        assertEquals(AddResult.REJECTED_WEAKER, container.add(StatusEffectRegistry.SLOW, 1, 30, "WEB"));
        assertEquals(AddResult.REFRESHED, container.add(StatusEffectRegistry.SLOW, 3, 10, "SLIME"));
        assertEquals(3, container.get("SLOW").amplifier());
        assertEquals(10, container.get("SLOW").remainingTicks(), "stronger application wins outright");
        assertEquals(3, container.categoryAmplifier(StatusCategories.SLOW));
        assertEquals("SLOW", container.strongestInCategory(StatusCategories.SLOW).typeId());

        // REFRESH keeps the longer timer and stronger amplifier.
        assertEquals(AddResult.ADDED, container.add(StatusEffectRegistry.STUN, 1, 20, "VOLCANO"));
        assertEquals(AddResult.REFRESHED, container.add(StatusEffectRegistry.STUN, 1, 40, "VOLCANO"));
        assertEquals(40, container.get("STUN").remainingTicks());
        assertTrue(container.hasCategory(StatusCategories.CROWD_CONTROL));

        // STACK_AMPLIFIER and STACK_DURATION.
        StatusEffectType stackAmp = new StatusEffectType("POISON", Set.of(StatusCategories.DEBUFF),
                StackingStrategy.STACK_AMPLIFIER, 10);
        assertEquals(AddResult.ADDED, container.add(stackAmp, 2, 10, "WITCH"));
        assertEquals(AddResult.STACKED, container.add(stackAmp, 3, 15, "WITCH"));
        assertEquals(5, container.get("POISON").amplifier());
        assertEquals(15, container.get("POISON").remainingTicks());

        StatusEffectType stackDuration = new StatusEffectType("BLEED", Set.of(StatusCategories.DEBUFF),
                StackingStrategy.STACK_DURATION, 10);
        assertEquals(AddResult.ADDED, container.add(stackDuration, 1, 10, "SKELETON"));
        assertEquals(AddResult.STACKED, container.add(stackDuration, 3, 25, "SKELETON"));
        assertEquals(3, container.get("BLEED").amplifier());
        assertEquals(35, container.get("BLEED").remainingTicks());
    }

    @Test
    void tickExpiresEffectsAndSnapshotIsImmutable() {
        StatusEffectContainer container = new StatusEffectContainer();
        container.add(StatusEffectRegistry.STUN, 1, 3, "CREEPER");
        assertEquals(1, container.size());
        assertEquals(3, container.snapshot().getFirst().remainingTicks());
        assertThrows(UnsupportedOperationException.class, () -> container.snapshot().clear());

        assertTrue(container.tick().isEmpty());
        assertEquals(2, container.get("STUN").remainingTicks());
        assertTrue(container.tick().isEmpty());
        assertEquals(1, container.get("STUN").remainingTicks());

        List<StatusEffectInstance> expired = container.tick();
        assertEquals(1, expired.size());
        assertEquals("STUN", expired.getFirst().typeId());
        assertEquals(0, container.size());
        assertTrue(container.snapshot().isEmpty());
        assertFalse(container.hasCategory(StatusCategories.CROWD_CONTROL));
    }

    @Test
    void serviceRedirectsDebuffToNearestGhastShieldAndHonoursImmunity() {
        StatusEffectService service = new StatusEffectService();
        RedirectCandidate ghast = new RedirectCandidate("GHAST", 4.0, true,
                Set.of(StatusCategories.GHAST_SHIELD), Set.of(StatusCategories.FATIGUE));

        assertEquals(StatusEffectService.ApplyResult.APPLIED_TO_SHIELD,
                service.apply("ZOMBIE", StatusEffectRegistry.WEB, 1, 40, "BLACK_SPIDER",
                        List.of(ghast)));
        assertFalse(service.container("ZOMBIE").has("WEB"));
        assertTrue(service.container("GHAST").has("WEB"));

        // Ghast is immune to Fatigue: the effect is absorbed and lands nowhere.
        assertEquals(StatusEffectService.ApplyResult.REDIRECTED_TO_IMMUNE_SHIELD,
                service.apply("ZOMBIE", StatusEffectRegistry.FATIGUE, 1, 40, "GUARDIAN",
                        List.of(ghast)));

        // VillagerAura immunity blocks the effect on the target before redirection.
        service.grantVillagerAuraImmunity("WOLF");
        assertEquals(StatusEffectService.ApplyResult.IMMUNE,
                service.apply("WOLF", GRAVITY_PULL, 1, 30, "WITCH", List.of(ghast)));

        // Without a shield, the debuff lands on the target.
        assertEquals(StatusEffectService.ApplyResult.APPLIED_TO_TARGET,
                service.apply("ZOMBIE", StatusEffectRegistry.SLOW, 2, 20, "SLIME"));
        assertEquals(2, service.container("ZOMBIE").categoryAmplifier(StatusCategories.SLOW));
    }
}
