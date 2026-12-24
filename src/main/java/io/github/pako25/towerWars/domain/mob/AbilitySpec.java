package io.github.pako25.towerWars.domain.mob;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Pure, immutable specification of one ability attached to a {@link MobDefinition}.
 *
 * @param typeId canonical ability id (see {@link AbilityIds})
 * @param params declarative parameters (never null, unmodifiable, insertion-ordered)
 */
public record AbilitySpec(String typeId, Map<String, Object> params) {

    public AbilitySpec {
        if (typeId == null || typeId.isBlank()) {
            throw new IllegalArgumentException("ability typeId must not be blank");
        }
        String trimmed = typeId.trim();
        String canonical = AbilityIds.canonical(trimmed);
        // Known ids are canonicalised; custom ids remain allowed for extensibility.
        // Config validation against the closed builtin id vocabulary happens in MobCatalog.
        typeId = canonical == null ? trimmed : canonical;
        params = copyMap(params);
    }

    public AbilitySpec(String typeId) {
        this(typeId, Map.of());
    }

    /** Unmodifiable insertion-ordered copy that also tolerates null values. */
    public static Map<String, Object> copyMap(Map<String, Object> source) {
        if (source == null || source.isEmpty()) return Map.of();
        return Collections.unmodifiableMap(new LinkedHashMap<>(source));
    }

    public Object param(String key, Object fallback) {
        return key != null && params.containsKey(key) ? params.get(key) : fallback;
    }
}
