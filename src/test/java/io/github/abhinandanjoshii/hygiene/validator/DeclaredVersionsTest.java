package io.github.abhinandanjoshii.hygiene.validator;

import io.github.abhinandanjoshii.hygiene.model.Finding;
import io.github.abhinandanjoshii.hygiene.model.FindingLocation;
import io.github.abhinandanjoshii.hygiene.model.Severity;
import org.apache.maven.model.Dependency;
import org.apache.maven.model.DependencyManagement;
import org.apache.maven.model.Extension;
import org.apache.maven.model.Model;
import org.apache.maven.model.Parent;
import org.apache.maven.model.Plugin;
import org.apache.maven.project.MavenProject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static io.github.abhinandanjoshii.hygiene.TestProjects.context;
import static io.github.abhinandanjoshii.hygiene.TestProjects.dependency;
import static io.github.abhinandanjoshii.hygiene.TestProjects.locationIn;
import static io.github.abhinandanjoshii.hygiene.TestProjects.project;
import static org.assertj.core.api.Assertions.assertThat;

class DeclaredVersionsTest {

    @TempDir
    Path root;

    private MavenProject project;
    private Model raw;

    @BeforeEach
    void setUp() {
        project = project(root);
        raw = new Model();
        project.setOriginalModel(raw);
    }

    private List<Finding> snapshots() {
        return new SnapshotDependencyValidator().validate(context(project));
    }

    private List<Finding> floating() {
        return new DependencyVersionPinningValidator().validate(context(project));
    }

    private void parent(String version) {
        Parent parent = new Parent();
        parent.setGroupId("org.acme");
        parent.setArtifactId("corp-parent");
        parent.setVersion(version);
        parent.setLocation("version", locationIn(root.resolve("pom.xml"), 7));
        raw.setParent(parent);
    }

    private void plugin(String version) {
        Plugin plugin = new Plugin();
        plugin.setGroupId("org.acme");
        plugin.setArtifactId("acme-maven-plugin");
        plugin.setVersion(version);
        project.getBuild().addPlugin(plugin);
    }

    private void manage(Dependency dep) {
        if (raw.getDependencyManagement() == null) raw.setDependencyManagement(new DependencyManagement());
        raw.getDependencyManagement().addDependency(dep);
    }

    @Test
    void snapshotParentFromARepositoryIsError() {
        parent("5-SNAPSHOT");

        assertThat(snapshots()).singleElement().satisfies(f -> {
            assertThat(f.severity()).isEqualTo(Severity.ERROR);
            assertThat(f.ruleId()).isEqualTo("HM-DEP-001");
            assertThat(f.message()).contains("SNAPSHOT parent", "org.acme:corp-parent:5-SNAPSHOT");
            assertThat(f.location()).isEqualTo(FindingLocation.at("pom.xml", 7));
        });
    }

    @Test
    void snapshotParentInTheSameCheckoutPasses() {
        parent("5-SNAPSHOT");
        project.setParentFile(root.resolve("../pom.xml").toFile());

        assertThat(snapshots()).isEmpty();
    }

    @Test
    void pluginsAndExtensionsAreChecked() {
        plugin("1-SNAPSHOT");
        plugin("RELEASE");
        plugin("1.0");
        plugin(null);
        Extension extension = new Extension();
        extension.setGroupId("org.acme");
        extension.setArtifactId("wagon");
        extension.setVersion("2-SNAPSHOT");
        project.getBuild().addExtension(extension);

        assertThat(snapshots()).extracting(Finding::message).satisfiesExactly(
                m -> assertThat(m).contains("SNAPSHOT plugin", "acme-maven-plugin"),
                m -> assertThat(m).contains("SNAPSHOT build extension", "wagon"));
        assertThat(floating()).singleElement()
                .satisfies(f -> assertThat(f.message()).contains("Version RELEASE detected in plugin"));
    }

    @Test
    void importedBomIsErrorAndAnUnusedManagedVersionIsWarning() {
        project.getProperties().setProperty("bom.version", "3-SNAPSHOT");
        manage(dependency("org.acme", "bom", "${bom.version}", "import"));
        manage(dependency("org.acme", "unused", "4-SNAPSHOT"));
        manage(dependency("org.acme", "unused-range", "[1,2)"));

        assertThat(snapshots()).extracting(Finding::severity).containsExactly(Severity.ERROR, Severity.WARNING);
        assertThat(snapshots().get(0).message()).contains("imported BOM", "org.acme:bom:3-SNAPSHOT");
        assertThat(floating()).singleElement()
                .satisfies(f -> assertThat(f.severity()).isEqualTo(Severity.WARNING));
    }

    @Test
    void managedVersionThatIsUsedIsReportedOnce() {
        manage(dependency("org.acme", "lib", "4-SNAPSHOT"));
        project.getModel().addDependency(dependency("org.acme", "lib", "4-SNAPSHOT"));

        assertThat(snapshots()).singleElement()
                .satisfies(f -> assertThat(f.message()).contains("SNAPSHOT dependency"));
    }

    @Test
    void managedModulesOfTheSameBuildPass() {
        project.setVersion("2-SNAPSHOT");
        manage(dependency("${project.groupId}", "core", "${project.version}"));

        assertThat(snapshots()).isEmpty();
    }

    @Test
    void latestIsNotPinned() {
        project.getModel().addDependency(dependency("org.acme", "lib", "LATEST"));

        assertThat(floating()).singleElement().satisfies(f -> {
            assertThat(f.severity()).isEqualTo(Severity.ERROR);
            assertThat(f.message()).contains("Version LATEST detected: org.acme:lib");
        });
    }

    @Test
    void unknownAndCircularPropertiesAreLeftAlone() {
        project.getProperties().setProperty("a", "${b}");
        project.getProperties().setProperty("b", "${a}");

        assertThat(PomModels.interpolate(project, "${nope}-$1")).isEqualTo("${nope}-$1");
        assertThat(PomModels.interpolate(project, "${a}")).startsWith("${");
        assertThat(PomModels.interpolate(project, null)).isNull();
    }
}
