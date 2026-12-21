package rules;

import io.github.abhinandanjoshii.hygiene.model.Finding;
import io.github.abhinandanjoshii.hygiene.model.FindingLocation;
import io.github.abhinandanjoshii.hygiene.model.Severity;
import io.github.abhinandanjoshii.hygiene.model.ValidationContext;
import io.github.abhinandanjoshii.hygiene.spi.AbstractHygieneRule;

import java.util.List;

public class ArtifactIdRule extends AbstractHygieneRule {

    @Override
    public String ruleId() {
        return "ACME-001";
    }

    @Override
    public String displayName() {
        return "Artifact id prefix";
    }

    @Override
    public List<Finding> evaluate(ValidationContext context) {
        String artifactId = context.getProject().getArtifactId();
        if (artifactId.startsWith("acme-")) return List.of();
        return List.of(Finding.of(Severity.ERROR, "ArtifactIdRule",
                "artifactId must start with acme-: " + artifactId, ruleId(), FindingLocation.file("pom.xml")));
    }
}
