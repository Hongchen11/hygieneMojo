package io.github.hygienelabs.hygiene.validator;

import io.github.hygienelabs.hygiene.model.Finding;
import io.github.hygienelabs.hygiene.model.HygieneConfiguration;
import io.github.hygienelabs.hygiene.model.Severity;
import io.github.hygienelabs.hygiene.model.ValidationContext;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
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
            ProcessBuilder git = Commands.git(dir,
                            List.of("log", "--no-merges", "--format=%s", "-n", String.valueOf(count)))
                    .redirectErrorStream(true);
            // git translates its messages, keep them in english so the check below works
            git.environment().put("LC_ALL", "C");
            Commands.Result result = Commands.run(git, Commands.TIMEOUT).orElse(null);
            if (result == null) return null;
            if (result.exitCode() != 0) {
                // a fresh repo with no commits yet is still a repo
                return result.output().contains("does not have any commits") ? List.of() : null;
            }
            return result.output().lines().filter(s -> !s.isBlank()).toList();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        } catch (Exception e) {
            return null;
        }
    }

    private static String truncate(String s) {
        if (s.length() <= MAX_SUBJECT) {
            return s;
        }
        int end = s.offsetByCodePoints(0, s.codePointCount(0, MAX_SUBJECT - 3));
        return s.substring(0, end) + "...";
    }
}
