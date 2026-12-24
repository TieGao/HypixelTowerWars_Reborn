package io.github.pako25.towerWars.infrastructure.config;

/** Thrown when a file's {@code config-version} is malformed or too new. */
public final class ConfigVersionException extends RuntimeException {

    private final String code;

    public ConfigVersionException(String code, String message) {
        super(message);
        this.code = code;
    }

    public ConfigVersionException(String code, String message, Throwable cause) {
        super(message, cause);
        this.code = code;
    }

    /** Machine-readable error code, e.g. {@link ConfigVersion#ERROR_INVALID_VERSION}. */
    public String code() {
        return code;
    }
}
