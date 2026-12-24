package io.github.pako25.towerWars.domain.mapevent;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * Pure-Java definition of a map event type: a stable id, its config key/default
 * spec, and the target/warning/impact hooks that implement its behaviour.
 *
 * <p>Built-in and third-party events use the same SPI; no Bukkit types appear
 * here so registries and schedulers can be unit tested without a server.</p>
 */
public record MapEventType(
        String id,
        Map<String, Object> configSpec,
        TargetSelector targetSelector,
        OnWarning onWarning,
        OnImpact onImpact) {

    public MapEventType {
        if (id == null || id.isBlank()) throw new IllegalArgumentException("event id must not be blank");
        id = id.trim().toLowerCase(Locale.ROOT);
        configSpec = configSpec == null
                ? Map.of()
                : Collections.unmodifiableMap(new LinkedHashMap<>(configSpec));
        Objects.requireNonNull(targetSelector, "targetSelector must not be null");
        Objects.requireNonNull(onWarning, "onWarning must not be null");
        Objects.requireNonNull(onImpact, "onImpact must not be null");
    }

    /** Integer default declared in {@link #configSpec()}. */
    public int intDefault(String key, int fallback) {
        return MapEventContext.intValue(configSpec, key, fallback);
    }

    /** Double default declared in {@link #configSpec()}. */
    public double doubleDefault(String key, double fallback) {
        return MapEventContext.doubleValue(configSpec, key, fallback);
    }
}
