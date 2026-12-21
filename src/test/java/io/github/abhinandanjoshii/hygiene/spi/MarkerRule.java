package io.github.abhinandanjoshii.hygiene.spi;

import io.github.abhinandanjoshii.hygiene.model.Finding;
import io.github.abhinandanjoshii.hygiene.model.Severity;
import io.github.abhinandanjoshii.hygiene.model.ValidationContext;

import java.util.List;

// registered through META-INF/services, stays quiet unless a test opts in with the property
public class MarkerRule extends AbstractHygieneRule {

    public static final String PROPERTY = "test.spi";

    @Override
    public String ruleId() {
        return "TEST-001";
    }

    @Override
    public String displayName() {
        return "Marker rule";
    }

    @Override
    public List<Finding> evaluate(ValidationContext context) {
        return switch (context.getProject().getProperties().getProperty(PROPERTY, "")) {
            case "report" -> List.of(
                    Finding.of(Severity.WARNING, "MarkerRule", "without rule id"),
                    Finding.of(Severity.WARNING, "MarkerRule", "with rule id", "TEST-002"));
            case "throw" -> throw new IllegalStateException("broken rule");
            case "null" -> null;
            default -> List.of();
        };
    }
}
