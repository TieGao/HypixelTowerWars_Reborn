package io.github.pako25.towerWars.domain.arena;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Structured result of a pure arena validation pass; carries readable messages, never UI side effects. */
public final class ValidationResult {

    private static final ValidationResult OK = new ValidationResult(List.of());

    private final List<String> errors;

    private ValidationResult(List<String> errors) {
        this.errors = Collections.unmodifiableList(new ArrayList<>(errors));
    }

    public static ValidationResult ok() {
        return OK;
    }

    public static ValidationResult of(List<String> errors) {
        if (errors == null || errors.isEmpty()) return OK;
        return new ValidationResult(errors);
    }

    public static ValidationResult error(String message) {
        return new ValidationResult(List.of(message));
    }

    public boolean isValid() {
        return errors.isEmpty();
    }

    /** Unmodifiable list of human-readable error messages, in stable field order. */
    public List<String> errors() {
        return errors;
    }

    public String firstError() {
        return errors.isEmpty() ? null : errors.get(0);
    }

    public String joinedErrors(String separator) {
        return String.join(separator, errors);
    }

    @Override
    public String toString() {
        return isValid() ? "ValidationResult(valid)" : "ValidationResult(errors=" + errors + ")";
    }
}
