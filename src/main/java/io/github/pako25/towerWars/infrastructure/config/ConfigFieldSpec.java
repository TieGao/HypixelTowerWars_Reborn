package io.github.pako25.towerWars.infrastructure.config;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;

/**
 * Immutable declaration of one user-editable configuration key.
 *
 * <p>Pure Java: no Bukkit types, so the schema and its validation rules can be
 * exercised by plain JUnit tests. Every spec carries a {@link EffectPolicy}
 * that tells {@code /towerwars config list|get|set|reload} when a change takes
 * effect.</p>
 */
public record ConfigFieldSpec(
        String path,
        FieldType type,
        Object defaultValue,
        Double min,
        Double max,
        Set<String> allowedValues,
        EffectPolicy effectPolicy,
        Function<Object, String> extraCheck) {

    /** When a changed value becomes visible to gameplay. */
    public enum EffectPolicy {
        /** Read from the current snapshot on every use. */
        LIVE_NOW,
        /** Applies to the next player action (summon, place, sell, ...). */
        NEXT_ACTION,
        /** Read when the next match / queue is created. */
        NEXT_GAME,
        /** Requires a server restart (world / arena / chunk registrations). */
        RESTART_REQUIRED
    }

    /** YAML scalar shapes supported by the schema. */
    public enum FieldType {
        BOOLEAN, INT, LONG, DOUBLE, STRING, STRING_LIST
    }

    public ConfigFieldSpec {
        Objects.requireNonNull(path, "path");
        if (path.isBlank() || ConfigSchema.CONFIG_VERSION_KEY.equals(path)) {
            throw new IllegalArgumentException("invalid field path: " + path);
        }
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(effectPolicy, "effectPolicy");
        if (min != null && !Double.isFinite(min)) throw new IllegalArgumentException("min must be finite");
        if (max != null && !Double.isFinite(max)) throw new IllegalArgumentException("max must be finite");
        if (min != null && max != null && min > max) {
            throw new IllegalArgumentException("min must not exceed max for " + path);
        }
        Set<String> values = new LinkedHashSet<>();
        if (allowedValues != null) values.addAll(allowedValues);
        allowedValues = Set.copyOf(values);
        defaultValue = freeze(defaultValue);
        if (extraCheck == null) extraCheck = value -> null;
    }

    // ---------------------------------------------------------------- factory methods

    public static ConfigFieldSpec ofBoolean(String path, boolean defaultValue, EffectPolicy policy) {
        return new ConfigFieldSpec(path, FieldType.BOOLEAN, defaultValue, null, null, null, policy, null);
    }

    public static ConfigFieldSpec ofInt(String path, int defaultValue, Double min, Double max, EffectPolicy policy) {
        return new ConfigFieldSpec(path, FieldType.INT, defaultValue, min, max, null, policy, null);
    }

    public static ConfigFieldSpec ofLong(String path, long defaultValue, Double min, Double max, EffectPolicy policy) {
        return new ConfigFieldSpec(path, FieldType.LONG, defaultValue, min, max, null, policy, null);
    }

    public static ConfigFieldSpec ofDouble(String path, double defaultValue, Double min, Double max, EffectPolicy policy) {
        return new ConfigFieldSpec(path, FieldType.DOUBLE, defaultValue, min, max, null, policy, null);
    }

    public static ConfigFieldSpec ofString(String path, String defaultValue, EffectPolicy policy) {
        return new ConfigFieldSpec(path, FieldType.STRING, defaultValue, null, null, null, policy, null);
    }

    public static ConfigFieldSpec ofEnum(String path, String defaultValue, Collection<String> allowed, EffectPolicy policy) {
        return new ConfigFieldSpec(path, FieldType.STRING, defaultValue, null, null,
                allowed == null ? null : new LinkedHashSet<>(allowed), policy, null);
    }

    public static ConfigFieldSpec ofStringList(String path, List<String> defaultValue, EffectPolicy policy) {
        return new ConfigFieldSpec(path, FieldType.STRING_LIST,
                defaultValue == null ? List.of() : List.copyOf(defaultValue), null, null, null, policy, null);
    }

    /** Infers a spec from a bundled jar default value with the given policy. */
    public static ConfigFieldSpec fromDefault(String path, Object defaultValue, EffectPolicy policy) {
        Objects.requireNonNull(defaultValue, "defaultValue");
        FieldType inferred = switch (defaultValue) {
            case Boolean ignored -> FieldType.BOOLEAN;
            case Integer ignored -> FieldType.INT;
            case Long ignored -> FieldType.LONG;
            case Number ignored -> FieldType.DOUBLE;
            case List<?> ignored -> FieldType.STRING_LIST;
            default -> FieldType.STRING;
        };
        Object normalized = inferred == FieldType.STRING_LIST
                ? defaultValue instanceof List<?> list ? list.stream().map(String::valueOf).toList() : List.of()
                : defaultValue;
        return new ConfigFieldSpec(path, inferred, normalized, null, null, null, policy, null);
    }

    /** Builder for specs that need custom constraints on top of a default. */
    public static Builder builder(String path, FieldType type, EffectPolicy policy) {
        return new Builder(path, type, policy);
    }

    public static final class Builder {
        private final String path;
        private final FieldType type;
        private final EffectPolicy policy;
        private Object defaultValue;
        private Double min;
        private Double max;
        private Set<String> allowedValues;
        private Function<Object, String> extraCheck;

        private Builder(String path, FieldType type, EffectPolicy policy) {
            this.path = path;
            this.type = type;
            this.policy = policy;
        }

        public Builder defaultValue(Object value) {
            this.defaultValue = value;
            return this;
        }

        public Builder min(double min) {
            this.min = min;
            return this;
        }

        public Builder max(double max) {
            this.max = max;
            return this;
        }

        public Builder allowedValues(Collection<String> values) {
            this.allowedValues = new LinkedHashSet<>(values);
            return this;
        }

        public Builder extraCheck(Function<Object, String> check) {
            this.extraCheck = check;
            return this;
        }

        public ConfigFieldSpec build() {
            return new ConfigFieldSpec(path, type, defaultValue, min, max, allowedValues, policy, extraCheck);
        }
    }

    // ---------------------------------------------------------------- validation

    /**
     * Validates a YAML leaf value against type, numeric range and allowed values.
     *
     * @return {@code null} when acceptable, otherwise a short machine-readable
     *         error code ({@code bad-type}, {@code non-finite-number},
     *         {@code out-of-range}, {@code not-allowed})
     */
    /** Built-in type / range / allowed-value check (no custom extra check). */
    public String validateBuiltIn(Object value) {
        if (value == null) return "bad-type";
        switch (type) {
            case BOOLEAN -> {
                if (!(value instanceof Boolean)) return "bad-type";
            }
            case INT, LONG -> {
                if (!(value instanceof Number number)) return "bad-type";
                double numeric = number.doubleValue();
                if (!Double.isFinite(numeric)) return "non-finite-number";
                if (numeric != Math.rint(numeric)) return "bad-type";
                if (type == FieldType.INT && (numeric < Integer.MIN_VALUE || numeric > Integer.MAX_VALUE)) {
                    return "out-of-range";
                }
                if (type == FieldType.LONG && (numeric < Long.MIN_VALUE || numeric > Long.MAX_VALUE)) {
                    return "out-of-range";
                }
                String rangeError = checkRange(numeric);
                if (rangeError != null) return rangeError;
            }
            case DOUBLE -> {
                if (!(value instanceof Number number)) return "bad-type";
                double numeric = number.doubleValue();
                if (!Double.isFinite(numeric)) return "non-finite-number";
                String rangeError = checkRange(numeric);
                if (rangeError != null) return rangeError;
            }
            case STRING -> {
                if (!(value instanceof String text)) return "bad-type";
                if (!allowedValues.isEmpty() && !allowedValues.contains(text)) return "not-allowed";
            }
            case STRING_LIST -> {
                if (!(value instanceof List<?> list)) return "bad-type";
                for (Object element : list) {
                    if (element == null) return "bad-type";
                }
            }
        }
        return null;
    }

    /** Full validation including the optional custom check. */
    public String validate(Object value) {
        String builtIn = validateBuiltIn(value);
        return builtIn != null ? builtIn : extraCheck.apply(value);
    }

    private String checkRange(double numeric) {
        if (min != null && numeric < min) return "out-of-range";
        if (max != null && numeric > max) return "out-of-range";
        return null;
    }

    /** Normalizes a validated value to the canonical Java type of the spec. */
    public Object normalize(Object value) {
        return switch (type) {
            case INT -> value instanceof Number n ? n.intValue() : value;
            case LONG -> value instanceof Number n ? n.longValue() : value;
            case DOUBLE -> value instanceof Number n ? n.doubleValue() : value;
            case STRING_LIST -> value instanceof List<?> list
                    ? list.stream().map(String::valueOf).toList() : value;
            default -> value;
        };
    }

    /** Returns an immutable deep copy of a value suitable for a snapshot. */
    static Object freeze(Object value) {
        if (value instanceof List<?> list) {
            return List.copyOf(list.stream().map(ConfigFieldSpec::freeze).toList());
        }
        if (value instanceof Map<?, ?> map) {
            java.util.LinkedHashMap<String, Object> copy = new java.util.LinkedHashMap<>();
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                copy.put(String.valueOf(entry.getKey()), freeze(entry.getValue()));
            }
            return Map.copyOf(copy);
        }
        return value;
    }
}
