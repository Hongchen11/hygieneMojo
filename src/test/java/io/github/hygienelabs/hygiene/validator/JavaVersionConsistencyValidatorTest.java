package io.github.hygienelabs.hygiene.validator;

import io.github.hygienelabs.hygiene.model.Finding;
import io.github.hygienelabs.hygiene.model.Severity;
import org.apache.maven.model.Plugin;
import org.apache.maven.model.PluginExecution;
import org.apache.maven.project.MavenProject;
import org.codehaus.plexus.util.xml.Xpp3Dom;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static io.github.hygienelabs.hygiene.TestProjects.context;
import static io.github.hygienelabs.hygiene.TestProjects.project;
import static org.assertj.core.api.Assertions.assertThat;

class JavaVersionConsistencyValidatorTest {

    @TempDir
    Path root;

    private final JavaVersionConsistencyValidator validator = new JavaVersionConsistencyValidator();

    private List<Finding> run(String... keyValues) {
        return runWithPlugin(null, keyValues);
    }

    private List<Finding> runWithPlugin(Plugin plugin, String... keyValues) {
        MavenProject project = project(root);
        if (plugin != null) {
            project.getBuild().addPlugin(plugin);
        }
        for (int i = 0; i < keyValues.length; i += 2) {
            project.getProperties().setProperty(keyValues[i], keyValues[i + 1]);
        }
        return validator.validate(context(project));
    }

    private static Xpp3Dom configuration(String... keyValues) {
        Xpp3Dom config = new Xpp3Dom("configuration");
        for (int i = 0; i < keyValues.length; i += 2) {
            Xpp3Dom child = new Xpp3Dom(keyValues[i]);
            child.setValue(keyValues[i + 1]);
            config.addChild(child);
        }
        return config;
    }

    private static Plugin compilerPlugin(String... keyValues) {
        Plugin plugin = new Plugin();
        plugin.setArtifactId("maven-compiler-plugin");
        plugin.setConfiguration(configuration(keyValues));
        return plugin;
    }

    @Test
    void compilerPluginReleaseAlonePasses() {
        assertThat(runWithPlugin(compilerPlugin("release", "17"))).isEmpty();
    }

    @Test
    void compilerPluginSourceAndTargetNormalizeLegacyVersions() {
        assertThat(runWithPlugin(compilerPlugin("source", " 1.8 ", "target", "8"))).isEmpty();
    }

    @Test
    void compilerPluginSourceTargetMismatchIsWarning() {
        assertThat(runWithPlugin(compilerPlugin("source", "17", "target", "21")))
                .singleElement().satisfies(f -> {
                    assertThat(f.severity()).isEqualTo(Severity.WARNING);
                    assertThat(f.ruleId()).isEqualTo("HM-BLD-001");
                    assertThat(f.message()).contains("maven-compiler-plugin.source=17", "maven-compiler-plugin.target=21");
                    assertThat(f.location().filePath()).isEqualTo("pom.xml");
                });
    }

    @Test
    void compilerPluginReleaseOverridesReleaseProperty() {
        assertThat(runWithPlugin(compilerPlugin("release", "21"),
                "maven.compiler.release", "17", "maven.compiler.source", "17", "maven.compiler.target", "17"))
                .hasSize(2)
                .allSatisfy(f -> assertThat(f.message()).contains("maven-compiler-plugin.release=21"));
    }

    @Test
    void compilerPluginOverridesSourceAndTargetIndependently() {
        assertThat(runWithPlugin(compilerPlugin("source", "21"),
                "maven.compiler.source", "17", "maven.compiler.target", "21")).isEmpty();
        assertThat(runWithPlugin(compilerPlugin("target", "21"),
                "maven.compiler.source", "21", "maven.compiler.target", "17")).isEmpty();
    }

    @Test
    void compilerPluginOverrideMustNotReportTheIgnoredProperty() {
        assertThat(runWithPlugin(compilerPlugin("release", "21"),
                "maven.compiler.release", "17", "maven.compiler.source", "21", "maven.compiler.target", "21"))
                .isEmpty();
    }

    @Test
    void blankCompilerPluginVersionFallsBackToProperty() {
        assertThat(runWithPlugin(compilerPlugin("source", " ", "target", "21"),
                "maven.compiler.source", "17")).singleElement().satisfies(f ->
                assertThat(f.message()).contains("maven.compiler.source=17", "maven-compiler-plugin.target=21"));
    }

    @Test
    void ignoresExecutionSpecificCompilerVersions() {
        Plugin plugin = compilerPlugin("release", "17");
        PluginExecution execution = new PluginExecution();
        execution.setId("module-info");
        execution.setConfiguration(configuration("release", "21", "source", "21", "target", "21"));
        plugin.addExecution(execution);
        assertThat(runWithPlugin(plugin, "maven.compiler.source", "17", "maven.compiler.target", "17"))
                .isEmpty();

        plugin.setConfiguration(null);
        assertThat(runWithPlugin(plugin)).singleElement().satisfies(f ->
                assertThat(f.severity()).isEqualTo(Severity.INFO));
    }

    @Test
    void ignoresOtherCompilerPluginGroups() {
        Plugin other = compilerPlugin("release", "17");
        other.setGroupId("com.example");
        assertThat(runWithPlugin(other)).singleElement().satisfies(f ->
                assertThat(f.severity()).isEqualTo(Severity.INFO));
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
