package io.github.abhinandanjoshii.hygiene.validator;

import io.github.abhinandanjoshii.hygiene.model.HygieneConfiguration;
import io.github.abhinandanjoshii.hygiene.model.Severity;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static io.github.abhinandanjoshii.hygiene.TestProjects.context;
import static io.github.abhinandanjoshii.hygiene.TestProjects.write;
import static org.assertj.core.api.Assertions.assertThat;

class TodoCommentValidatorTest {

    @TempDir
    Path root;

    private final TodoCommentValidator validator = new TodoCommentValidator();

    private static HygieneConfiguration enabled() {
        HygieneConfiguration cfg = new HygieneConfiguration();
        cfg.setCheckTodos(true);
        return cfg;
    }

    @Test
    void offByDefault() throws Exception {
        write(root, "src/main/java/A.java", "class A {} // TODO rename");

        assertThat(validator.validate(context(root))).isEmpty();
        assertThat(validator.validate(context(root, enabled()))).hasSize(1);
    }

    private static String todos(int n) {
        StringBuilder sb = new StringBuilder("class A {\n");
        for (int i = 0; i < n; i++) sb.append("  // TODO item ").append(i).append('\n');
        return sb.append("}\n").toString();
    }

    @Test
    void noTodosNoFindings() throws Exception {
        write(root, "src/main/java/A.java", "class A {}");

        assertThat(validator.validate(context(root, enabled()))).isEmpty();
    }

    @Test
    void belowThresholdIsInfo() throws Exception {
        write(root, "src/main/java/A.java", todos(5));

        assertThat(validator.validate(context(root, enabled()))).singleElement().satisfies(f -> {
            assertThat(f.severity()).isEqualTo(Severity.INFO);
            assertThat(f.ruleId()).isEqualTo("HM-SRC-003");
            assertThat(f.message()).startsWith("5 TODO");
        });
    }

    @Test
    void aboveThresholdIsWarning() throws Exception {
        write(root, "src/main/java/A.java", todos(25));

        assertThat(validator.validate(context(root, enabled()))).singleElement().satisfies(f -> {
            assertThat(f.severity()).isEqualTo(Severity.WARNING);
            assertThat(f.message()).startsWith("25 TODO").contains("threshold: 20");
        });
    }

    @Test
    void customThreshold() throws Exception {
        write(root, "src/main/java/A.java", todos(3));
        HygieneConfiguration cfg = enabled();
        cfg.setTodoThreshold(2);

        assertThat(validator.validate(context(root, cfg))).singleElement()
                .satisfies(f -> assertThat(f.severity()).isEqualTo(Severity.WARNING));
    }

    @Test
    void testSourcesAreSkipped() throws Exception {
        write(root, "src/test/java/ATest.java", todos(30));

        assertThat(validator.validate(context(root, enabled()))).isEmpty();
    }

    @Test
    void summaryGroupsByPackage() throws Exception {
        write(root, "src/main/java/com/acme/core/A.java", todos(3));
        write(root, "src/main/java/com/acme/web/B.java", todos(1));

        assertThat(validator.validate(context(root, enabled()))).singleElement().satisfies(f ->
                assertThat(f.message()).contains("com/acme/core: 3", "com/acme/web: 1"));
    }

    @Test
    void markersInsideOtherWordsDoNotCount() throws Exception {
        write(root, "src/main/java/A.java", "class A {\n  boolean debug = true;\n  String xxxl = \"size\";\n}");

        assertThat(validator.validate(context(root, enabled()))).isEmpty();
    }

    @Test
    void lowercaseWordsAreNotMarkers() throws Exception {
        write(root, "docs/notes.md", "fixed a bug in the todo list\n");

        assertThat(validator.validate(context(root, enabled()))).isEmpty();
    }
}
