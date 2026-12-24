package io.github.pako25.towerWars.content.mob;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Instance-owned registry of multicast ability handlers keyed by stable ability id.
 *
 * <p>Multiple handlers may be registered for the same id and trigger; none of them
 * short-circuits another. Execution order within one ability id is deterministic:
 * higher {@code priority} first, then registration insertion order.</p>
 */
public final class AbilityRegistry {

    public static final int DEFAULT_PRIORITY = 0;

    private record Registration<T>(String abilityId, int priority, long sequence, T handler) {
    }

    private final Map<String, List<Registration<TickAbilityHandler>>> tick = new LinkedHashMap<>();
    private final Map<String, List<Registration<OnHitAbilityHandler>>> onHit = new LinkedHashMap<>();
    private final Map<String, List<Registration<DeathAbilityHandler>>> death = new LinkedHashMap<>();
    private long nextSequence = 0;

    public AbilityRegistry registerTick(String abilityId, TickAbilityHandler handler) {
        return registerTick(abilityId, DEFAULT_PRIORITY, handler);
    }

    public AbilityRegistry registerTick(String abilityId, int priority, TickAbilityHandler handler) {
        add(tick, abilityId, priority, handler);
        return this;
    }

    public AbilityRegistry registerOnHit(String abilityId, OnHitAbilityHandler handler) {
        return registerOnHit(abilityId, DEFAULT_PRIORITY, handler);
    }

    public AbilityRegistry registerOnHit(String abilityId, int priority, OnHitAbilityHandler handler) {
        add(onHit, abilityId, priority, handler);
        return this;
    }

    public AbilityRegistry registerDeath(String abilityId, DeathAbilityHandler handler) {
        return registerDeath(abilityId, DEFAULT_PRIORITY, handler);
    }

    public AbilityRegistry registerDeath(String abilityId, int priority, DeathAbilityHandler handler) {
        add(death, abilityId, priority, handler);
        return this;
    }

    public List<TickAbilityHandler> tickHandlers(String abilityId) {
        return ordered(tick, abilityId).stream().map(Registration::handler).toList();
    }

    public List<OnHitAbilityHandler> onHitHandlers(String abilityId) {
        return ordered(onHit, abilityId).stream().map(Registration::handler).toList();
    }

    public List<DeathAbilityHandler> deathHandlers(String abilityId) {
        return ordered(death, abilityId).stream().map(Registration::handler).toList();
    }

    public Set<String> registeredAbilityIds() {
        Set<String> ids = new LinkedHashSet<>();
        ids.addAll(tick.keySet());
        ids.addAll(onHit.keySet());
        ids.addAll(death.keySet());
        return ids;
    }

    /** Total number of registered handlers across all triggers. */
    public int size() {
        return tick.values().stream().mapToInt(List::size).sum()
                + onHit.values().stream().mapToInt(List::size).sum()
                + death.values().stream().mapToInt(List::size).sum();
    }

    /** Registry pre-populated with the builtin effect handlers and its own log. */
    public static AbilityRegistry builtin() {
        return BuiltinAbilityHandlers.createInstalled();
    }

    /** Registry pre-populated with builtin handlers recording into {@code log}. */
    public static AbilityRegistry builtin(AbilityEffectLog log) {
        AbilityRegistry registry = new AbilityRegistry();
        new BuiltinAbilityHandlers(log).install(registry);
        return registry;
    }

    private <T> void add(Map<String, List<Registration<T>>> map, String abilityId,
                         int priority, T handler) {
        if (abilityId == null || abilityId.isBlank()) {
            throw new IllegalArgumentException("abilityId must not be blank");
        }
        if (handler == null) throw new IllegalArgumentException("handler must not be null");
        map.computeIfAbsent(abilityId, ignored -> new ArrayList<>())
                .add(new Registration<>(abilityId, priority, nextSequence++, handler));
    }

    private <T> List<Registration<T>> ordered(Map<String, List<Registration<T>>> map, String abilityId) {
        List<Registration<T>> entries = abilityId == null ? List.of() : map.get(abilityId);
        if (entries == null || entries.isEmpty()) return List.of();
        return entries.stream()
                .sorted(Comparator.comparingInt(Registration<T>::priority).reversed()
                        .thenComparingLong(Registration<T>::sequence))
                .toList();
    }
}
