package io.github.pako25.towerWars.content.mob;

import io.github.pako25.towerWars.domain.mob.AbilityIds;
import io.github.pako25.towerWars.domain.mob.AbilitySpec;
import io.github.pako25.towerWars.domain.mob.MobDefinition;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AbilityDispatcherTest {

    private static MobDefinition definition(String id, AbilitySpec... abilities) {
        return new MobDefinition(id, "ZOMBIE", 300, 3.0, 1, "", false,
                List.of(), List.of(), List.of(abilities), Map.of());
    }

    @Test
    void deathSimultaneouslySplitAndStunBothTrigger() {
        AbilityEffectLog log = new AbilityEffectLog();
        AbilityDispatcher dispatcher = new AbilityDispatcher(AbilityRegistry.builtin(log));
        MobDefinition zombie = definition("ZOMBIE",
                new AbilitySpec(AbilityIds.SPLIT, Map.of("count", 3)),
                new AbilitySpec(AbilityIds.STUN, Map.of("range", 5, "duration", 2)));

        DeathOutcome outcome = dispatcher.dispatchDeath(zombie,
                new MobAbilityContext("ZOMBIE", 42L, "TOWER"));

        assertTrue(log.contains("split"), "split must trigger on death");
        assertTrue(log.contains("stun"), "stun must trigger on the same death");
        assertEquals(List.of("split", "stun"), log.ofTrigger("death").stream().map(e -> e.effect()).toList());
        assertEquals(3, outcome.spawnSplits());
        assertFalse(outcome.cancelDespawn());
        assertEquals(DeathOutcome.PRIORITY_SPLIT, outcome.priority());
    }

    @Test
    void tickHealAndWebBothTrigger() {
        AbilityEffectLog log = new AbilityEffectLog();
        AbilityDispatcher dispatcher = new AbilityDispatcher(AbilityRegistry.builtin(log));
        MobDefinition priestWeb = definition("PRIEST_WEB",
                new AbilitySpec(AbilityIds.HEAL, Map.of("factor", 0.2, "range", 5)),
                new AbilitySpec(AbilityIds.WEB, Map.of("amplifier", 1.0, "range", 5, "duration", 2)));

        List<String> executed = dispatcher.dispatchTick(priestWeb,
                new MobAbilityContext("PRIEST_WEB", 12L, "TICK"));

        assertEquals(List.of("heal", "web"), executed);
        assertTrue(log.contains("heal"));
        assertTrue(log.contains("web"));
        assertEquals(0.2, log.ofAbility("heal").getFirst().params().get("factor"));
        assertEquals(5, log.ofAbility("web").getFirst().params().get("range"));
    }

    @Test
    void deterministicOrderUsesPriorityThenRegistrationOrder() {
        AbilityRegistry registry = new AbilityRegistry();
        List<String> calls = new ArrayList<>();
        registry.registerTick("combo", 1, ctx -> calls.add("low"));
        registry.registerTick("combo", 5, ctx -> calls.add("high-first"));
        registry.registerTick("combo", 5, ctx -> calls.add("high-second"));
        registry.registerTick("combo", 0, ctx -> calls.add("default"));

        AbilityDispatcher dispatcher = new AbilityDispatcher(registry);
        dispatcher.dispatchTick(definition("ZOMBIE", new AbilitySpec("combo")),
                new MobAbilityContext("ZOMBIE", 1L));

        assertEquals(List.of("high-first", "high-second", "low", "default"), calls);
    }

    @Test
    void onHitMulticastRunsAllHandlersAndSeesSpecParams() {
        AbilityRegistry registry = new AbilityRegistry();
        List<Integer> distances = new ArrayList<>();
        registry.registerOnHit(AbilityIds.TP_ON_HIT, ctx -> distances.add(ctx.intParam("distance", -1)));
        registry.registerOnHit(AbilityIds.TP_ON_HIT, ctx -> distances.add(ctx.intParam("distance", -1) * 2));
        AbilityDispatcher dispatcher = new AbilityDispatcher(registry);

        List<String> executed = dispatcher.dispatchOnHit(
                definition("ENDERMITE", new AbilitySpec(AbilityIds.TP_ON_HIT, Map.of("distance", 5))),
                new MobAbilityContext("ENDERMITE", 9L, "TOWER"));

        assertEquals(List.of(AbilityIds.TP_ON_HIT, AbilityIds.TP_ON_HIT), executed);
        assertEquals(List.of(5, 10), distances);
    }

    @Test
    void deathOutcomeAggregatesCancelDespawnSplitsAndPriority() {
        AbilityRegistry registry = new AbilityRegistry();
        registry.registerDeath(AbilityIds.SPLIT, DeathOutcome.PRIORITY_SPLIT,
                ctx -> DeathOutcome.spawnSplits(ctx.intParam("count", 3), DeathOutcome.PRIORITY_SPLIT));
        registry.registerDeath(AbilityIds.STUN, DeathOutcome.PRIORITY_EFFECT,
                ctx -> DeathOutcome.effect(DeathOutcome.PRIORITY_EFFECT));
        registry.registerDeath(AbilityIds.RESPAWN, DeathOutcome.PRIORITY_RESPAWN,
                ctx -> DeathOutcome.cancelDespawn(DeathOutcome.PRIORITY_RESPAWN));

        DeathOutcome outcome = new AbilityDispatcher(registry).dispatchDeath(
                definition("GHAST",
                        new AbilitySpec(AbilityIds.SPLIT, Map.of("count", 3)),
                        new AbilitySpec(AbilityIds.STUN),
                        new AbilitySpec(AbilityIds.RESPAWN)),
                new MobAbilityContext("GHAST", 7L, "SKILL"));

        assertTrue(outcome.cancelDespawn());
        assertEquals(3, outcome.spawnSplits());
        assertEquals(DeathOutcome.PRIORITY_RESPAWN, outcome.priority());
        assertEquals(new DeathOutcome(true, 3, DeathOutcome.PRIORITY_RESPAWN),
                DeathOutcome.NONE.mergedWith(DeathOutcome.spawnSplits(3, 10))
                        .mergedWith(DeathOutcome.cancelDespawn(100)));
    }
}
