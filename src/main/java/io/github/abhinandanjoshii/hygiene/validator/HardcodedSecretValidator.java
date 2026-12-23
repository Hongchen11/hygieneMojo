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
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class HardcodedSecretValidator implements HygieneValidator {

    static final String RULE_ID = "HM-SEC-001";
    static final String ENTROPY_RULE_ID = "HM-SEC-002";

    // keys that hold a credential, and how long a value must be to count as one
    private static final List<Credential> CREDENTIALS = List.of(
            new Credential("password/passwd assignment", "password|passwd|pwd", 6),
            new Credential("api_key assignment", "api_key|apikey|api-key", 8),
            new Credential("secret/client_secret assignment", "secret_key|client_secret|secret", 8),
            new Credential("token assignment", "token|auth_token|access_token", 8),
            new Credential("private_key assignment", "private_key|privatekey", 8)
    );

    private static final Pattern AWS_KEY_ID = Pattern.compile("AKIA[0-9A-Z]{16}");
    private static final Pattern BEARER = Pattern.compile("(?i)Bearer\\s+[a-zA-Z0-9\\-._~+/]{20,}");
    private static final Pattern PEM_HEADER =
            Pattern.compile("(?i)-----BEGIN (RSA |EC |OPENSSH )?PRIVATE KEY-----");
    private static final Pattern PEM_BODY = Pattern.compile("[A-Za-z0-9+/=]{40,}");

    private static final List<String> PLACEHOLDER_INDICATORS = List.of(
            "${", "#{", "$(", "<your", "your-", "your_",
            "example", "placeholder", "changeme", "change_me",
            "xxxxxxxx", "aaaaaaaa", "password123",
            "@Value", "System.getenv", "System.getProperty"
    );

    // ant's replace task calls the text it searches for a token
    private static final Pattern ANT_REPLACE = Pattern.compile("<replace(filter)?\\s+token\\s*=");

    // uses: action@<commit> and FROM image@sha256:<digest>, pinning is good practice
    private static final Pattern PIN = Pattern.compile("@(sha256:)?[0-9a-f]{40,64}\\b");
    private static final Pattern CHECKSUM_KEY = Pattern.compile("(?i)^[^=:]*(sha-?(1|256|384|512)|checksum)[^=:]*[=:]");

    private static final Set<String> DEFAULT_SCANNED_EXTENSIONS = Set.of(
            ".java", ".xml", ".yml", ".yaml", ".properties",
            ".json", ".env", ".config", ".conf", ".ini", ".gradle", ".sh"
    );

    private static final Set<String> CODE_EXTENSIONS = Set.of(
            ".java", ".gradle", ".groovy", ".kt", ".kts", ".scala"
    );

    private static final String MAVEN_DIRECTORY = ".mvn";

    private static final Pattern CONSTANT_NAME = Pattern.compile("[A-Z]+(_[A-Z]+)+");
    private static final Pattern EXPRESSION_TAIL = Pattern.compile("[^\\w.-].*$");
    private static final Pattern WORD_BOUNDARY = Pattern.compile("[._-]+|(?<=[a-z0-9])(?=[A-Z])");
    private static final Pattern WORD = Pattern.compile("[A-Za-z]+[0-9]?");
    private static final Set<String> CREDENTIAL_WORDS = Set.of(
            "password", "passwd", "pwd", "secret", "token", "key",
            "apikey", "secretkey", "privatekey", "accesstoken", "authtoken"
    );

    private record Credential(String label, Pattern assignment, Pattern beforeLiteral,
                              Pattern value, Pattern insideLiteral) {

        Credential(String label, String keys, int minLength) {
            this(label,
                    // password=x, password: "x"
                    Pattern.compile("(?i)(" + keys + ")\\s*[:=]\\s*['\"]?(?![<`])[^\\s'\"${}]{" + minLength + ",}"),
                    // the code in front of the literal in: String password = "x"
                    Pattern.compile("(?i)(" + keys + ")\\s*[:=]\\s*$"),
                    Pattern.compile("^[^\\s'\"${}]{" + minLength + ",}"),
                    // "jdbc:h2:mem?user=sa&password=x"
                    Pattern.compile("(?i)(" + keys + ")=([a-z0-9][^\\s'\"${}&;]{" + (minLength - 1) + ",})"));
        }
    }

    private record Literal(String before, String content) {}

    @Override
    public ValidationScope scope() {
        return ValidationScope.ROOT_ONLY;
    }

    @Override
    public List<Finding> validate(ValidationContext context) {
        Set<String> extensions = HygieneConfiguration.merge(
                DEFAULT_SCANNED_EXTENSIONS,
                context.getConfiguration().getAdditionalScannedExtensions()
        );

        List<Finding> findings = new ArrayList<>();
        scanDirectory(context.getProjectRoot(), context.getProjectRoot(),
                extensions, findings, context);
        return List.copyOf(findings);
    }

    private void scanDirectory(File projectRoot, File directory, Set<String> extensions,
                               List<Finding> findings, ValidationContext context) {
        File[] entries = directory.listFiles();
        if (entries == null) return;

        for (File entry : entries) {
            if (entry.isDirectory()) {
                if (isSkipped(entry, context)) continue;
                // test fixtures are full of fake credentials, too noisy to scan
                if (ValidatorFileUtils.isTestSourceDirectory(projectRoot, entry)) continue;
                scanDirectory(projectRoot, entry, extensions, findings, context);
            } else if (ValidatorFileUtils.hasExtension(entry.getName(), extensions) || isDockerfile(entry.getName())) {
                scanFile(projectRoot, entry, findings, context);
            }
        }
    }

    // .mvn is noise for the other checks, but jvm.config and maven.config can hold credentials
    private static boolean isSkipped(File directory, ValidationContext context) {
        if (directory.getName().equals(MAVEN_DIRECTORY)) {
            return context.getConfiguration().getAdditionalSkipDirectories().contains(MAVEN_DIRECTORY);
        }
        return ValidatorFileUtils.shouldSkipDirectory(directory, context);
    }

    private static boolean isDockerfile(String name) {
        return name.equals("Dockerfile") || name.startsWith("Dockerfile.") || name.endsWith(".Dockerfile");
    }

    private void scanFile(File projectRoot, File file, List<Finding> findings, ValidationContext context) {
        List<String> lines = ValidatorFileUtils.readLinesSilently(file);
        HygieneConfiguration cfg = context.getConfiguration();
        boolean entropy = cfg.isEntropyDetection() && !isLockfile(file.getName());
        boolean code = ValidatorFileUtils.hasExtension(file.getName(), CODE_EXTENSIONS);
        String relative = ValidatorFileUtils.relativePath(projectRoot, file);
        boolean inTextBlock = false;

        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);
            String trimmed = line.trim();
            boolean textBlockLine = inTextBlock;
            if (code && togglesTextBlock(line)) inTextBlock = !inTextBlock;

            if (isComment(trimmed)) continue;
            if (containsPlaceholder(trimmed) || ANT_REPLACE.matcher(trimmed).find()) continue;

            String match = matchToken(line);
            if (match == null && PEM_HEADER.matcher(line).find() && (!code || hasKeyMaterial(lines, i))) {
                match = "private key block (PEM header)";
            }
            if (match == null) {
                match = code ? matchCode(line, textBlockLine) : matchAssignment(line);
            }

            if (match != null) {
                findings.add(Finding.of(
                        Severity.ERROR,
                        getClass().getSimpleName(),
                        "Potential hardcoded secret at "
                                + file.getAbsolutePath() + ":" + (i + 1)
                                + " — matched pattern: " + match,
                        RULE_ID,
                        FindingLocation.at(relative, i + 1)
                ));
            } else if (entropy && !isPinOrChecksum(trimmed)) {
                checkEntropy(file, relative, i + 1, trimmed, cfg.getEntropyThreshold(), findings);
            }
        }
    }

    // values that are recognizable on their own, whatever they are assigned to
    private static String matchToken(String line) {
        if (AWS_KEY_ID.matcher(line).find()) return "AWS access key ID";
        if (BEARER.matcher(line).find()) return "Bearer token literal";
        return null;
    }

    private static String matchAssignment(String line) {
        for (Credential c : CREDENTIALS) {
            if (c.assignment().matcher(line).find()) return c.label();
        }
        return null;
    }

    // in code only a string literal can be a hardcoded secret, password = request.getParameter("x") is not one
    private static String matchCode(String line, boolean inTextBlock) {
        if (inTextBlock) return matchInsideLiteral(line);

        for (Literal literal : literals(line)) {
            for (Credential c : CREDENTIALS) {
                if (c.beforeLiteral().matcher(literal.before()).find()
                        && c.value().matcher(literal.content()).find()
                        && !looksLikeName(literal.content())) {
                    return c.label();
                }
            }
            String match = matchInsideLiteral(literal.content());
            if (match != null) return match;
        }
        return null;
    }

    private static String matchInsideLiteral(String content) {
        for (Credential c : CREDENTIALS) {
            Matcher matcher = c.insideLiteral().matcher(content);
            while (matcher.find()) {
                // the first word is enough, sql has expressions such as lease_token=lease_token+1
                if (!looksLikeName(EXPRESSION_TAIL.matcher(matcher.group(2)).replaceFirst(""))) return c.label();
            }
        }
        return null;
    }

    // PASSWORD = "db.password" is the name of a setting, not its value
    static boolean looksLikeName(String value) {
        if (CONSTANT_NAME.matcher(value).matches()) return true;

        String last = "";
        for (String word : WORD_BOUNDARY.split(value)) {
            if (word.isEmpty()) continue;
            if (!WORD.matcher(word).matches()) return false;
            last = word;
        }
        return CREDENTIAL_WORDS.contains(last.toLowerCase(Locale.ROOT));
    }

    // a literal without an end on this line is left out
    private static List<Literal> literals(String line) {
        List<Literal> result = new ArrayList<>();
        int start = -1;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (start >= 0 && c == '\\') {
                i++;
            } else if (start < 0 && (c == '"' || c == '\'')) {
                start = i;
            } else if (start >= 0 && c == line.charAt(start)) {
                result.add(new Literal(line.substring(0, start), line.substring(start + 1, i)));
                start = -1;
            }
        }
        return result;
    }

    private static boolean togglesTextBlock(String line) {
        return (line.split("\"\"\"", -1).length - 1) % 2 == 1;
    }

    // code that parses or writes keys mentions the header too, a real key has its body next to it
    private static boolean hasKeyMaterial(List<String> lines, int header) {
        return PEM_BODY.matcher(lines.get(header)).find()
                || (header + 1 < lines.size() && PEM_BODY.matcher(lines.get(header + 1)).find());
    }

    private static boolean isPinOrChecksum(String line) {
        return PIN.matcher(line).find() || CHECKSUM_KEY.matcher(line).find();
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

    private static boolean isLockfile(String name) {
        return name.endsWith("-lock.json") || name.equals("npm-shrinkwrap.json");
    }

    private static boolean isComment(String trimmed) {
        return trimmed.startsWith("//")
                || trimmed.startsWith("#")
                || trimmed.startsWith("*")
                || trimmed.startsWith("<!--");
    }

    private static boolean containsPlaceholder(String line) {
        String lower = line.toLowerCase();
        for (String indicator : PLACEHOLDER_INDICATORS) {
            if (lower.contains(indicator.toLowerCase())) return true;
        }
        return false;
    }
}
