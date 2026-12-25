package io.github.hygienelabs.hygiene.validator;

import io.github.hygienelabs.hygiene.model.Finding;
import io.github.hygienelabs.hygiene.model.HygieneConfiguration;
import io.github.hygienelabs.hygiene.model.Severity;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static io.github.hygienelabs.hygiene.TestProjects.context;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class ConventionalCommitValidatorTest {

    @TempDir
    Path root;

    private final ConventionalCommitValidator validator = new ConventionalCommitValidator();

    private List<Finding> check(String... subjects) {
        return validator.checkSubjects(List.of(subjects), ConventionalCommitValidator.DEFAULT_TYPES);
    }

    private static HygieneConfiguration enabled() {
        HygieneConfiguration cfg = new HygieneConfiguration();
        cfg.setValidateCommits(true);
        return cfg;
    }

    @Test
    void disabledByDefault() {
        assertThat(validator.validate(context(root))).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "feat: add new validator",
            "fix(core): handle null version",
            "feat(my-scope): hyphenated scope",
            "refactor(report/sarif): nested scope",
            "feat!: drop java 11",
            "feat(api)!: remove deprecated factory",
            "Docs: capitalized type is fine"
    })
    void conventionalSubjectsPass(String subject) {
        assertThat(check(subject)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"fixed a bug", "feat:missing space", "feat(): empty scope", ": no type", "update readme"})
    void nonConventionalSubjectsWarn(String subject) {
        assertThat(check(subject)).singleElement().satisfies(f -> {
            assertThat(f.severity()).isEqualTo(Severity.WARNING);
            assertThat(f.ruleId()).isEqualTo("HM-SCM-001");
            assertThat(f.message()).contains("Non-conventional");
        });
    }

    @Test
    void unknownTypeWarns() {
        assertThat(check("yolo: whatever")).singleElement()
                .satisfies(f -> assertThat(f.message()).contains("Unknown commit type 'yolo'"));
    }

    @Test
    void mergeAndRevertSubjectsAreSkipped() {
        assertThat(check("Merge branch 'main' into feature", "Revert \"feat: thing\"", "")).isEmpty();
    }

    @Test
    void customTypesReplaceDefaults() {
        List<Finding> findings = validator.checkSubjects(
                List.of("feat: x", "wip: y"), List.of("wip"));

        assertThat(findings).singleElement()
                .satisfies(f -> assertThat(f.message()).contains("'feat'"));
    }

    @Test
    void longSubjectsAreTruncated() {
        assertThat(check("x".repeat(200))).singleElement()
                .satisfies(f -> assertThat(f.message()).contains("...").hasSizeLessThan(200));
    }

    @Test
    void notARepositoryIsInfo() {
        assertThat(validator.validate(context(root, enabled()))).singleElement().satisfies(f -> {
            assertThat(f.severity()).isEqualTo(Severity.INFO);
            assertThat(f.message()).contains("Not a Git repository");
        });
    }

    @Test
    void readsRealGitHistory() throws Exception {
        assumeTrue(git("--version"), "git not available");
        assumeTrue(git("init", "-q"));
        commit("feat: first");
        commit("did some stuff");
        commit("fix(parser): second");

        HygieneConfiguration cfg = enabled();
        assertThat(validator.validate(context(root, cfg))).singleElement()
                .satisfies(f -> assertThat(f.message()).contains("did some stuff"));

        cfg.setCommitCheckCount(1);
        assertThat(validator.validate(context(root, cfg))).isEmpty();
    }

    @Test
    void baselineModeOnlyReadsTheCommitsTheBranchAdds() throws Exception {
        assumeTrue(git("--version"), "git not available");
        assumeTrue(git("init", "-q"));
        assumeTrue(git("checkout", "-q", "-b", "main"));
        commit("old commit without a type");

        assumeTrue(git("checkout", "-q", "-b", "feature"));
        commit("docs: change");

        HygieneConfiguration cfg = enabled();
        cfg.setBaseline(true);
        cfg.setBaselineBranch("main");

        assertThat(validator.validate(context(root, cfg))).isEmpty();
    }

    @Test
    void baselineModeWithoutTheBranchReadsEveryCommit() throws Exception {
        assumeTrue(git("--version"), "git not available");
        assumeTrue(git("init", "-q"));
        commit("old commit without a type");

        HygieneConfiguration cfg = enabled();
        cfg.setBaseline(true);
        cfg.setBaselineBranch("not-there");

        assertThat(validator.validate(context(root, cfg))).singleElement()
                .satisfies(f -> assertThat(f.message()).contains("old commit without a type"));
    }

    @Test
    void emptyRepositoryHasNoFindings() throws Exception {
        assumeTrue(git("--version"), "git not available");
        assumeTrue(git("init", "-q"));

        assertThat(validator.validate(context(root, enabled()))).isEmpty();
    }

    private void commit(String message) throws Exception {
        assertThat(git("-c", "user.name=test", "-c", "user.email=test@example.com", "-c", "commit.gpgsign=false",
                "commit", "-q", "--allow-empty", "-m", message)).isTrue();
    }

    private boolean git(String... args) throws IOException, InterruptedException {
        List<String> cmd = new ArrayList<>();
        cmd.add("git");
        cmd.addAll(List.of(args));
        Process p = new ProcessBuilder(cmd).directory(root.toFile()).redirectErrorStream(true).start();
        p.getInputStream().readAllBytes();
        return p.waitFor(30, TimeUnit.SECONDS) && p.exitValue() == 0;
    }
}
