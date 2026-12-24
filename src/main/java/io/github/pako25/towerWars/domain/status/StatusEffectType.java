package io.github.pako25.towerWars.domain.status;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Pure, immutable declaration of one status effect kind.
 *
 * @param id                  stable uppercase id (also usable as an immunity token)
 * @param categories          category tags such as {@code DEBUFF} and {@code CROWD_CONTROL}
 * @param stackingStrategy    how repeated applications of this type combine
 * @param defaultDurationTicks default duration in ticks when the caller omits one
 */
public record StatusEffectType(String id, Set<String> categories,
                               StackingStrategy stackingStrategy, int defaultDurationTicks) {

    public static final int DEFAULT_DURATION_TICKS = 20;

    public StatusEffectType {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("status effect id must not be blank");
        }
        id = id.trim().toUpperCase(java.util.Locale.ROOT);
        Set<String> copy = new LinkedHashSet<>();
        if (categories != null) {
            for (String category : categories) {
                if (category != null && !category.isBlank()) {
                    copy.add(category.trim().toUpperCase(java.util.Locale.ROOT));
                }
            }
        }
        categories = Set.copyOf(copy);
        if (stackingStrategy == null) stackingStrategy = StackingStrategy.REFRESH;
        if (defaultDurationTicks < 0) {
            throw new IllegalArgumentException("status effect " + id + ": duration must be non-negative");
        }
    }

    public StatusEffectType(String id, Collection<String> categories, StackingStrategy strategy) {
        this(id, categories == null ? Set.of() : new LinkedHashSet<>(categories),
                strategy, DEFAULT_DURATION_TICKS);
    }

    public StatusEffectType(String id, String category, StackingStrategy strategy, int durationTicks) {
        this(id, category == null ? Set.of() : Set.of(category), strategy, durationTicks);
    }

    public boolean hasCategory(String category) {
        return category != null && categories.contains(category.trim().toUpperCase(java.util.Locale.ROOT));
    }

    public boolean isDebuff() {
        return hasCategory(StatusCategories.DEBUFF);
    }
}
