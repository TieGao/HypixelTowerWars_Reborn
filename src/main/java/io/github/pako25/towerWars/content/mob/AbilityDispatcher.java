package io.github.pako25.towerWars.content.mob;

import io.github.pako25.towerWars.domain.mob.AbilityIds;
import io.github.pako25.towerWars.domain.mob.AbilitySpec;
import io.github.pako25.towerWars.domain.mob.MobDefinition;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * Executes every matching handler for a trigger — never only the first.
 *
 * <p>Deterministic order: abilities in the order declared by the {@link MobDefinition},
 * and within each ability id handlers by descending priority then registration order.
 * Each handler receives a {@link MobAbilityContext} whose params contain the base
 * context params overlaid with the {@link AbilitySpec} params.</p>
 */
public final class AbilityDispatcher {

    private final AbilityRegistry registry;

    public AbilityDispatcher(AbilityRegistry registry) {
        if (registry == null) throw new IllegalArgumentException("registry must not be null");
        this.registry = registry;
    }

    public AbilityRegistry registry() {
        return registry;
    }

    /** Runs all tick handlers and returns the executed ability ids in execution order. */
    public List<String> dispatchTick(MobDefinition definition, MobAbilityContext context) {
        return dispatchTick(definition == null ? List.of() : definition.abilities(), context);
    }

    public List<String> dispatchTick(Collection<AbilitySpec> abilities, MobAbilityContext context) {
        List<String> executed = new ArrayList<>();
        for (AbilitySpec spec : abilities(abilities)) {
            List<TickAbilityHandler> handlers = registry.tickHandlers(spec.typeId());
            for (TickAbilityHandler handler : handlers) {
                handler.onTick(scope(context, spec));
                executed.add(spec.typeId());
            }
        }
        return executed;
    }

    /** Runs all on-hit handlers and returns the executed ability ids in execution order. */
    public List<String> dispatchOnHit(MobDefinition definition, MobAbilityContext context) {
        return dispatchOnHit(definition == null ? List.of() : definition.abilities(), context);
    }

    public List<String> dispatchOnHit(Collection<AbilitySpec> abilities, MobAbilityContext context) {
        List<String> executed = new ArrayList<>();
        for (AbilitySpec spec : abilities(abilities)) {
            List<OnHitAbilityHandler> handlers = registry.onHitHandlers(spec.typeId());
            for (OnHitAbilityHandler handler : handlers) {
                handler.onHit(scope(context, spec));
                executed.add(spec.typeId());
            }
        }
        return executed;
    }

    /** Runs all death handlers and aggregates their {@link DeathOutcome}s. */
    public DeathOutcome dispatchDeath(MobDefinition definition, MobAbilityContext context) {
        return dispatchDeath(definition == null ? List.of() : definition.abilities(), context);
    }

    public DeathOutcome dispatchDeath(Collection<AbilitySpec> abilities, MobAbilityContext context) {
        DeathOutcome outcome = DeathOutcome.none();
        for (AbilitySpec spec : abilities(abilities)) {
            for (DeathAbilityHandler handler : registry.deathHandlers(spec.typeId())) {
                DeathOutcome contribution = handler.onDeath(scope(context, spec));
                outcome = outcome.mergedWith(contribution);
            }
        }
        return outcome;
    }

    private static List<AbilitySpec> abilities(Collection<AbilitySpec> source) {
        return source == null ? List.of() : new ArrayList<>(source);
    }

    private static MobAbilityContext scope(MobAbilityContext base, AbilitySpec spec) {
        MobAbilityContext ctx = base == null ? new MobAbilityContext("unknown", 0L) : base;
        return ctx.withParams(spec.params());
    }

    /** Convenience: canonical id of an ability (or the raw string when unknown). */
    public static String normalizeAbilityId(String id) {
        String canonical = AbilityIds.canonical(id);
        return canonical == null ? id : canonical;
    }
}
