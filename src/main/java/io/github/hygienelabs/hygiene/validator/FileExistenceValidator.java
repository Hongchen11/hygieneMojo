package io.github.hygienelabs.hygiene.validator;

import io.github.hygienelabs.hygiene.model.Finding;
import io.github.hygienelabs.hygiene.model.HygieneConfiguration;
import io.github.hygienelabs.hygiene.model.Severity;
import io.github.hygienelabs.hygiene.model.ValidationContext;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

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

        // List the root once; names are compared ignoring case, so Readme.md
        // counts on Linux as well as on macOS and Windows.
        File[] entries = root.listFiles(File::isFile);
        Set<String> fileNames = entries == null ? Set.of() : Stream.of(entries)
                .map(entry -> entry.getName().toLowerCase(Locale.ROOT))
                .collect(Collectors.toSet());

        for (DocumentGroup group : groups) {
            boolean found = group.candidates().stream()
                    .anyMatch(name -> fileNames.contains(name.toLowerCase(Locale.ROOT))
                            || new File(root, name).isFile());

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
