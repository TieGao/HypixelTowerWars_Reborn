package io.github.pako25.towerWars.domain.mapevent;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Random;

/**
 * Pure-Java context handed to map event hooks.
 *
 * <p>The running match is carried as an opaque {@code Object} so this package
 * stays free of Bukkit and {@code Game} dependencies; the content layer casts
 * {@link #match(Class)} to the concrete match type. {@link #config()} contains
 * the resolved per-type settings (registry spec defaults overridden by the
 * server's {@code settings.yml}).</p>
 */
public final class MapEventContext {

    private final Object match;
    private final int currentTick;
    private final Map<String, Object> config;
    private final Random random;

    public MapEventContext(Object match, int currentTick, Map<String, Object> config, Random random) {
        this.match = match;
        this.currentTick = currentTick;
        this.config = config == null ? Map.of() : Collections.unmodifiableMap(new LinkedHashMap<>(config));
        this.random = random == null ? new Random() : random;
    }

    public Object match() {
        return match;
    }

    /** Returns the match when it is an instance of {@code type}, otherwise null. */
    public <T> T match(Class<T> type) {
        return type != null && type.isInstance(match) ? type.cast(match) : null;
    }

    public int currentTick() {
        return currentTick;
    }

    public Map<String, Object> config() {
        return config;
    }

    public Random random() {
        return random;
    }

    public int intConfig(String key, int fallback) {
        return intValue(config, key, fallback);
    }

    public double doubleConfig(String key, double fallback) {
        return doubleValue(config, key, fallback);
    }

    /** Reads an integer from a config map, tolerating Number and String values. */
    public static int intValue(Map<String, Object> config, String key, int fallback) {
        Object value = config == null ? null : config.get(key);
        if (value instanceof Number number) return number.intValue();
        if (value instanceof String text) {
            try {
                return Integer.parseInt(text.trim());
            } catch (NumberFormatException ignored) {
                return fallback;
            }
        }
        return fallback;
    }

    /** Reads a finite double from a config map, tolerating Number and String values. */
    public static double doubleValue(Map<String, Object> config, String key, double fallback) {
        Object value = config == null ? null : config.get(key);
        if (value instanceof Number number && Double.isFinite(number.doubleValue())) return number.doubleValue();
        if (value instanceof String text) {
            try {
                double parsed = Double.parseDouble(text.trim());
                return Double.isFinite(parsed) ? parsed : fallback;
            } catch (NumberFormatException ignored) {
                return fallback;
            }
        }
        return fallback;
    }
}
