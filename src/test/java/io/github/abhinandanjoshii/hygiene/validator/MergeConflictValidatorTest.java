package io.github.abhinandanjoshii.hygiene.validator;

import io.github.abhinandanjoshii.hygiene.model.Finding;
import io.github.abhinandanjoshii.hygiene.model.FindingLocation;
import io.github.abhinandanjoshii.hygiene.model.Severity;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static io.github.abhinandanjoshii.hygiene.TestProjects.context;
import static io.github.abhinandanjoshii.hygiene.TestProjects.write;
import static org.assertj.core.api.Assertions.assertThat;

class MergeConflictValidatorTest {

    // built at runtime so this file never contains literal markers
    static final String OURS = "<".repeat(7);
    static final String SEP = "=".repeat(7);
    static final String THEIRS = ">".repeat(7);

    static String conflict() {
        return String.join("\n",
                "class A {",
                OURS + " HEAD",
                "  int x = 1;",
                SEP,
                "  int x = 2;",
                THEIRS + " feature",
                "}");
    }

    @TempDir
    Path root;

    private final MergeConflictValidator validator = new MergeConflictValidator();

    @Test
    void cleanFilePasses() throws Exception {
        write(root, "src/main/java/A.java", "class A {}");

        assertThat(validator.validate(context(root))).isEmpty();
    }

    @Test
    void conflictBlockReportsEachMarkerLine() throws Exception {
        write(root, "src/main/java/A.java", conflict());

        List<Finding> findings = validator.validate(context(root));

        assertThat(findings).hasSize(3).allSatisfy(f -> {
            assertThat(f.severity()).isEqualTo(Severity.ERROR);
            assertThat(f.ruleId()).isEqualTo("HM-SRC-001");
        });
        assertThat(findings).extracting(Finding::location).containsExactly(
                FindingLocation.at("src/main/java/A.java", 2),
                FindingLocation.at("src/main/java/A.java", 4),
                FindingLocation.at("src/main/java/A.java", 6));
    }

    @Test
    void xmlAndMarkdownAreScanned() throws Exception {
        write(root, "pom.xml", conflict());
        write(root, "docs/notes.md", conflict());

        assertThat(validator.validate(context(root))).hasSize(6);
    }

    @Test
    void binaryExtensionsAreNotScanned() throws Exception {
        write(root, "img/logo.png", conflict());

        assertThat(validator.validate(context(root))).isEmpty();
    }

    @Test
    void targetDirectoryIsSkipped() throws Exception {
        write(root, "target/generated/A.java", conflict());

        assertThat(validator.validate(context(root))).isEmpty();
    }
}
