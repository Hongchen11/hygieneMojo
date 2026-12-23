package io.github.abhinandanjoshii.hygiene.validator;

import io.github.abhinandanjoshii.hygiene.model.Finding;
import io.github.abhinandanjoshii.hygiene.model.FindingLocation;
import io.github.abhinandanjoshii.hygiene.model.Severity;
import io.github.abhinandanjoshii.hygiene.model.ValidationContext;
import org.apache.maven.model.Dependency;

import java.util.ArrayList;
import java.util.List;

public final class SnapshotDependencyValidator implements HygieneValidator {
    private static final String SNAPSHOT_SUFFIX = "-SNAPSHOT";

    @Override
    public List<Finding> validate(ValidationContext context) {
        List<Finding> findings = new ArrayList<>();

        for (Dependency dep : context.getProject().getDependencies()) {
            if (isSnapshot(dep.getVersion()) && !DeclaredVersions.isSibling(
                    context, dep.getGroupId(), dep.getArtifactId(), dep.getVersion())) {
                findings.add(finding(Severity.ERROR, "dependency",
                        dep.getGroupId() + ":" + dep.getArtifactId() + ":" + dep.getVersion(),
                        PomLocations.of(context, dep, "version")));
            }
        }
        for (DeclaredVersions.Declared declared : DeclaredVersions.of(context)) {
            if (isSnapshot(declared.version())) {
                findings.add(finding(declared.used() ? Severity.ERROR : Severity.WARNING,
                        declared.kind(), declared.coordinates(), declared.location()));
            }
        }
        return List.copyOf(findings);
    }

    private Finding finding(Severity severity, String kind, String coordinates, FindingLocation location) {
        return Finding.of(severity, getClass().getSimpleName(),
                "SNAPSHOT " + kind + " detected: " + coordinates
                        + " — SNAPSHOT versions produce non-reproducible builds.",
                "HM-DEP-001", location);
    }

    private static boolean isSnapshot(String version) {
        return version != null && version.endsWith(SNAPSHOT_SUFFIX);
    }
}
