package io.github.abhinandanjoshii.hygiene.validator;

import io.github.abhinandanjoshii.hygiene.model.Finding;
import io.github.abhinandanjoshii.hygiene.model.HygieneConfiguration;
import io.github.abhinandanjoshii.hygiene.model.Severity;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static io.github.abhinandanjoshii.hygiene.TestProjects.context;
import static io.github.abhinandanjoshii.hygiene.TestProjects.write;
import static org.assertj.core.api.Assertions.assertThat;

class FileExistenceValidatorTest {

    @TempDir
    Path root;

    private final FileExistenceValidator validator = new FileExistenceValidator();

    @Test
    void noFindingsWhenReadmeAndLicensePresent() throws Exception {
        write(root, "README.md", "# demo");
        write(root, "LICENSE", "MIT");

        assertThat(validator.validate(context(root))).isEmpty();
    }

    @Test
    void missingReadmeIsWarning() throws Exception {
        write(root, "LICENSE", "MIT");

        List<Finding> findings = validator.validate(context(root));

        assertThat(findings).singleElement().satisfies(f -> {
            assertThat(f.severity()).isEqualTo(Severity.WARNING);
            assertThat(f.ruleId()).isEqualTo("HM-GOV-001");
            assertThat(f.validatorName()).isEqualTo("FileExistenceValidator");
            assertThat(f.message()).startsWith("README not found");
        });
    }

    @Test
    void missingLicenseIsWarning() throws Exception {
        write(root, "README.md", "# demo");

        assertThat(validator.validate(context(root)))
                .singleElement()
                .satisfies(f -> {
                    assertThat(f.ruleId()).isEqualTo("HM-GOV-002");
                    assertThat(f.message()).startsWith("LICENSE not found");
                });
    }

    @Test
    void bothMissingGivesTwoFindings() {
        assertThat(validator.validate(context(root)))
                .extracting(Finding::ruleId)
                .containsExactly("HM-GOV-001", "HM-GOV-002");
    }

    @Test
    void alternativeDefaultNamesAreAccepted() throws Exception {
        write(root, "README.rst", "demo");
        write(root, "COPYING", "GPL");

        assertThat(validator.validate(context(root))).isEmpty();
    }

    @Test
    void readmeAdocIsAccepted() throws Exception {
        write(root, "README.adoc", "= demo");
        write(root, "LICENSE", "MIT");

        assertThat(validator.validate(context(root))).isEmpty();
    }

    @Test
    void customCandidatesReplaceDefaults() throws Exception {
        write(root, "README.md", "# demo");
        write(root, "LICENSE", "MIT");
        HygieneConfiguration cfg = new HygieneConfiguration();
        cfg.setReadmeCandidates(List.of("DOCS.adoc"));

        assertThat(validator.validate(context(root, cfg)))
                .singleElement()
                .satisfies(f -> assertThat(f.message()).contains("DOCS.adoc"));
    }

    @Test
    void customCandidateSatisfiesCheck() throws Exception {
        write(root, "DOCS.adoc", "= demo");
        write(root, "LICENSE", "MIT");
        HygieneConfiguration cfg = new HygieneConfiguration();
        cfg.setReadmeCandidates(List.of("DOCS.adoc"));

        assertThat(validator.validate(context(root, cfg))).isEmpty();
    }

    @Test
    void directoryWithReadmeNameDoesNotCount() throws Exception {
        Files.createDirectories(root.resolve("README.md"));
        write(root, "LICENSE", "MIT");

        assertThat(validator.validate(context(root))).hasSize(1);
    }
}
