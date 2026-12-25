package io.github.hygienelabs.hygiene.validator;

import io.github.hygienelabs.hygiene.model.FindingLocation;
import io.github.hygienelabs.hygiene.model.HygieneConfiguration;
import io.github.hygienelabs.hygiene.model.Severity;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static io.github.hygienelabs.hygiene.TestProjects.context;
import static io.github.hygienelabs.hygiene.TestProjects.write;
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
            assertThat(f.location()).isEqualTo(FindingLocation.at("src/main/java/A.java", 2));
        });
    }

    @Test
    void aboveThresholdIsWarning() throws Exception {
        write(root, "src/main/java/A.java", todos(25));

        assertThat(validator.validate(context(root, enabled()))).singleElement().satisfies(f -> {
            assertThat(f.severity()).isEqualTo(Severity.WARNING);
            assertThat(f.message())
                    .startsWith("25 TODO")
                    .contains("threshold: 20")
                    .contains("src/main/java/A.java: 25 (lines 2, 3, 4, 5, 6, ...)");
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
    void summaryNamesFilesAndLineNumbers() throws Exception {
        write(root, "src/main/java/com/acme/core/A.java", todos(3));
        write(root, "src/main/java/com/acme/web/B.java", todos(1));

        assertThat(validator.validate(context(root, enabled()))).singleElement().satisfies(f -> {
            assertThat(f.message()).contains(
                    "src/main/java/com/acme/core/A.java: 3 (lines 2, 3, 4)",
                    "src/main/java/com/acme/web/B.java: 1 (line 2)");
            assertThat(f.location()).isEqualTo(FindingLocation.at("src/main/java/com/acme/core/A.java", 2));
        });
    }

    @Test
    void summaryCapsListedFiles() throws Exception {
        for (int i = 1; i <= 7; i++) {
            write(root, "src/main/java/File" + i + ".java", todos(1));
        }

        assertThat(validator.validate(context(root, enabled()))).singleElement().satisfies(f ->
                assertThat(f.message()).contains("... and 2 more files"));
    }

    @Test
    void markersInsideOtherWordsDoNotCount() throws Exception {
        write(root, "src/main/java/A.java", "class A {\n  // DEBUG xxxl\n}\n");

        assertThat(validator.validate(context(root, enabled()))).isEmpty();
    }

    @Test
    void lowercaseWordsAreNotMarkers() throws Exception {
        write(root, "docs/notes.md", "<!-- fixed a bug in the todo list -->\n");

        assertThat(validator.validate(context(root, enabled()))).isEmpty();
    }

    @Test
    void wordsOutsideCommentsInJavaAreIgnored() throws Exception {
        write(root, "src/main/java/Task.java", String.join("\n",
                "enum Status { TODO, DONE }",
                "class Task {",
                "    Status status = Status.TODO;",
                "    String msg = \"// TODO not a comment\";",
                "    String block = \"\"\"",
                "        // FIXME inside text block",
                "        \"\"\";",
                "    /* ok */ Status other = Status.TODO;",
                "}") + "\n");

        assertThat(validator.validate(context(root, enabled()))).isEmpty();
    }

    @Test
    void javaLineAndBlockCommentsAreCounted() throws Exception {
        write(root, "src/main/java/Task.java", String.join("\n",
                "class Task {",
                "    /* TODO inline block */",
                "    /*",
                "     FIXME multiline",
                "     */",
                "    int x = 1; // HACK workaround",
                "}") + "\n");

        assertThat(validator.validate(context(root, enabled()))).singleElement().satisfies(f -> {
            assertThat(f.message())
                    .startsWith("3 TODO")
                    .contains("src/main/java/Task.java: 3 (lines 2, 4, 6)");
            assertThat(f.location()).isEqualTo(FindingLocation.at("src/main/java/Task.java", 2));
        });
    }

    @Test
    void markdownProseIsIgnoredWhileHtmlCommentsCount() throws Exception {
        write(root, "docs/faq.md", "Report a BUG with the label BUG.\n");
        assertThat(validator.validate(context(root, enabled()))).isEmpty();

        write(root, "docs/faq.md", "Report a BUG with the label BUG.\n<!-- TODO: add examples -->\n");
        assertThat(validator.validate(context(root, enabled()))).singleElement().satisfies(f -> {
            assertThat(f.message()).startsWith("1 TODO/FIXME/HACK comment found.")
                    .contains("docs/faq.md: 1 (line 2)");
            assertThat(f.location()).isEqualTo(FindingLocation.at("docs/faq.md", 2));
        });
    }

    @Test
    void xmlYamlPropertiesSqlAndGroovyOnlyCountComments() throws Exception {
        write(root, "src/main/resources/config.xml",
                "<root><status>TODO</status><!--\n  FIXME update schema\n--></root>\n");
        write(root, "src/main/resources/app.yml",
                "status: TODO\nurl: 'http://example.com#BUG'\nname: \"quoted # HACK\"\n# TODO configure\n");
        write(root, "src/main/resources/app.properties",
                "status=TODO\n! FIXME move to env\n");
        write(root, "src/main/resources/schema.sql",
                "SELECT 'TODO', 'it''s BUG' FROM t;\n-- HACK index later\n/*\n  XXX review\n*/\n");
        write(root, "src/main/groovy/Script.groovy",
                "def s = '''\n// TODO inside groovy block\n'''\n// TODO real groovy comment\n");

        assertThat(validator.validate(context(root, enabled()))).singleElement().satisfies(f -> {
            assertThat(f.message()).startsWith("6 TODO");
            assertThat(f.message()).contains(
                    "src/main/resources/schema.sql: 2 (lines 2, 4)",
                    "src/main/groovy/Script.groovy: 1 (line 4)",
                    "src/main/resources/app.properties: 1 (line 2)",
                    "src/main/resources/app.yml: 1 (line 4)",
                    "src/main/resources/config.xml: 1 (line 2)");
        });
    }

    @Test
    void yamlApostropheInPlainScalarDoesNotHideComment() throws Exception {
        write(root, "src/main/resources/app.yml", String.join("\n",
                "msg: don't stop # TODO rename",
                "era: the '90s # FIXME update",
                "say: he said \"hi # HACK clean",
                "single: 'not # TODO'",
                "double: \"not # TODO\"") + "\n");

        assertThat(validator.validate(context(root, enabled()))).singleElement().satisfies(f -> {
            assertThat(f.message())
                    .startsWith("3 TODO")
                    .contains("src/main/resources/app.yml: 3 (lines 1, 2, 3)");
            assertThat(f.location()).isEqualTo(FindingLocation.at("src/main/resources/app.yml", 1));
        });
    }

    @Test
    void yamlQuotedValuesFlowCollectionsAndListItems() throws Exception {
        write(root, "src/main/resources/app.yml", String.join("\n",
                "escaped: 'it''s # not TODO' # TODO after single quotes",
                "escapedDouble: \"say \\\" # not TODO\" # FIXME after double quotes",
                "list: ['not # TODO', \"not # FIXME\", don't] # HACK after flow list",
                "map: {\"k # TODO\":\"v # FIXME\"} # XXX after flow map",
                "- 'not # BUG'",
                "- don't wait # BUG in list item",
                "'key # TODO': value") + "\n");

        assertThat(validator.validate(context(root, enabled()))).singleElement().satisfies(f -> {
            assertThat(f.message())
                    .startsWith("5 TODO")
                    .contains("src/main/resources/app.yml: 5 (lines 1, 2, 3, 4, 6)");
            assertThat(f.location()).isEqualTo(FindingLocation.at("src/main/resources/app.yml", 1));
        });
    }
}
