package io.github.abhinandanjoshii.hygiene.validator;

import io.github.abhinandanjoshii.hygiene.model.Finding;
import io.github.abhinandanjoshii.hygiene.model.Severity;
import io.github.abhinandanjoshii.hygiene.model.ValidationContext;
import org.apache.maven.model.Dependency;
import org.apache.maven.project.MavenProject;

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
            if (version != null && version.endsWith(SNAPSHOT_SUFFIX) && !isSibling(context, dep)) {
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

    // modules of the same build are released together. the reactor doesn't list them
    // when maven runs inside a single module, so matching coordinates count too
    private static boolean isSibling(ValidationContext context, Dependency dep) {
        MavenProject project = context.getProject();
        return context.isReactorModule(dep)
                || (project.getGroupId().equals(dep.getGroupId()) && project.getVersion().equals(dep.getVersion()));
    }
}
