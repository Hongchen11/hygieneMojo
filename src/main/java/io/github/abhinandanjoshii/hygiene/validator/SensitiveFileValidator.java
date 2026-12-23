package io.github.abhinandanjoshii.hygiene.validator;

import io.github.abhinandanjoshii.hygiene.model.Finding;
import io.github.abhinandanjoshii.hygiene.model.FindingLocation;
import io.github.abhinandanjoshii.hygiene.model.HygieneConfiguration;
import io.github.abhinandanjoshii.hygiene.model.Severity;
import io.github.abhinandanjoshii.hygiene.model.ValidationContext;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

public final class SensitiveFileValidator implements HygieneValidator {

    private static final Set<String> DEFAULT_SENSITIVE_FILENAMES = Set.of(
            ".env", ".env.local", ".env.production", ".env.staging", ".env.development",
            "application-local.properties", "application-local.yml", "application-local.yaml",
            "secrets.yml", "secrets.yaml", "secrets.json",
            "credentials.json", "serviceaccount.json", "service-account.json"
    );

    private static final Set<String> DEFAULT_SENSITIVE_EXTENSIONS = Set.of(
            ".pem", ".key", ".p12", ".pfx", ".jks", ".keystore", ".cer", ".der"
    );

    @Override
    public ValidationScope scope() {
        return ValidationScope.ROOT_ONLY;
    }

    @Override
    public List<Finding> validate(ValidationContext context) {
        HygieneConfiguration cfg = context.getConfiguration();

        Set<String> sensitiveFilenames  = HygieneConfiguration.merge(
                DEFAULT_SENSITIVE_FILENAMES,  cfg.getAdditionalSensitiveFilenames());
        Set<String> sensitiveExtensions = HygieneConfiguration.merge(
                DEFAULT_SENSITIVE_EXTENSIONS, cfg.getAdditionalSensitiveExtensions());

        File root = context.getProjectRoot();
        List<String> candidates = new ArrayList<>();
        scanDirectory(root, root, sensitiveFilenames, sensitiveExtensions, candidates, context);
        if (candidates.isEmpty()) return List.of();

        Optional<GitFiles> git = GitFiles.of(root);
        List<String> gitignoreLines = ValidatorFileUtils.readGitignoreLines(root);

        List<Finding> findings = new ArrayList<>();
        for (String path : candidates) {
            String name = path.substring(path.lastIndexOf('/') + 1);
            if (git.isPresent() && git.get().tracked().contains(path)) {
                // .gitignore has no effect on a file that is already tracked
                findings.add(finding(path, "Sensitive file is committed to git: " + path
                        + " — run 'git rm --cached " + path + "', add it to .gitignore"
                        + " and replace any credentials it contains."));
            } else if (git.isPresent() ? git.get().untracked().contains(path)
                    : !isGitignored(name, path, gitignoreLines)) {
                findings.add(finding(path, "Sensitive file present and not excluded by .gitignore: " + path
                        + " — add '" + name + "' to .gitignore."));
            }
        }
        return List.copyOf(findings);
    }

    private Finding finding(String path, String message) {
        return Finding.of(Severity.ERROR, getClass().getSimpleName(), message,
                "HM-SEC-003", FindingLocation.file(path));
    }

    private void scanDirectory(File projectRoot, File directory,
                               Set<String> filenames, Set<String> extensions,
                               List<String> candidates, ValidationContext context) {
        File[] entries = directory.listFiles();
        if (entries == null) return;

        for (File entry : entries) {
            if (entry.isDirectory()) {
                if (ValidatorFileUtils.shouldSkipDirectory(entry, context)) continue;
                // tls tests need certificates and keys, they protect nothing
                if (ValidatorFileUtils.isTestSourceDirectory(projectRoot, entry)) continue;
                scanDirectory(projectRoot, entry, filenames, extensions, candidates, context);
            } else if (isSensitive(entry.getName(), filenames, extensions)) {
                candidates.add(ValidatorFileUtils.relativePath(projectRoot, entry));
            }
        }
    }

    private static boolean isSensitive(String fileName,
                                       Set<String> filenames, Set<String> extensions) {
        if (filenames.contains(fileName)) return true;
        for (String ext : extensions) {
            if (fileName.endsWith(ext)) return true;
        }
        return false;
    }

    // a rough reading of .gitignore, only used when git itself is not available
    static boolean isGitignored(String fileName, String relativePath,
                                List<String> gitignoreLines) {
        for (String rawEntry : gitignoreLines) {
            String entry = rawEntry.trim();
            if (entry.isEmpty() || entry.startsWith("#")) continue;
            if (entry.startsWith("./")) entry = entry.substring(2);
            if (entry.startsWith("/"))  entry = entry.substring(1);
            String pattern = entry.endsWith("/")
                    ? entry.substring(0, entry.length() - 1) : entry;

            if (pattern.equals(fileName))     return true;
            if (pattern.equals(relativePath)) return true;

            if (pattern.startsWith("*") && !pattern.contains("/")) {
                if (fileName.endsWith(pattern.substring(1))) return true;
            }
            if (pattern.endsWith("*") && !pattern.contains("/")) {
                String prefix = pattern.substring(0, pattern.length() - 1);
                if (!prefix.isEmpty() && fileName.startsWith(prefix)) return true;
            }
        }
        return false;
    }
}
