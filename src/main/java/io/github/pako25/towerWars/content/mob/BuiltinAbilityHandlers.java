package io.github.pako25.towerWars.content.mob;

import io.github.pako25.towerWars.domain.mob.AbilityIds;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Pure, Bukkit-free defaults for the builtin ability ids, recording their effects
 * into an {@link AbilityEffectLog} and returning explicit {@link DeathOutcome}s.
 *
 * <p>The Bukkit adapter can either replace these handlers or consume the log/outcome
 * to drive live entities. Death stun and death split both fire: stun records a
 * {@code stun} effect and split contributes {@code spawnSplits}.</p>
 */
public final class BuiltinAbilityHandlers {

    public static final String TRIGGER_TICK = "tick";
    public static final String TRIGGER_ON_HIT = "on_hit";
    public static final String TRIGGER_DEATH = "death";

    private final AbilityEffectLog log;

    public BuiltinAbilityHandlers(AbilityEffectLog log) {
        if (log == null) throw new IllegalArgumentException("log must not be null");
        this.log = log;
    }

    public AbilityEffectLog log() {
        return log;
    }

    /** Installs all builtin handlers into {@code registry}. */
    public void install(AbilityRegistry registry) {
        if (registry == null) throw new IllegalArgumentException("registry must not be null");

        registry.registerTick(AbilityIds.HEAL, ctx -> emit(AbilityIds.HEAL, TRIGGER_TICK, "heal", ctx));
        registry.registerTick(AbilityIds.WEB, ctx -> emit(AbilityIds.WEB, TRIGGER_TICK, "web", ctx));
        registry.registerTick(AbilityIds.SLOW, ctx -> emit(AbilityIds.SLOW, TRIGGER_TICK, "slow", ctx));
        registry.registerTick(AbilityIds.BLIND, ctx -> emit(AbilityIds.BLIND, TRIGGER_TICK, "blind", ctx));

        registry.registerOnHit(AbilityIds.TP_ON_HIT,
                ctx -> emit(AbilityIds.TP_ON_HIT, TRIGGER_ON_HIT, "tp", ctx));

        registry.registerDeath(AbilityIds.SPLIT, DeathOutcome.PRIORITY_SPLIT, ctx -> {
            emit(AbilityIds.SPLIT, TRIGGER_DEATH, "split", ctx);
            int count = ctx.intParam("count", 3);
            return DeathOutcome.spawnSplits(count, DeathOutcome.PRIORITY_SPLIT);
        });
        registry.registerDeath(AbilityIds.STUN, DeathOutcome.PRIORITY_EFFECT, ctx -> {
            emit(AbilityIds.STUN, TRIGGER_DEATH, "stun", ctx);
            return DeathOutcome.effect(DeathOutcome.PRIORITY_EFFECT);
        });
        registry.registerDeath(AbilityIds.RESPAWN, DeathOutcome.PRIORITY_RESPAWN, ctx -> {
            emit(AbilityIds.RESPAWN, TRIGGER_DEATH, "respawn", ctx);
            return DeathOutcome.cancelDespawn(DeathOutcome.PRIORITY_RESPAWN);
        });
    }

    public static AbilityRegistry createInstalled() {
        AbilityRegistry registry = new AbilityRegistry();
        new BuiltinAbilityHandlers(new AbilityEffectLog()).install(registry);
        return registry;
    }

    private void emit(String abilityId, String trigger, String effect, MobAbilityContext ctx) {
        Map<String, Object> params = new LinkedHashMap<>(ctx.params());
        params.put("mobId", ctx.mobId());
        params.put("tick", ctx.tick());
        params.put("source", ctx.source());
        log.record(abilityId, trigger, effect, params);
    }
}
