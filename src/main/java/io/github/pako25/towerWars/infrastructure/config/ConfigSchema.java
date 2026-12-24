package io.github.pako25.towerWars.infrastructure.config;

import io.github.pako25.towerWars.infrastructure.config.ConfigFieldSpec.EffectPolicy;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.Predicate;

/**
 * Immutable registry of {@link ConfigFieldSpec}s for one YAML family.
 *
 * <p>{@value #CONFIG_VERSION_KEY} is a format contract, not a gameplay key: it
 * is deliberately excluded from {@link #paths()} and from user-visible
 * {@code config list} output, and cannot be modified by {@code config set}.</p>
 */
public final class ConfigSchema {

    /** Reserved top-level key holding the monotonically increasing file format version. */
    public static final String CONFIG_VERSION_KEY = "config-version";

    /** One schema validation error. */
    public record ValidationIssue(String path, String code, String message) {
    }

    /** A cross-field invariant checked after per-field validation. */
    public record Invariant(String id, Predicate<Map<String, Object>> predicate, String description) {
    }

    private final String name;
    private final int supportedVersion;
    private final Map<String, ConfigFieldSpec> fields;
    private final List<Invariant> invariants;
    private final BiFunction<String, Object, String> extraValidator;

    private ConfigSchema(String name, int supportedVersion, Map<String, ConfigFieldSpec> fields,
                         List<Invariant> invariants, BiFunction<String, Object, String> extraValidator) {
        this.name = Objects.requireNonNull(name, "name");
        if (supportedVersion < 0) throw new IllegalArgumentException("supportedVersion must be >= 0");
        this.supportedVersion = supportedVersion;
        this.fields = Collections.unmodifiableMap(new LinkedHashMap<>(fields));
        this.invariants = List.copyOf(invariants);
        this.extraValidator = extraValidator;
    }

    public static Builder builder(String name, int supportedVersion) {
        return new Builder(name, supportedVersion);
    }

    public String name() {
        return name;
    }

    public int supportedVersion() {
        return supportedVersion;
    }

    /** All declared user keys in declaration order; never includes {@code config-version}. */
    public Set<String> paths() {
        return Collections.unmodifiableSet(new LinkedHashSet<>(fields.keySet()));
    }

    public Map<String, ConfigFieldSpec> fields() {
        return fields;
    }

    public ConfigFieldSpec field(String path) {
        return fields.get(path);
    }

    public boolean has(String path) {
        return fields.containsKey(path);
    }

    public EffectPolicy effectPolicy(String path) {
        ConfigFieldSpec spec = fields.get(path);
        return spec == null ? EffectPolicy.RESTART_REQUIRED : spec.effectPolicy();
    }

    /** True for {@code config-version} itself or any descendant of it. */
    public static boolean isReservedKey(String path) {
        return path != null && (CONFIG_VERSION_KEY.equals(path)
                || path.startsWith(CONFIG_VERSION_KEY + "."));
    }

    /** Returns the default value of a declared field, or {@code null} when unknown. */
    public Object defaultValue(String path) {
        ConfigFieldSpec spec = fields.get(path);
        return spec == null ? null : spec.defaultValue();
    }

    /** Returns an immutable map of all declared field defaults. */
    public Map<String, Object> defaults() {
        Map<String, Object> out = new LinkedHashMap<>();
        for (ConfigFieldSpec spec : fields.values()) {
            out.put(spec.path(), spec.defaultValue());
        }
        return Collections.unmodifiableMap(out);
    }

    /**
     * Validates a flat key → value map. Unknown extra keys are ignored (they may
     * be preserved by the line editor); declared keys are checked strictly.
     */
    public List<ValidationIssue> validate(Map<String, Object> flat) {
        List<ValidationIssue> issues = new ArrayList<>();
        for (ConfigFieldSpec spec : fields.values()) {
            if (!flat.containsKey(spec.path())) continue;
            Object value = flat.get(spec.path());
            String error = spec.validateBuiltIn(value);
            if (error != null) {
                issues.add(new ValidationIssue(spec.path(), error,
                        spec.path() + ": expected " + spec.type() + " but got " + describe(value)));
            } else {
                String custom = spec.extraCheck().apply(value);
                if (custom == null && extraValidator != null) {
                    custom = extraValidator.apply(spec.path(), value);
                }
                if (custom != null) {
                    issues.add(new ValidationIssue(spec.path(), "extra-validation-failed",
                            spec.path() + ": " + custom + " (got " + describe(value) + ")"));
                }
            }
        }
        for (Invariant invariant : invariants) {
            if (!invariant.predicate().test(flat)) {
                issues.add(new ValidationIssue(invariant.id(), "invariant-failed", invariant.description()));
            }
        }
        return List.copyOf(issues);
    }

    /** Validates one key/value pair; returns {@code null} when valid. */
    public String validateValue(String path, Object value) {
        if (isReservedKey(path)) return "reserved-key";
        ConfigFieldSpec spec = fields.get(path);
        if (spec == null) return "unknown-key";
        String error = spec.validate(value);
        if (error != null) return error;
        return extraValidator == null ? null : extraValidator.apply(path, value);
    }

    private static String describe(Object value) {
        if (value == null) return "null";
        if (value instanceof Double d && !Double.isFinite(d)) return d.toString();
        return value.getClass().getSimpleName() + "(" + value + ")";
    }

    /** Result of {@link #mergeDefaults(Map)}. */
    public record MergeResult(Map<String, Object> merged, List<String> addedKeys) {
    }

    /**
     * Fills missing declared keys from the schema defaults without mutating the
     * input; {@code config-version} is never copied from the schema here.
     */
    public MergeResult mergeDefaults(Map<String, Object> flat) {
        Map<String, Object> merged = new LinkedHashMap<>(defaults());
        List<String> added = new ArrayList<>();
        for (Map.Entry<String, Object> entry : flat.entrySet()) {
            if (isReservedKey(entry.getKey())) continue;
            if (entry.getValue() == null) continue;
            merged.put(entry.getKey(), ConfigFieldSpec.freeze(entry.getValue()));
        }
        for (String key : fields.keySet()) {
            if (!flat.containsKey(key) || flat.get(key) == null) added.add(key);
        }
        return new MergeResult(Collections.unmodifiableMap(merged), List.copyOf(added));
    }

    public static final class Builder {
        private final String name;
        private final int supportedVersion;
        private final Map<String, ConfigFieldSpec> fields = new LinkedHashMap<>();
        private final List<Invariant> invariants = new ArrayList<>();
        private BiFunction<String, Object, String> extraValidator;

        private Builder(String name, int supportedVersion) {
            this.name = name;
            this.supportedVersion = supportedVersion;
        }

        public Builder add(ConfigFieldSpec spec) {
            Objects.requireNonNull(spec, "spec");
            if (fields.putIfAbsent(spec.path(), spec) != null) {
                throw new IllegalArgumentException("duplicate field spec: " + spec.path());
            }
            return this;
        }

        public Builder addAll(Collection<ConfigFieldSpec> specs) {
            for (ConfigFieldSpec spec : specs) add(spec);
            return this;
        }

        public Builder invariant(String id, Predicate<Map<String, Object>> predicate, String description) {
            invariants.add(new Invariant(id, predicate, description));
            return this;
        }

        /** Optional extra validator (e.g. {@code SettingGuards::violation}). */
        public Builder extraValidator(BiFunction<String, Object, String> validator) {
            this.extraValidator = validator;
            return this;
        }

        public ConfigSchema build() {
            return new ConfigSchema(name, supportedVersion, fields, invariants, extraValidator);
        }
    }
}
