package io.github.hygienelabs.hygiene.validator;

import io.github.hygienelabs.hygiene.model.Finding;
import io.github.hygienelabs.hygiene.model.FindingLocation;
import io.github.hygienelabs.hygiene.model.HygieneConfiguration;
import io.github.hygienelabs.hygiene.model.Severity;
import io.github.hygienelabs.hygiene.model.ValidationContext;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

public final class SensitiveFileValidator implements HygieneValidator {

    private static final Set<String> DEFAULT_SENSITIVE_FILENAMES = Set.of(
            ".env", ".env.local", ".env.production", ".env.staging", ".env.development",
            "application-local.properties", "application-local.yml", "application-local.yaml",
            "secrets.yml", "secrets.yaml", "secrets.json",
            "credentials.json", "serviceaccount.json", "service-account.json",
            "id_rsa", "id_dsa", "id_ecdsa", "id_ed25519",
            ".netrc", "_netrc", ".pypirc", ".git-credentials", ".pgpass", ".htpasswd", "kubeconfig"
    );

    private static final Set<String> DEFAULT_SENSITIVE_EXTENSIONS = Set.of(
            ".pem", ".key", ".p12", ".pfx", ".jks", ".keystore", ".cer", ".der",
            // Apple and PuTTY private keys, and the KeePass password database
            ".p8", ".ppk", ".kdbx",
            // terraform keeps every resource attribute in there, passwords included,
            // and the file is not always called terraform.tfstate
            ".tfstate", ".tfstate.backup"
    );

    @Override
    public ValidationScope scope() {
        return ValidationScope.ROOT_ONLY;
    }

    @Override
    public List<Finding> validate(ValidationContext context) {
        HygieneConfiguration cfg = context.getConfiguration();

        Set<String> sensitiveFilenames  = HygieneConfiguration.merge(
                DEFAULT_SENSITIVE_FILENAMES,  lower(cfg.getAdditionalSensitiveFilenames()));
        Set<String> sensitiveExtensions = HygieneConfiguration.merge(
                DEFAULT_SENSITIVE_EXTENSIONS, lower(cfg.getAdditionalSensitiveExtensions()));

        File root = context.getProjectRoot();
        List<String> candidates = new ArrayList<>();
        scanDirectory(root, root, sensitiveFilenames, sensitiveExtensions, candidates, context);
        if (candidates.isEmpty()) return List.of();

        Optional<GitFiles> git = GitFiles.of(root);
        GitignorePatterns gitignore = GitignorePatterns.parse(ValidatorFileUtils.readGitignoreLines(root));

        List<Finding> findings = new ArrayList<>();
        for (String path : candidates) {
            String name = ValidatorFileUtils.fileName(path);
            if (git.isPresent() && git.get().tracked().contains(path)) {
                // .gitignore has no effect on a file that is already tracked
                findings.add(finding(path, "Sensitive file is committed to git: " + path
                        + " — run 'git rm --cached " + path + "', add it to .gitignore"
                        + " and replace any credentials it contains."));
            } else if (git.isPresent() ? git.get().untracked().contains(path)
                    : !gitignore.isIgnored(path)) {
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
        File[] entries = ValidatorFileUtils.listWithoutLinks(directory);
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
        String name = fileName.toLowerCase(Locale.ROOT);
        return filenames.contains(name) || ValidatorFileUtils.hasExtension(name, extensions)
                || isEnvFile(name);
    }

    private static boolean isEnvFile(String name) {
        // .env.prod, .env.test and friends hold real settings, but the templates
        // (.env.example, .env.sample, .env.template, .env.dist) are meant to be committed
        return name.startsWith(".env.") && name.length() > ".env.".length()
                && !name.endsWith(".example") && !name.endsWith(".sample")
                && !name.endsWith(".template") && !name.endsWith(".dist");
    }

    private static List<String> lower(List<String> names) {
        return names.stream().map(n -> n.toLowerCase(Locale.ROOT)).toList();
    }
}
