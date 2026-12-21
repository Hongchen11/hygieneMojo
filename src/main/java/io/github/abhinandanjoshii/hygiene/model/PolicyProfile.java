package io.github.abhinandanjoshii.hygiene.model;

import java.util.Arrays;
import java.util.Locale;

public enum PolicyProfile {
    DEFAULT,
    STRICT,
    RELAXED,
    SECURITY_ONLY;

    public static PolicyProfile parse(String value) {
        if (value == null || value.isBlank()) return DEFAULT;
        try {
            return valueOf(value.strip().toUpperCase(Locale.ROOT).replace('-', '_'));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException(
                    "unknown profile '" + value + "', expected one of " + Arrays.toString(values()));
        }
    }
}
