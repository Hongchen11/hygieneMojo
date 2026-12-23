package io.github.abhinandanjoshii.hygiene.validator;

import io.github.abhinandanjoshii.hygiene.model.Finding;
import io.github.abhinandanjoshii.hygiene.model.HygieneConfiguration;
import io.github.abhinandanjoshii.hygiene.model.Severity;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static io.github.abhinandanjoshii.hygiene.TestProjects.context;
import static io.github.abhinandanjoshii.hygiene.TestProjects.write;
import static org.assertj.core.api.Assertions.assertThat;

class GitignoreValidatorTest {

    static final String COMPLETE = String.join("\n",
            "target/", ".env", "*.class", "*.log", "*.iml", ".idea/",
            "*.pem", "application-local.properties");

    @TempDir
    Path root;

    private final GitignoreValidator validator = new GitignoreValidator();

    @Test
    void missingGitignoreIsWarning() {
        assertThat(validator.validate(context(root))).singleElement().satisfies(f -> {
            assertThat(f.severity()).isEqualTo(Severity.WARNING);
            assertThat(f.ruleId()).isEqualTo("HM-GOV-003");
            assertThat(f.message()).contains(".gitignore not found");
        });
    }

    @Test
    void completeGitignorePasses() throws Exception {
        write(root, ".gitignore", COMPLETE);

        assertThat(validator.validate(context(root))).isEmpty();
    }

    @Test
    void missingTargetIsWarning() throws Exception {
        write(root, ".gitignore", COMPLETE.replace("target/\n", ""));

        assertThat(validator.validate(context(root))).singleElement().satisfies(f -> {
            assertThat(f.severity()).isEqualTo(Severity.WARNING);
            assertThat(f.message()).contains("target");
            assertThat(f.location().filePath()).isEqualTo(".gitignore");
        });
    }

    @Test
    void leadingSlashAndDotSlashAreAccepted() throws Exception {
        write(root, ".gitignore", COMPLETE.replace("target/", "/target/").replace(".idea/", "./.idea"));

        assertThat(validator.validate(context(root))).isEmpty();
    }

    @Test
    void anyPatternWithTheSameEffectIsAccepted() throws Exception {
        write(root, ".gitignore", String.join("\n", "**/target/", ".env*", "*.class", "*.log*", "/*.iml",
                ".idea/*", "!.idea/codeStyles", "*.key", "application-local.*"));

        assertThat(validator.validate(context(root))).isEmpty();
    }

    @Test
    void patternThatIsTakenBackDoesNotCount() throws Exception {
        write(root, ".gitignore", COMPLETE + "\n!.env\n");

        assertThat(validator.validate(context(root))).singleElement()
                .satisfies(f -> assertThat(f.message()).contains(".env files"));
    }

    @Test
    void commentedOutPatternDoesNotCount() throws Exception {
        write(root, ".gitignore", COMPLETE.replace("*.log", "# *.log"));

        assertThat(validator.validate(context(root)))
                .singleElement()
                .satisfies(f -> assertThat(f.message()).contains("*.log"));
    }

    @Test
    void recommendedPatternsAreInfoOnly() throws Exception {
        write(root, ".gitignore", COMPLETE.replace("*.pem\n", ""));

        assertThat(validator.validate(context(root)))
                .extracting(Finding::severity)
                .containsExactly(Severity.INFO);
    }

    @Test
    void customRequiredPatternIsChecked() throws Exception {
        write(root, ".gitignore", COMPLETE);
        HygieneConfiguration cfg = new HygieneConfiguration();
        cfg.setAdditionalRequiredGitignorePatterns(List.of("*.tfstate"));

        assertThat(validator.validate(context(root, cfg))).singleElement().satisfies(f -> {
            assertThat(f.severity()).isEqualTo(Severity.WARNING);
            assertThat(f.message()).contains("*.tfstate");
        });
    }
}
