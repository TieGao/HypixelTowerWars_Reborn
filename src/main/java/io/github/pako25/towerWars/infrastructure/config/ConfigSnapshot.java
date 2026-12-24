package io.github.pako25.towerWars.infrastructure.config;

import io.github.pako25.towerWars.infrastructure.config.ConfigFieldSpec.EffectPolicy;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Immutable, typed view of one configuration family.
 *
 * <p>Published atomically by {@link ConfigArchive} after a successful load.
 * All collections are unmodifiable deep copies; typed getters fall back to the
 * bundled jar default (from the schema) when a key is absent or has the wrong
 * type, so a corrupted on-disk value never silently becomes {@code 0} or
 * {@code false}. {@code config-version} is excluded from {@link #keys()}.</p>
 */
public final class ConfigSnapshot {

    private final String fileName;
    private final int version;
    private final ConfigSchema schema;
    private final Map<String, Object> values;
    private final Set<String> keys;

    public ConfigSnapshot(String fileName, int version, Map<String, Object> values, ConfigSchema schema) {
        this.fileName = Objects.requireNonNull(fileName, "fileName");
        this.version = version;
        this.schema = Objects.requireNonNull(schema, "schema");
        Map<String, Object> copy = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : values.entrySet()) {
            if (entry.getValue() == null) continue;
            copy.put(entry.getKey(), ConfigFieldSpec.freeze(entry.getValue()));
        }
        this.values = Collections.unmodifiableMap(copy);
        Set<String> visible = new LinkedHashSet<>();
        for (String key : copy.keySet()) {
            if (!ConfigSchema.isReservedKey(key)) visible.add(key);
        }
        this.keys = Collections.unmodifiableSet(visible);
    }

    /** Builds a snapshot from bundled jar YAML text, merging the schema defaults. */
    public static ConfigSnapshot fromYaml(String fileName, int version, String yamlText, ConfigSchema schema) {
        Map<String, Object> flat = YamlIO.parseFlat(yamlText);
        ConfigSchema.MergeResult merged = schema.mergeDefaults(flat);
        Map<String, Object> values = new LinkedHashMap<>(merged.merged());
        values.put(ConfigVersion.KEY, version);
        return new ConfigSnapshot(fileName, version, values, schema);
    }

    public String fileName() {
        return fileName;
    }

    public int version() {
        return version;
    }

    public int configVersion() {
        return version;
    }

    public ConfigSchema schema() {
        return schema;
    }

    /** User-visible keys (never contains {@code config-version}). */
    public Set<String> keys() {
        return keys;
    }

    public boolean has(String key) {
        return values.containsKey(key);
    }

    public Object raw(String key) {
        return values.get(key);
    }

    public EffectPolicy effectPolicy(String key) {
        return schema.effectPolicy(key);
    }

    public int getInt(String key) {
        Object value = values.get(key);
        if (value instanceof Number n && Double.isFinite(n.doubleValue())) return n.intValue();
        if (value instanceof String s) {
            try {
                return Integer.parseInt(s.trim());
            } catch (NumberFormatException ignored) {
            }
        }
        Object fallback = schema.defaultValue(key);
        return fallback instanceof Number n ? n.intValue() : 0;
    }

    public long getLong(String key) {
        Object value = values.get(key);
        if (value instanceof Number n && Double.isFinite(n.doubleValue())) return n.longValue();
        if (value instanceof String s) {
            try {
                return Long.parseLong(s.trim());
            } catch (NumberFormatException ignored) {
            }
        }
        Object fallback = schema.defaultValue(key);
        return fallback instanceof Number n ? n.longValue() : 0L;
    }

    public double getDouble(String key) {
        Object value = values.get(key);
        if (value instanceof Number n && Double.isFinite(n.doubleValue())) return n.doubleValue();
        if (value instanceof String s) {
            try {
                double parsed = Double.parseDouble(s.trim());
                if (Double.isFinite(parsed)) return parsed;
            } catch (NumberFormatException ignored) {
            }
        }
        Object fallback = schema.defaultValue(key);
        return fallback instanceof Number n ? n.doubleValue() : 0.0D;
    }

    public boolean getBoolean(String key) {
        Object value = values.get(key);
        if (value instanceof Boolean b) return b;
        if (value instanceof String s) return Boolean.parseBoolean(s.trim());
        Object fallback = schema.defaultValue(key);
        return fallback instanceof Boolean b && b;
    }

    public String getString(String key) {
        Object value = values.get(key);
        if (value == null) {
            Object fallback = schema.defaultValue(key);
            return fallback == null ? "" : String.valueOf(fallback);
        }
        return String.valueOf(value);
    }

    /** Returns an immutable list of strings, or the default list when absent. */
    public List<String> getList(String key) {
        Object value = values.get(key);
        if (value instanceof List<?> list) {
            return list.stream().map(String::valueOf).toList();
        }
        Object fallback = schema.defaultValue(key);
        if (fallback instanceof List<?> list) {
            return list.stream().map(String::valueOf).toList();
        }
        return List.of();
    }

    /** Returns a defensive, unmodifiable copy of the raw flat value map. */
    public Map<String, Object> values() {
        return values;
    }
}
