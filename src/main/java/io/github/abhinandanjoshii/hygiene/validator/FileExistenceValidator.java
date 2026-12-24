package io.github.abhinandanjoshii.hygiene.validator;

import io.github.abhinandanjoshii.hygiene.model.Finding;
import io.github.abhinandanjoshii.hygiene.model.HygieneConfiguration;
import io.github.abhinandanjoshii.hygiene.model.Severity;
import io.github.abhinandanjoshii.hygiene.model.ValidationContext;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

public final class FileExistenceValidator implements HygieneValidator {

    private static final List<String> DEFAULT_README_CANDIDATES =
            List.of("README.md", "README", "readme.md", "README.rst", "README.adoc", "README.txt");

    private static final List<String> DEFAULT_LICENSE_CANDIDATES =
            List.of("LICENSE", "LICENSE.txt", "LICENSE.md", "COPYING");

    private record DocumentGroup(String label, String ruleId, List<String> candidates) {}

    @Override
    public ValidationScope scope() {
        return ValidationScope.ROOT_ONLY;
    }

    @Override
    public List<Finding> validate(ValidationContext context) {
        HygieneConfiguration cfg = context.getConfiguration();
        File root = context.getProjectRoot();

        List<DocumentGroup> groups = List.of(
                new DocumentGroup("README", "HM-GOV-001",
                        HygieneConfiguration.overrideOrDefault(
                                DEFAULT_README_CANDIDATES, cfg.getReadmeCandidates())),
                new DocumentGroup("LICENSE", "HM-GOV-002",
                        HygieneConfiguration.overrideOrDefault(
                                DEFAULT_LICENSE_CANDIDATES, cfg.getLicenseCandidates()))
        );

        List<Finding> findings = new ArrayList<>();

        for (DocumentGroup group : groups) {
            boolean found = group.candidates().stream()
                    .anyMatch(name -> new File(root, name).isFile());

            if (!found) {
                findings.add(Finding.of(
                        Severity.WARNING,
                        getClass().getSimpleName(),
                        group.label() + " not found. Expected one of: " + group.candidates(),
                        group.ruleId()
                ));
            }
        }

        return List.copyOf(findings);
    }
}
