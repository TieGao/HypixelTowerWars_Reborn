package io.github.pako25.towerWars.domain.status;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Mutable status-effect state for one entity, exposing an immutable snapshot view.
 *
 * <p>Immunity is category-driven: an immunity token matches either an effect's
 * {@link StatusEffectType#id()} or any of its categories. Granting
 * {@link StatusCategories#DEBUFF} (VillagerAura) therefore protects against all
 * current and future debuffs automatically, including new {@code CROWD_CONTROL}
 * debuffs, without editing any immunity list.</p>
 */
public final class StatusEffectContainer {

    public static final int MAX_AMPLIFIER = 10;

    public enum AddResult {
        ADDED,
        REFRESHED,
        STACKED,
        REJECTED_WEAKER,
        IMMUNE
    }

    private final StatusEffectRegistry registry;
    private final Map<String, StatusEffectInstance> active = new LinkedHashMap<>();
    private final Set<String> immunities = new LinkedHashSet<>();

    public StatusEffectContainer() {
        this(StatusEffectRegistry.builtin(), Set.of());
    }

    public StatusEffectContainer(Collection<String> immunities) {
        this(StatusEffectRegistry.builtin(), immunities);
    }

    public StatusEffectContainer(StatusEffectRegistry registry, Collection<String> immunities) {
        if (registry == null) throw new IllegalArgumentException("registry must not be null");
        this.registry = registry;
        if (immunities != null) {
            for (String immunity : immunities) addImmunity(immunity);
        }
    }

    /** Applies a typed effect; returns how it combined with existing state. */
    public AddResult add(StatusEffectType type, int amplifier, int durationTicks, String sourceId) {
        if (type == null) throw new IllegalArgumentException("type must not be null");
        if (isImmuneTo(type)) return AddResult.IMMUNE;
        if (durationTicks <= 0) return AddResult.REJECTED_WEAKER;
        int safeAmplifier = Math.min(MAX_AMPLIFIER, Math.max(0, amplifier));
        StatusEffectInstance candidate = new StatusEffectInstance(
                type.id(), safeAmplifier, durationTicks, sourceId, type.categories());
        StatusEffectInstance existing = active.get(type.id());
        if (existing == null) {
            active.put(type.id(), candidate);
            return AddResult.ADDED;
        }

        switch (type.stackingStrategy()) {
            case STRONGEST_WINS -> {
                if (candidate.amplifier() > existing.amplifier()
                        || (candidate.amplifier() == existing.amplifier()
                        && candidate.remainingTicks() > existing.remainingTicks())) {
                    active.put(type.id(), candidate);
                    return AddResult.REFRESHED;
                }
                return AddResult.REJECTED_WEAKER;
            }
            case REFRESH -> {
                active.put(type.id(), existing.withAmplifier(
                        Math.max(existing.amplifier(), candidate.amplifier())).withRemainingTicks(
                        Math.max(existing.remainingTicks(), candidate.remainingTicks())));
                return AddResult.REFRESHED;
            }
            case STACK_AMPLIFIER -> {
                int stacked = Math.min(MAX_AMPLIFIER, existing.amplifier() + candidate.amplifier());
                active.put(type.id(), existing.withAmplifier(stacked).withRemainingTicks(
                        Math.max(existing.remainingTicks(), candidate.remainingTicks())));
                return AddResult.STACKED;
            }
            case STACK_DURATION -> {
                active.put(type.id(), existing.withAmplifier(
                        Math.max(existing.amplifier(), candidate.amplifier())).withRemainingTicks(
                        existing.remainingTicks() + candidate.remainingTicks()));
                return AddResult.STACKED;
            }
            default -> throw new IllegalStateException("unhandled stacking strategy");
        }
    }

    /** Convenience overload using the type's {@link StatusEffectType#defaultDurationTicks()}. */
    public AddResult add(StatusEffectType type, int amplifier, String sourceId) {
        return add(type, amplifier, type.defaultDurationTicks(), sourceId);
    }

    /** Looks up a known type id in the registry and applies it. */
    public AddResult add(String typeId, int amplifier, int durationTicks, String sourceId) {
        StatusEffectType type = registry.get(typeId);
        if (type == null) throw new IllegalArgumentException("unknown status effect type '" + typeId + "'");
        return add(type, amplifier, durationTicks, sourceId);
    }

    public boolean remove(String typeId) {
        return typeId != null && active.remove(typeId.toUpperCase(Locale.ROOT)) != null;
    }

    /** Advances every active effect by one tick and returns the instances that expired. */
    public List<StatusEffectInstance> tick() {
        List<StatusEffectInstance> expired = new ArrayList<>();
        List<String> toRemove = new ArrayList<>();
        for (Map.Entry<String, StatusEffectInstance> entry : active.entrySet()) {
            int remaining = Math.max(0, entry.getValue().remainingTicks() - 1);
            if (remaining == 0) {
                expired.add(entry.getValue().withRemainingTicks(0));
                toRemove.add(entry.getKey());
            } else {
                entry.setValue(entry.getValue().withRemainingTicks(remaining));
            }
        }
        for (String key : toRemove) active.remove(key);
        return List.copyOf(expired);
    }

    /** Immutable snapshot of all active effects, in insertion order. */
    public List<StatusEffectInstance> snapshot() {
        return List.copyOf(active.values());
    }

    /** Immutable snapshot keyed by effect type id. */
    public Map<String, StatusEffectInstance> snapshotById() {
        return Collections.unmodifiableMap(new LinkedHashMap<>(active));
    }

    public StatusEffectInstance get(String typeId) {
        return typeId == null ? null : active.get(typeId.toUpperCase(Locale.ROOT));
    }

    public boolean has(String typeId) {
        return get(typeId) != null;
    }

    public boolean hasCategory(String category) {
        if (category == null) return false;
        String normalized = category.trim().toUpperCase(Locale.ROOT);
        for (StatusEffectInstance instance : active.values()) {
            if (instance.hasCategory(normalized)) return true;
        }
        return false;
    }

    /** Alias of {@link #hasCategory(String)} for the category-tag vocabulary. */
    public boolean hasTag(String tag) {
        return hasCategory(tag);
    }

    /** Highest-amplifier active effect carrying {@code category}, or null. */
    public StatusEffectInstance strongestInCategory(String category) {
        if (category == null) return null;
        String normalized = category.trim().toUpperCase(Locale.ROOT);
        StatusEffectInstance best = null;
        for (StatusEffectInstance instance : active.values()) {
            if (!instance.hasCategory(normalized)) continue;
            if (best == null || instance.amplifier() > best.amplifier()) best = instance;
        }
        return best;
    }

    /** Maximum amplifier among active effects in {@code category} (0 when none). */
    public int categoryAmplifier(String category) {
        StatusEffectInstance strongest = strongestInCategory(category);
        return strongest == null ? 0 : strongest.amplifier();
    }

    public boolean isImmuneTo(StatusEffectType type) {
        if (type == null) return false;
        if (isImmuneTo(type.id(), type.categories())) return true;
        StatusEffectType registered = registry.get(type.id());
        return registered != null && isImmuneTo(registered.id(), registered.categories());
    }

    public boolean isImmuneTo(String typeId, Collection<String> categories) {
        if (typeId != null && immunities.contains(typeId.trim().toUpperCase(Locale.ROOT))) return true;
        if (categories != null) {
            for (String category : categories) {
                if (category != null && immunities.contains(category.trim().toUpperCase(Locale.ROOT))) {
                    return true;
                }
            }
        }
        return false;
    }

    public boolean hasImmunity(String immunity) {
        return immunity != null && immunities.contains(immunity.trim().toUpperCase(Locale.ROOT));
    }

    public void addImmunity(String immunity) {
        if (immunity == null || immunity.isBlank()) return;
        immunities.add(immunity.trim().toUpperCase(Locale.ROOT));
    }

    /** VillagerAura: grants {@code DEBUFF} category immunity once, covering future debuffs. */
    public void grantVillagerAuraImmunity() {
        addImmunity(StatusCategories.VILLAGER_AURA_IMMUNITY);
    }

    public Set<String> immunities() {
        return Collections.unmodifiableSet(new LinkedHashSet<>(immunities));
    }

    public int size() {
        return active.size();
    }

    public void clear() {
        active.clear();
    }
}
