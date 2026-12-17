package io.github.abhinandanjoshii.hygiene.validator;

import io.github.abhinandanjoshii.hygiene.model.Finding;
import io.github.abhinandanjoshii.hygiene.model.HygieneConfiguration;
import io.github.abhinandanjoshii.hygiene.model.Severity;
import io.github.abhinandanjoshii.hygiene.model.ValidationContext;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class ConventionalCommitValidator implements HygieneValidator {

    static final String RULE_ID = "HM-SCM-001";

    static final List<String> DEFAULT_TYPES = List.of(
            "feat", "fix", "docs", "style", "refactor", "perf",
            "test", "build", "ci", "chore", "revert"
    );

    private static final Pattern CONVENTIONAL = Pattern.compile(
            "^(\\w+)(?:\\(([\\w\\-./ ]+)\\))?(!)?: (\\S.*)$");

    private static final int MAX_SUBJECT = 72;

    @Override
    public ValidationScope scope() {
        return ValidationScope.ROOT_ONLY;
    }

    @Override
    public List<Finding> validate(ValidationContext context) {
        HygieneConfiguration cfg = context.getConfiguration();
        if (!cfg.isValidateCommits()) return List.of();

        List<String> subjects = recentSubjects(context.getProjectRoot(), cfg.getCommitCheckCount());
        if (subjects == null) {
            return List.of(Finding.of(Severity.INFO, getClass().getSimpleName(),
                    "Not a Git repository (or git is not on the PATH) — skipping commit message validation.",
                    RULE_ID));
        }

        List<String> allowed = cfg.getAllowedCommitTypes().isEmpty()
                ? DEFAULT_TYPES
                : cfg.getAllowedCommitTypes().stream().map(t -> t.toLowerCase(Locale.ROOT)).toList();
        return checkSubjects(subjects, allowed);
    }

    List<Finding> checkSubjects(List<String> subjects, List<String> allowedTypes) {
        List<Finding> findings = new ArrayList<>();
        for (String raw : subjects) {
            String subject = raw.strip();
            if (subject.isEmpty() || isGenerated(subject)) continue;

            Matcher m = CONVENTIONAL.matcher(subject);
            if (!m.matches()) {
                findings.add(Finding.of(Severity.WARNING, getClass().getSimpleName(),
                        "Non-conventional commit: \"" + truncate(subject)
                                + "\" — expected format: type(scope): description",
                        RULE_ID));
                continue;
            }

            String type = m.group(1).toLowerCase(Locale.ROOT);
            if (!allowedTypes.contains(type)) {
                findings.add(Finding.of(Severity.WARNING, getClass().getSimpleName(),
                        "Unknown commit type '" + m.group(1) + "' in \"" + truncate(subject)
                                + "\" — allowed types: " + allowedTypes,
                        RULE_ID));
            }
        }
        return List.copyOf(findings);
    }

    // messages git writes itself, not worth flagging
    private static boolean isGenerated(String subject) {
        return subject.startsWith("Merge ") || subject.startsWith("Revert \"");
    }

    // null means git is unavailable or this is not a work tree
    static List<String> recentSubjects(File dir, int count) {
        try {
            ProcessBuilder pb = new ProcessBuilder(
                    "git", "log", "--no-merges", "--format=%s", "-n", String.valueOf(count))
                    .directory(dir)
                    .redirectErrorStream(true);
            // git translates its messages, keep them in english so the check below works
            pb.environment().put("LC_ALL", "C");
            Process process = pb.start();
            String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            if (!process.waitFor(30, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                return null;
            }
            if (process.exitValue() != 0) {
                // a fresh repo with no commits yet is still a repo
                return output.contains("does not have any commits") ? List.of() : null;
            }
            return output.lines().filter(s -> !s.isBlank()).toList();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        } catch (Exception e) {
            return null;
        }
    }

    private static String truncate(String s) {
        return s.length() <= MAX_SUBJECT ? s : s.substring(0, MAX_SUBJECT - 3) + "...";
    }
}
