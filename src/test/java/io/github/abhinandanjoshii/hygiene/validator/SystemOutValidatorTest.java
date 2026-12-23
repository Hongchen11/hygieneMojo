package io.github.abhinandanjoshii.hygiene.validator;

import io.github.abhinandanjoshii.hygiene.model.FindingLocation;
import io.github.abhinandanjoshii.hygiene.model.HygieneConfiguration;
import io.github.abhinandanjoshii.hygiene.model.Severity;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static io.github.abhinandanjoshii.hygiene.TestProjects.context;
import static io.github.abhinandanjoshii.hygiene.TestProjects.write;
import static org.assertj.core.api.Assertions.assertThat;

class SystemOutValidatorTest {

    @TempDir
    Path root;

    private final SystemOutValidator validator = new SystemOutValidator();

    private static HygieneConfiguration enabled() {
        HygieneConfiguration cfg = new HygieneConfiguration();
        cfg.setCheckSystemOut(true);
        return cfg;
    }

    @Test
    void offByDefault() throws Exception {
        write(root, "src/main/java/A.java", "class A { void f() { System.out.println(1); } }");

        assertThat(validator.validate(context(root))).isEmpty();
        assertThat(validator.validate(context(root, enabled()))).hasSize(1);
    }

    @Test
    void cleanSourcePasses() throws Exception {
        write(root, "src/main/java/A.java", "class A { void f() { log.info(\"hi\"); } }");

        assertThat(validator.validate(context(root, enabled()))).isEmpty();
    }

    @Test
    void printStackTraceIsReported() throws Exception {
        write(root, "src/main/java/A.java", "class A { void f(Exception e) {\n e.printStackTrace();\n} }");

        assertThat(validator.validate(context(root, enabled()))).hasSize(1);
    }

    @Test
    void commentedCallsAreSkipped() throws Exception {
        write(root, "src/main/java/A.java", "class A {\n  // System.out.println(\"x\");\n  /* System.err.println(1); */\n}");

        assertThat(validator.validate(context(root, enabled()))).isEmpty();
    }

    @Test
    void testSourcesAreSkipped() throws Exception {
        write(root, "src/test/java/ATest.java", "class ATest { void f() { System.out.println(1); } }");

        assertThat(validator.validate(context(root, enabled()))).isEmpty();
    }

    @Test
    void printlnIsReportedOnce() throws Exception {
        write(root, "src/main/java/A.java", "class A {\n  void f() {\n    System.out.println(\"hi\");\n  }\n}");

        assertThat(validator.validate(context(root, enabled()))).singleElement().satisfies(f -> {
            assertThat(f.severity()).isEqualTo(Severity.WARNING);
            assertThat(f.ruleId()).isEqualTo("HM-SRC-002");
            assertThat(f.location()).isEqualTo(FindingLocation.at("src/main/java/A.java", 3));
        });
    }

    @Test
    void namesInsideStringLiteralsAreNotCalls() throws Exception {
        write(root, "src/main/java/A.java",
                "class A {\n  String[] p = {\"System.out.print\", \".printStackTrace(\"};\n}");

        assertThat(validator.validate(context(root, enabled()))).isEmpty();
    }

    @Test
    void messageNamesTheCall() throws Exception {
        write(root, "src/main/java/A.java", "class A { void f() {\n System.err.printf(\"%d\", 1);\n} }");

        assertThat(validator.validate(context(root, enabled()))).singleElement()
                .satisfies(f -> assertThat(f.message()).contains("'System.err.printf('"));
    }
}
