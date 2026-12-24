package io.github.pako25.towerWars.infrastructure.config;

import java.util.Map;

/**
 * Parsing and comparison of the integer {@code config-version} file contract.
 *
 * <p>A missing version means {@value #UNVERSIONED} (a legacy file predating
 * versioning). Files written by a newer plugin version must never be opened for
 * write by an older jar: {@link #requireWritable(int, int)} throws an exception
 * carrying {@link #ERROR_FUTURE_VERSION} so the loader can report it and keep
 * the last known good snapshot.</p>
 */
public final class ConfigVersion {

    public static final String KEY = ConfigSchema.CONFIG_VERSION_KEY;
    public static final int UNVERSIONED = 0;

    public static final String ERROR_INVALID_VERSION = "invalid-config-version";
    public static final String ERROR_FUTURE_VERSION = "unsupported-config-version";

    private ConfigVersion() {
    }

    /** Parses a version scalar; missing/empty means {@value #UNVERSIONED}. */
    public static int parse(Object raw) {
        if (raw == null) return UNVERSIONED;
        if (raw instanceof String text) {
            String trimmed = text.trim();
            if (trimmed.isEmpty()) return UNVERSIONED;
            if (!trimmed.matches("\\+?\\d+")) {
                throw new ConfigVersionException(ERROR_INVALID_VERSION,
                        "config-version must be a non-negative integer, got: " + text);
            }
            try {
                return Integer.parseInt(trimmed);
            } catch (NumberFormatException e) {
                throw new ConfigVersionException(ERROR_INVALID_VERSION,
                        "config-version is out of integer range: " + text, e);
            }
        }
        if (raw instanceof Number number) {
            double value = number.doubleValue();
            if (!Double.isFinite(value) || value < 0 || value != Math.rint(value)
                    || value > Integer.MAX_VALUE) {
                throw new ConfigVersionException(ERROR_INVALID_VERSION,
                        "config-version must be a non-negative integer, got: " + raw);
            }
            return number.intValue();
        }
        throw new ConfigVersionException(ERROR_INVALID_VERSION,
                "config-version must be a non-negative integer, got: " + raw.getClass().getSimpleName());
    }

    /** Reads the version from a flattened YAML map. */
    public static int of(Map<String, Object> flat) {
        return parse(flat.get(KEY));
    }

    /** Returns {@code null} when writable, otherwise {@link #ERROR_FUTURE_VERSION}. */
    public static String writeError(int fileVersion, int supportedVersion) {
        return fileVersion > supportedVersion ? ERROR_FUTURE_VERSION : null;
    }

    /** Throws {@link ConfigVersionException} with {@link #ERROR_FUTURE_VERSION} when too new. */
    public static void requireWritable(int fileVersion, int supportedVersion) {
        String error = writeError(fileVersion, supportedVersion);
        if (error != null) {
            throw new ConfigVersionException(error,
                    "config-version " + fileVersion + " is newer than supported version " + supportedVersion
                            + "; refusing to overwrite the file");
        }
    }

    /** Returns a new map with {@code config-version} set to {@code version}. */
    public static Map<String, Object> withVersion(Map<String, Object> flat, int version) {
        java.util.LinkedHashMap<String, Object> copy = new java.util.LinkedHashMap<>(flat);
        copy.put(KEY, version);
        return copy;
    }
}
