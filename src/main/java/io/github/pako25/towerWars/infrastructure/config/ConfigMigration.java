package io.github.pako25.towerWars.infrastructure.config;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * A single, idempotent, pure transformation of a flattened configuration map.
 *
 * <p>Migrations are pure functions: they never touch files. Each migration must
 * be safe to run more than once (for example {@link #rename(String, String)} is
 * a no-op when {@code oldKey} is already absent), so a partially applied chain
 * can be replayed without corrupting values.</p>
 */
@FunctionalInterface
public interface ConfigMigration {

    /** Returns a new flattened map (or the same map when nothing needed changing). */
    Map<String, Object> migrate(Map<String, Object> flat);

    /** Renames a key, preserving its value; no-op when the target already exists. */
    static ConfigMigration rename(String oldKey, String newKey) {
        return flat -> {
            if (!flat.containsKey(oldKey) || flat.containsKey(newKey)) return flat;
            Map<String, Object> copy = new LinkedHashMap<>(flat);
            Object value = copy.remove(oldKey);
            copy.put(newKey, value);
            return copy;
        };
    }

    /** Sets a key only when it is absent (never clobbers an admin's value). */
    static ConfigMigration addDefault(String key, Object value) {
        return flat -> {
            if (flat.containsKey(key) && flat.get(key) != null) return flat;
            Map<String, Object> copy = new LinkedHashMap<>(flat);
            copy.put(key, value);
            return copy;
        };
    }

    /** Removes an obsolete key; no-op when already absent. */
    static ConfigMigration remove(String key) {
        return flat -> {
            if (!flat.containsKey(key)) return flat;
            Map<String, Object> copy = new LinkedHashMap<>(flat);
            copy.remove(key);
            return copy;
        };
    }

    /** Converts a key's value (e.g. string "30" to integer 30) when present. */
    static ConfigMigration convert(String key, java.util.function.Function<Object, Object> converter) {
        return flat -> {
            if (!flat.containsKey(key)) return flat;
            Object converted = converter.apply(flat.get(key));
            if (converted == flat.get(key)) return flat;
            Map<String, Object> copy = new LinkedHashMap<>(flat);
            copy.put(key, converted);
            return copy;
        };
    }
}
