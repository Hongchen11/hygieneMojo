package io.github.abhinandanjoshii.hygiene.validator;

import io.github.abhinandanjoshii.hygiene.model.Finding;
import io.github.abhinandanjoshii.hygiene.model.Severity;
import org.apache.maven.project.MavenProject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static io.github.abhinandanjoshii.hygiene.TestProjects.context;
import static io.github.abhinandanjoshii.hygiene.TestProjects.project;
import static org.assertj.core.api.Assertions.assertThat;

class JavaVersionConsistencyValidatorTest {

    @TempDir
    Path root;

    private final JavaVersionConsistencyValidator validator = new JavaVersionConsistencyValidator();

    private List<Finding> run(String... keyValues) {
        MavenProject project = project(root);
        for (int i = 0; i < keyValues.length; i += 2) {
            project.getProperties().setProperty(keyValues[i], keyValues[i + 1]);
        }
        return validator.validate(context(project));
    }

    @Test
    void noVersionPropertiesIsInfo() {
        assertThat(run()).singleElement().satisfies(f -> {
            assertThat(f.severity()).isEqualTo(Severity.INFO);
            assertThat(f.ruleId()).isEqualTo("HM-BLD-001");
        });
    }

    @Test
    void matchingSourceAndTargetPass() {
        assertThat(run("maven.compiler.source", "17", "maven.compiler.target", "17")).isEmpty();
    }

    @Test
    void releaseAlonePasses() {
        assertThat(run("maven.compiler.release", "21")).isEmpty();
    }

    @Test
    void sourceTargetMismatchIsWarning() {
        assertThat(run("maven.compiler.source", "17", "maven.compiler.target", "21"))
                .singleElement()
                .satisfies(f -> {
                    assertThat(f.severity()).isEqualTo(Severity.WARNING);
                    assertThat(f.message()).contains("maven.compiler.source=17", "maven.compiler.target=21");
                });
    }

    @Test
    void releaseDisagreeingWithSourceAndTargetGivesTwoWarnings() {
        assertThat(run("maven.compiler.release", "21",
                "maven.compiler.source", "17", "maven.compiler.target", "17"))
                .hasSize(2)
                .allSatisfy(f -> assertThat(f.message()).contains("maven.compiler.release=21"));
    }

    @Test
    void javaVersionMismatchIsWarning() {
        assertThat(run("java.version", "17", "maven.compiler.source", "21", "maven.compiler.target", "21"))
                .hasSize(2)
                .allSatisfy(f -> assertThat(f.message()).contains("java.version=17"));
    }

    @Test
    void legacyOneDotEightIsNormalized() {
        assertThat(run("maven.compiler.source", "1.8", "maven.compiler.target", "8")).isEmpty();
    }

    @Test
    void findingPointsAtPom() {
        assertThat(run()).singleElement()
                .satisfies(f -> assertThat(f.location().filePath()).isEqualTo("pom.xml"));
    }
}
