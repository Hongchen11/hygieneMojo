package io.github.abhinandanjoshii.hygiene.validator;

import io.github.abhinandanjoshii.hygiene.model.Finding;
import io.github.abhinandanjoshii.hygiene.model.FindingLocation;
import io.github.abhinandanjoshii.hygiene.model.Severity;
import io.github.abhinandanjoshii.hygiene.model.ValidationContext;
import org.apache.maven.model.Dependency;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public final class DependencyVersionPinningValidator implements HygieneValidator {
    private static final Set<String> TEST_ONLY_GROUP_PREFIXES = Set.of(
            "junit",
            "org.junit",
            "org.mockito",
            "org.assertj",
            "org.hamcrest",
            "org.testng",
            "org.easymock",
            "com.github.tomakehurst",
            "com.h2database",
            "org.springframework.boot:spring-boot-test",
            "org.springframework.boot:spring-boot-starter-test",
            "org.testcontainers",
            "io.rest-assured",
            "org.awaitility"
    );

    // maven looks up the newest version for both
    private static final Set<String> LATEST = Set.of("LATEST", "RELEASE");

    @Override
    public List<Finding> validate(ValidationContext context) {
        List<Finding> findings = new ArrayList<>();

        for (Dependency dep : context.getProject().getDependencies()) {
            if (isFloating(dep.getVersion())) {
                findings.add(floating(Severity.ERROR, dep.getVersion(), "",
                        dep.getGroupId() + ":" + dep.getArtifactId() + ":" + dep.getVersion(),
                        PomLocations.of(context, dep, "version")));
            }

            if (isTestLibraryInCompileScope(dep)) {
                findings.add(Finding.of(
                        Severity.WARNING,
                        getClass().getSimpleName(),
                        "Test library in compile scope: "
                                + dep.getGroupId() + ":" + dep.getArtifactId()
                                + " — declare with <scope>test</scope> to prevent"
                                + " it bleeding into production artifacts.",
                        "HM-DEP-003",
                        PomLocations.of(context, dep, "scope")
                ));
            }
        }

        for (DeclaredVersions.Declared declared : DeclaredVersions.of(context)) {
            if (isFloating(declared.version())) {
                findings.add(floating(declared.used() ? Severity.ERROR : Severity.WARNING, declared.version(),
                        " in " + declared.kind(), declared.coordinates(), declared.location()));
            }
        }
        return List.copyOf(findings);
    }

    private Finding floating(Severity severity, String version, String where, String coordinates,
                             FindingLocation location) {
        boolean range = !LATEST.contains(version.trim());
        return Finding.of(severity, getClass().getSimpleName(),
                (range ? "Version range" : "Version " + version.trim()) + " detected" + where + ": " + coordinates
                        + (range ? " — version ranges break reproducible builds."
                                 : " — the build changes whenever a new version is published.")
                        + " Use a pinned version instead.",
                "HM-DEP-002", location);
    }

    private static boolean isFloating(String version) {
        if (version == null || version.isBlank()) return false;
        char first = version.trim().charAt(0);
        return first == '[' || first == '(' || LATEST.contains(version.trim());
    }

    private static boolean isTestLibraryInCompileScope(Dependency dep) {
        String scope = dep.getScope();
        if ("test".equalsIgnoreCase(scope) || "provided".equalsIgnoreCase(scope)) {
            return false;
        }

        String groupId = dep.getGroupId();
        if (groupId == null) return false;

        if ("runtime".equalsIgnoreCase(scope) && groupId.startsWith("com.h2database")) {
            return false;
        }

        // some entries are groupId:artifactId so match against both forms
        String coordinates = groupId + ":" + dep.getArtifactId();
        for (String prefix : TEST_ONLY_GROUP_PREFIXES) {
            String candidate = prefix.contains(":") ? coordinates : groupId;
            if (candidate.startsWith(prefix)) return true;
        }
        return false;
    }
}
