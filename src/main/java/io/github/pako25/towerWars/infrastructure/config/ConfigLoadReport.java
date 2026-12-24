package io.github.pako25.towerWars.infrastructure.config;

import io.github.pako25.towerWars.infrastructure.config.ConfigFieldSpec.EffectPolicy;

import java.nio.file.Path;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Per-file outcome of a configuration load / reload / set operation.
 *
 * <p>Reports the resolved version, visible key count, applied migrations,
 * backup path, and the {@link EffectPolicy} of every key whose value changed or
 * was newly added, so {@code /towerwars config reload} can tell the admin
 * which changes take effect now, on the next action, or next game.</p>
 */
public final class ConfigLoadReport {

    private final String fileName;
    private final boolean success;
    private final String errorCode;
    private final String message;
    private final int version;
    private final int keyCount;
    private final List<String> migrationsApplied;
    private final List<String> addedKeys;
    private final Map<String, EffectPolicy> changedKeys;
    private final Path backup;
    private final boolean written;
    private final List<ConfigSchema.ValidationIssue> issues;

    private ConfigLoadReport(Builder builder) {
        this.fileName = builder.fileName;
        this.success = builder.success;
        this.errorCode = builder.errorCode;
        this.message = builder.message;
        this.version = builder.version;
        this.keyCount = builder.keyCount;
        this.migrationsApplied = List.copyOf(builder.migrationsApplied);
        this.addedKeys = List.copyOf(builder.addedKeys);
        this.changedKeys = Collections.unmodifiableMap(new LinkedHashMap<>(builder.changedKeys));
        this.backup = builder.backup;
        this.written = builder.written;
        this.issues = List.copyOf(builder.issues);
    }

    public static Builder builder(String fileName) {
        return new Builder(fileName);
    }

    public static ConfigLoadReport failure(String fileName, String errorCode, String message) {
        return builder(fileName).success(false).errorCode(errorCode).message(message).build();
    }

    public String fileName() {
        return fileName;
    }

    public boolean success() {
        return success;
    }

    /** Machine-readable error code, or {@code null} on success. */
    public String errorCode() {
        return errorCode;
    }

    public String message() {
        return message;
    }

    public int version() {
        return version;
    }

    /** Number of user-visible keys (excludes {@code config-version}). */
    public int keyCount() {
        return keyCount;
    }

    public List<String> migrationsApplied() {
        return migrationsApplied;
    }

    public List<String> addedKeys() {
        return addedKeys;
    }

    /** Changed/added key → effect policy, in schema order. */
    public Map<String, EffectPolicy> changedKeys() {
        return changedKeys;
    }

    public Path backup() {
        return backup;
    }

    public boolean written() {
        return written;
    }

    public List<ConfigSchema.ValidationIssue> issues() {
        return issues;
    }

    /** Returns a copy of this report with a different changed-key / effect-policy map. */
    public ConfigLoadReport withChangedKeys(Map<String, EffectPolicy> changedKeys) {
        return builder(fileName)
                .success(success)
                .errorCode(errorCode)
                .message(message)
                .version(version)
                .keyCount(keyCount)
                .migrationsApplied(migrationsApplied)
                .addedKeys(addedKeys)
                .changedKeys(changedKeys)
                .backup(backup)
                .written(written)
                .issues(issues)
                .build();
    }

    public static final class Builder {
        private final String fileName;
        private boolean success = true;
        private String errorCode;
        private String message;
        private int version;
        private int keyCount;
        private List<String> migrationsApplied = List.of();
        private List<String> addedKeys = List.of();
        private Map<String, EffectPolicy> changedKeys = Map.of();
        private Path backup;
        private boolean written;
        private List<ConfigSchema.ValidationIssue> issues = List.of();

        private Builder(String fileName) {
            this.fileName = fileName;
        }

        public Builder success(boolean success) {
            this.success = success;
            return this;
        }

        public Builder errorCode(String errorCode) {
            this.errorCode = errorCode;
            return this;
        }

        public Builder message(String message) {
            this.message = message;
            return this;
        }

        public Builder version(int version) {
            this.version = version;
            return this;
        }

        public Builder keyCount(int keyCount) {
            this.keyCount = keyCount;
            return this;
        }

        public Builder migrationsApplied(List<String> migrationsApplied) {
            this.migrationsApplied = migrationsApplied;
            return this;
        }

        public Builder addedKeys(List<String> addedKeys) {
            this.addedKeys = addedKeys;
            return this;
        }

        public Builder changedKeys(Map<String, EffectPolicy> changedKeys) {
            this.changedKeys = changedKeys;
            return this;
        }

        public Builder backup(Path backup) {
            this.backup = backup;
            return this;
        }

        public Builder written(boolean written) {
            this.written = written;
            return this;
        }

        public Builder issues(List<ConfigSchema.ValidationIssue> issues) {
            this.issues = issues;
            return this;
        }

        public ConfigLoadReport build() {
            return new ConfigLoadReport(this);
        }
    }
}
