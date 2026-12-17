package io.github.abhinandanjoshii.hygiene.validator;

import io.github.abhinandanjoshii.hygiene.model.Finding;
import io.github.abhinandanjoshii.hygiene.model.Severity;
import io.github.abhinandanjoshii.hygiene.model.ValidationContext;
import org.apache.maven.model.Dependency;

import java.util.ArrayList;
import java.util.List;

public final class SnapshotDependencyValidator implements HygieneValidator {
    private static final String SNAPSHOT_SUFFIX = "-SNAPSHOT";

    @Override
    public List<Finding> validate(ValidationContext context) {
        List<Dependency> dependencies = context.getProject().getDependencies();

        if (dependencies == null || dependencies.isEmpty()) {
            return List.of();
        }

        List<Finding> findings = new ArrayList<>();

        for (Dependency dep : dependencies) {
            String version = dep.getVersion();
            if (version != null && version.endsWith(SNAPSHOT_SUFFIX)) {
                findings.add(Finding.of(
                        Severity.ERROR,
                        getClass().getSimpleName(),
                        "SNAPSHOT dependency detected: "
                                + dep.getGroupId() + ":"
                                + dep.getArtifactId() + ":"
                                + version
                                + " — SNAPSHOT versions produce non-reproducible builds.",
                        "HM-DEP-001",
                        PomLocations.of(context, dep, "version")
                ));
            }
        }

        return List.copyOf(findings);
    }
}
