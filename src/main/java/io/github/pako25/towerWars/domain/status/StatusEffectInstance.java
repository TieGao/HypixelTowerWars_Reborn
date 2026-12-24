package io.github.pako25.towerWars.domain.status;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Immutable snapshot of one active status effect on a single target.
 *
 * @param typeId         matches {@link StatusEffectType#id()}
 * @param amplifier      strength of the effect (0 treated as baseline)
 * @param remainingTicks ticks left before expiry
 * @param sourceId       id of the applier (tower/mob), or empty when unspecified
 * @param categories     category tags copied from the type at application time
 */
public record StatusEffectInstance(String typeId, int amplifier, int remainingTicks,
                                   String sourceId, Set<String> categories) {

    public StatusEffectInstance {
        if (typeId == null || typeId.isBlank()) {
            throw new IllegalArgumentException("status effect typeId must not be blank");
        }
        typeId = typeId.trim().toUpperCase(Locale.ROOT);
        if (amplifier < 0) throw new IllegalArgumentException("amplifier must be non-negative");
        if (remainingTicks < 0) throw new IllegalArgumentException("remainingTicks must be non-negative");
        sourceId = sourceId == null ? "" : sourceId;
        Set<String> copy = new LinkedHashSet<>();
        if (categories != null) {
            for (String category : categories) {
                if (category != null && !category.isBlank()) {
                    copy.add(category.trim().toUpperCase(Locale.ROOT));
                }
            }
        }
        categories = Set.copyOf(copy);
    }

    public StatusEffectInstance(String typeId, int amplifier, int remainingTicks, String sourceId,
                                Collection<String> categories) {
        this(typeId, amplifier, remainingTicks, sourceId,
                categories == null ? Set.of() : new LinkedHashSet<>(categories));
    }

    public StatusEffectInstance(String typeId, int amplifier, int remainingTicks, String sourceId) {
        this(typeId, amplifier, remainingTicks, sourceId, Set.of());
    }

    public boolean hasCategory(String category) {
        return category != null && categories.contains(category.trim().toUpperCase(Locale.ROOT));
    }

    public StatusEffectInstance withRemainingTicks(int ticks) {
        return new StatusEffectInstance(typeId, amplifier, ticks, sourceId, categories);
    }

    public StatusEffectInstance withAmplifier(int newAmplifier) {
        return new StatusEffectInstance(typeId, newAmplifier, remainingTicks, sourceId, categories);
    }
}
