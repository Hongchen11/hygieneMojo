package io.github.abhinandanjoshii.hygiene.validator;

import io.github.abhinandanjoshii.hygiene.model.Finding;
import io.github.abhinandanjoshii.hygiene.model.Severity;
import io.github.abhinandanjoshii.hygiene.model.ValidationContext;
import org.apache.maven.model.Dependency;
import org.apache.maven.model.Model;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public final class DuplicateDependencyValidator implements HygieneValidator {

    static final String RULE_ID = "HM-DEP-004";

    @Override
    public List<Finding> validate(ValidationContext context) {
        Model raw = PomModels.raw(context.getProject());
        List<Finding> findings = new ArrayList<>();

        check(context, raw.getDependencies(), "<dependencies>", findings);
        if (raw.getDependencyManagement() != null) {
            check(context, raw.getDependencyManagement().getDependencies(), "<dependencyManagement>", findings);
        }
        return List.copyOf(findings);
    }

    private void check(ValidationContext context, List<Dependency> deps, String section, List<Finding> findings) {
        if (deps == null || deps.size() < 2) return;

        Map<String, List<Dependency>> byKey = new LinkedHashMap<>();
        for (Dependency dep : deps) {
            byKey.computeIfAbsent(key(dep), k -> new ArrayList<>()).add(dep);
        }

        for (Map.Entry<String, List<Dependency>> entry : byKey.entrySet()) {
            List<Dependency> copies = entry.getValue();
            if (copies.size() < 2) continue;

            List<String> versions = copies.stream()
                    .map(d -> Objects.toString(d.getVersion(), "(managed)"))
                    .toList();
            findings.add(Finding.of(
                    Severity.WARNING,
                    getClass().getSimpleName(),
                    "Duplicate dependency in " + section + ": " + entry.getKey()
                            + " declared " + copies.size() + " times with versions " + versions
                            + " — Maven keeps only the last declaration.",
                    RULE_ID,
                    PomLocations.of(context, copies.get(1), "")
            ));
        }
    }

    static String key(Dependency dep) {
        String type = dep.getType() == null || dep.getType().isBlank() ? "jar" : dep.getType();
        String classifier = Objects.toString(dep.getClassifier(), "");
        String key = dep.getGroupId() + ":" + dep.getArtifactId() + ":" + type;
        return classifier.isEmpty() ? key : key + ":" + classifier;
    }
}
