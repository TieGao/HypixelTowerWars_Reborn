package io.github.pako25.towerWars.domain.status;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Instance-owned registry of {@link StatusEffectType}s. */
public final class StatusEffectRegistry {

    public static final StatusEffectType SLOW = new StatusEffectType(
            StatusCategories.SLOW, Set.of(StatusCategories.DEBUFF, StatusCategories.SLOW),
            StackingStrategy.STRONGEST_WINS, 20);
    public static final StatusEffectType WEB = new StatusEffectType(
            StatusCategories.WEB, Set.of(StatusCategories.DEBUFF, StatusCategories.CROWD_CONTROL, StatusCategories.WEB),
            StackingStrategy.STRONGEST_WINS, 40);
    public static final StatusEffectType STUN = new StatusEffectType(
            StatusCategories.STUN, Set.of(StatusCategories.DEBUFF, StatusCategories.CROWD_CONTROL, StatusCategories.STUN),
            StackingStrategy.REFRESH, 40);
    public static final StatusEffectType FREEZE = new StatusEffectType(
            StatusCategories.FREEZE, Set.of(StatusCategories.DEBUFF, StatusCategories.CROWD_CONTROL, StatusCategories.FREEZE),
            StackingStrategy.REFRESH, 20);
    public static final StatusEffectType BLIND = new StatusEffectType(
            StatusCategories.BLIND, Set.of(StatusCategories.DEBUFF, StatusCategories.BLIND),
            StackingStrategy.REFRESH, 100);
    public static final StatusEffectType WEAKNESS = new StatusEffectType(
            StatusCategories.WEAKNESS, Set.of(StatusCategories.DEBUFF, StatusCategories.WEAKNESS),
            StackingStrategy.REFRESH, 20);
    public static final StatusEffectType FATIGUE = new StatusEffectType(
            StatusCategories.FATIGUE, Set.of(StatusCategories.DEBUFF, StatusCategories.FATIGUE),
            StackingStrategy.REFRESH, 40);
    public static final StatusEffectType BURN = new StatusEffectType(
            StatusCategories.BURN, Set.of(StatusCategories.DEBUFF, StatusCategories.BURN),
            StackingStrategy.REFRESH, 100);

    private final Map<String, StatusEffectType> types = new LinkedHashMap<>();

    public StatusEffectRegistry() {
        this(true);
    }

    public StatusEffectRegistry(boolean includeBuiltins) {
        if (includeBuiltins) {
            for (StatusEffectType type : List.of(SLOW, WEB, STUN, FREEZE, BLIND, WEAKNESS, FATIGUE, BURN)) {
                register(type);
            }
        }
    }

    public boolean register(StatusEffectType type) {
        if (type == null) throw new IllegalArgumentException("type must not be null");
        return types.putIfAbsent(type.id(), type) == null;
    }

    public StatusEffectType get(String id) {
        return id == null ? null : types.get(id.trim().toUpperCase(Locale.ROOT));
    }

    public boolean contains(String id) {
        return get(id) != null;
    }

    public Collection<StatusEffectType> all() {
        return Collections.unmodifiableCollection(types.values());
    }

    public Set<String> ids() {
        return Set.copyOf(new LinkedHashSet<>(types.keySet()));
    }

    public static StatusEffectRegistry builtin() {
        return new StatusEffectRegistry();
    }
}
