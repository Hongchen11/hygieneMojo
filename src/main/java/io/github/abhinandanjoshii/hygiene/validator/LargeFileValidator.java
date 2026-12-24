package io.github.abhinandanjoshii.hygiene.validator;

import io.github.abhinandanjoshii.hygiene.model.Finding;
import io.github.abhinandanjoshii.hygiene.model.FindingLocation;
import io.github.abhinandanjoshii.hygiene.model.Severity;
import io.github.abhinandanjoshii.hygiene.model.ValidationContext;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

public final class LargeFileValidator implements HygieneValidator {

    private static final long BYTES_PER_MB = 1024L * 1024L;

    @Override
    public ValidationScope scope() {
        return ValidationScope.ROOT_ONLY;
    }

    @Override
    public List<Finding> validate(ValidationContext context) {
        long thresholdBytes = (long) context.getMaxFileSizeMb() * BYTES_PER_MB;
        List<Finding> findings = new ArrayList<>();
        scanDirectory(context.getProjectRoot(), thresholdBytes, findings, context);
        return List.copyOf(findings);
    }

    private void scanDirectory(File directory, long thresholdBytes,
                               List<Finding> findings, ValidationContext context) {
        File[] entries = ValidatorFileUtils.listWithoutLinks(directory);
        if (entries == null) return;

        for (File entry : entries) {
            if (entry.isDirectory()) {
                if (!ValidatorFileUtils.shouldSkipDirectory(entry, context)) {
                    scanDirectory(entry, thresholdBytes, findings, context);
                }
            } else {
                long size = entry.length();
                if (size > thresholdBytes) {
                    findings.add(Finding.of(
                            Severity.WARNING,
                            getClass().getSimpleName(),
                            String.format(
                                    "Large file detected: %s (%.2f MB) — consider using Git LFS or removing from version control.",
                                    entry.getAbsolutePath(),
                                    (double) size / BYTES_PER_MB
                            ),
                            "HM-BLD-002",
                            FindingLocation.file(ValidatorFileUtils.relativePath(context.getProjectRoot(), entry))
                    ));
                }
            }
        }
    }
}
