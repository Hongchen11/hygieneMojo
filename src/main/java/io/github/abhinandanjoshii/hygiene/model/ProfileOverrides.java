package io.github.abhinandanjoshii.hygiene.model;

import java.util.List;
import java.util.Set;

public final class ProfileOverrides {

    private static final Set<String> SECURITY_RULES = Set.of(
            "HM-SEC-001", "HM-SEC-002", "HM-SEC-003", "HM-SEC-004",
            "HM-SRC-004",
            "HM-AI-001", "HM-AI-002", "HM-AI-003",
            "HM-VLN-001", "HM-VLN-002",
            "HM-LIC-001", "HM-LIC-002", "HM-LIC-003",
            // snapshots are a supply chain risk
            "HM-DEP-001"
    );

    private ProfileOverrides() {}

    public static List<Finding> apply(List<Finding> findings, PolicyProfile profile) {
        return switch (profile) {
            case DEFAULT -> findings;
            case STRICT -> findings.stream().map(f -> withSeverity(f, elevate(f.severity()))).toList();
            case RELAXED -> findings.stream().map(f -> withSeverity(f, soften(f.severity()))).toList();
            case SECURITY_ONLY -> findings.stream()
                    .filter(f -> f.ruleId() != null && SECURITY_RULES.contains(f.ruleId()))
                    .toList();
        };
    }

    private static Severity elevate(Severity severity) {
        return switch (severity) {
            case INFO -> Severity.WARNING;
            case WARNING, ERROR -> Severity.ERROR;
        };
    }

    private static Severity soften(Severity severity) {
        return switch (severity) {
            case ERROR -> Severity.WARNING;
            case WARNING, INFO -> Severity.INFO;
        };
    }

    private static Finding withSeverity(Finding f, Severity severity) {
        return new Finding(severity, f.validatorName(), f.message(), f.ruleId(), f.location());
    }
}
