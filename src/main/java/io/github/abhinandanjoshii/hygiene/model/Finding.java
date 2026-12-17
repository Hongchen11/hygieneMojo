package io.github.abhinandanjoshii.hygiene.model;

import java.util.Objects;

public record Finding(
        Severity severity,
        String validatorName,
        String message,
        String ruleId,
        FindingLocation location
) {

    public Finding {
        Objects.requireNonNull(severity, "severity must not be null");
        Objects.requireNonNull(validatorName, "validatorName must not be null");
        Objects.requireNonNull(message, "message must not be null");
        if (validatorName.isBlank()) throw new IllegalArgumentException("validatorName must not be blank");
        if (message.isBlank()) throw new IllegalArgumentException("message must not be blank");
        if (ruleId != null && ruleId.isBlank()) throw new IllegalArgumentException("ruleId must not be blank");
    }

    public static Finding of(Severity severity, String validatorName, String message) {
        return new Finding(severity, validatorName, message, null, null);
    }

    public static Finding of(Severity severity, String validatorName, String message, String ruleId) {
        return new Finding(severity, validatorName, message, ruleId, null);
    }

    public static Finding of(Severity severity, String validatorName, String message,
                             String ruleId, FindingLocation location) {
        return new Finding(severity, validatorName, message, ruleId, location);
    }

    public String toLogLine() {
        String tag = ruleId == null ? validatorName : ruleId + " " + validatorName;
        return "[" + tag + "] " + message;
    }
}
