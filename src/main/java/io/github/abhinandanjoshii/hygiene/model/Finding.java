package io.github.abhinandanjoshii.hygiene.model;

import java.util.Objects;

public record Finding(Severity severity, String validatorName , String message) {
    public Finding{
        Objects.requireNonNull(severity,"severity must not be null");
        Objects.requireNonNull(validatorName,"validatorName must not be null");
        Objects.requireNonNull(message,"message must not be null");
        if (validatorName.isBlank()) throw new IllegalArgumentException("validatorName must not be blank");
        if (message.isBlank())  throw new IllegalArgumentException("message must not be blank");
    }

    public static Finding of(Severity severity, String validatorName, String message) {
        return new Finding(severity, validatorName, message);
    }

    public String toLogLine() {
        return "[" + validatorName + "] " + message;
    }
}
