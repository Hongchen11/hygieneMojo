package io.github.abhinandanjoshii.hygiene.validator;

import io.github.abhinandanjoshii.hygiene.model.Finding;
import io.github.abhinandanjoshii.hygiene.model.FindingLocation;
import io.github.abhinandanjoshii.hygiene.model.HygieneConfiguration;
import io.github.abhinandanjoshii.hygiene.model.Severity;
import io.github.abhinandanjoshii.hygiene.model.ValidationContext;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

public final class HardcodedSecretValidator implements HygieneValidator {

    static final String RULE_ID = "HM-SEC-001";
    static final String ENTROPY_RULE_ID = "HM-SEC-002";

    // calls that fetch a value, the names in them can be long enough to look random
    private static final List<String> LOOKUPS = List.of("@Value", "System.getenv", "System.getProperty");

    // uses: action@<commit> and FROM image@sha256:<digest>, pinning is good practice
    private static final Pattern PIN = Pattern.compile("@(sha256:)?[0-9a-f]{40,64}\\b");
    private static final Pattern CHECKSUM_KEY = Pattern.compile("(?i)^[^=:]*(sha-?(1|256|384|512)|checksum)[^=:]*[=:]");

    private static final Set<String> DEFAULT_SCANNED_EXTENSIONS = Set.of(
            ".java", ".kt", ".kts", ".xml", ".yml", ".yaml", ".properties",
            ".json", ".env", ".config", ".conf", ".ini", ".gradle", ".sh",
            ".tf", ".tfvars", ".toml", ".py", ".js", ".ts", ".go",
            ".tsx", ".jsx", ".mjs", ".cjs", ".vue", ".groovy",
            ".sql", ".ps1", ".bat", ".cmd", ".mk"
    );

    // build files that have no extension
    private static final Set<String> SCANNED_NAMES = Set.of("Jenkinsfile", "Makefile", "makefile", "GNUmakefile");

    // .env.example and the like are committed on purpose
    private static final Set<String> ENV_TEMPLATES = Set.of(".example", ".sample", ".template", ".dist");

    @Override
    public ValidationScope scope() {
        return ValidationScope.ROOT_ONLY;
    }

    @Override
    public List<Finding> validate(ValidationContext context) {
        List<Finding> findings = new ArrayList<>();
        for (String path : RepositoryFiles.list(context)) {
            if (isScanned(path, context.getConfiguration())) scanFile(context, path, findings);
        }
        return List.copyOf(findings);
    }

    static boolean isScanned(String path, HygieneConfiguration cfg) {
        // test fixtures are full of fake credentials, too noisy to scan
        if (RepositoryFiles.isTestSource(path)) return false;

        String name = ValidatorFileUtils.fileName(path);
        if (name.startsWith(".env.")) return !ValidatorFileUtils.hasExtension(name, ENV_TEMPLATES);
        return name.equals(".npmrc") || isDockerfile(name) || SCANNED_NAMES.contains(name)
                || ValidatorFileUtils.hasExtension(name,
                HygieneConfiguration.merge(DEFAULT_SCANNED_EXTENSIONS, cfg.getAdditionalScannedExtensions()));
    }

    private static boolean isDockerfile(String name) {
        return name.equals("Dockerfile") || name.startsWith("Dockerfile.") || name.endsWith(".Dockerfile");
    }

    private void scanFile(ValidationContext context, String path, List<Finding> findings) {
        File file = new File(context.getProjectRoot(), path);
        List<String> lines = RepositoryFiles.readLines(context, path);
        HygieneConfiguration cfg = context.getConfiguration();
        String name = file.getName();
        boolean entropy = cfg.isEntropyDetection() && hasReadableValues(name);
        boolean code = SecretPatterns.isCode(name);
        boolean inTextBlock = false;

        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);
            boolean textBlockLine = inTextBlock;
            if (code && togglesTextBlock(line)) inTextBlock = !inTextBlock;

            String next = i + 1 < lines.size() ? lines.get(i + 1) : "";
            String match = SecretPatterns.match(name, line, next, textBlockLine);
            if (match != null) {
                findings.add(Finding.of(
                        Severity.ERROR,
                        getClass().getSimpleName(),
                        "Potential hardcoded secret at "
                                + file.getAbsolutePath() + ":" + (i + 1)
                                + " — matched pattern: " + match,
                        RULE_ID,
                        FindingLocation.at(path, i + 1)
                ));
            } else if (entropy && canHoldRandomSecret(name, line.trim())) {
                checkEntropy(file, path, i + 1, line.trim(), cfg.getEntropyThreshold(), findings);
            }
        }
    }

    private static boolean togglesTextBlock(String line) {
        return (line.split("\"\"\"", -1).length - 1) % 2 == 1;
    }

    // lockfiles are full of hashes, and scripts for the browser of embedded data
    private static boolean hasReadableValues(String name) {
        return !name.endsWith("-lock.json") && !name.equals("npm-shrinkwrap.json")
                && !ValidatorFileUtils.hasExtension(name, ValidatorFileUtils.SCRIPT_EXTENSIONS)
                && !name.endsWith(".vue");
    }

    private static boolean canHoldRandomSecret(String fileName, String line) {
        return !SecretPatterns.isComment(fileName, line)
                && !SecretPatterns.isPlaceholder(line)
                && LOOKUPS.stream().noneMatch(line::contains)
                && !PIN.matcher(line).find()
                && !CHECKSUM_KEY.matcher(line).find();
    }

    private void checkEntropy(File file, String relative, int lineNo, String line,
                              double threshold, List<Finding> findings) {
        String value = assignedValue(line);
        if (value == null) return;

        List<String> candidates = new ArrayList<>(EntropyUtils.findHighEntropyBase64(value, threshold));
        candidates.addAll(EntropyUtils.findHighEntropyHex(value, threshold));
        if (candidates.isEmpty()) return;

        double max = candidates.stream().mapToDouble(EntropyUtils::shannonEntropy).max().orElse(0);
        findings.add(Finding.of(
                Severity.WARNING,
                getClass().getSimpleName(),
                "High-entropy string at " + file.getAbsolutePath() + ":" + lineNo
                        + String.format(Locale.ROOT, " (%.2f bits/char)", max)
                        + " — possible hardcoded secret.",
                ENTROPY_RULE_ID,
                FindingLocation.at(relative, lineNo)
        ));
    }

    // only the right-hand side of key=value / key: value, so the key name doesn't skew entropy
    static String assignedValue(String line) {
        int eq = line.indexOf('=');
        int colon = line.indexOf(':');
        int idx = eq < 0 ? colon : (colon < 0 ? eq : Math.min(eq, colon));
        if (idx < 0 || idx == line.length() - 1) return null;
        return line.substring(idx + 1);
    }
}
