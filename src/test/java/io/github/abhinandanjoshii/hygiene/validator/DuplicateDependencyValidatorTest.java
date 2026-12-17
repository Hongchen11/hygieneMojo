package io.github.abhinandanjoshii.hygiene.validator;

import io.github.abhinandanjoshii.hygiene.model.Finding;
import io.github.abhinandanjoshii.hygiene.model.FindingLocation;
import io.github.abhinandanjoshii.hygiene.model.Severity;
import org.apache.maven.model.Dependency;
import org.apache.maven.model.DependencyManagement;
import org.apache.maven.model.Model;
import org.apache.maven.project.MavenProject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static io.github.abhinandanjoshii.hygiene.TestProjects.context;
import static io.github.abhinandanjoshii.hygiene.TestProjects.dependency;
import static io.github.abhinandanjoshii.hygiene.TestProjects.locationIn;
import static io.github.abhinandanjoshii.hygiene.TestProjects.project;
import static org.assertj.core.api.Assertions.assertThat;

class DuplicateDependencyValidatorTest {

    @TempDir
    Path root;

    private final DuplicateDependencyValidator validator = new DuplicateDependencyValidator();

    private List<Finding> run(Dependency... deps) {
        MavenProject project = project(root);
        Model raw = new Model();
        for (Dependency d : deps) raw.addDependency(d);
        project.setOriginalModel(raw);
        return validator.validate(context(project));
    }

    private static Dependency classified(String classifier) {
        Dependency d = dependency("io.netty", "netty-transport-native-epoll", "4.1.100.Final");
        d.setClassifier(classifier);
        return d;
    }

    @Test
    void emptyDependencyListPasses() {
        assertThat(run()).isEmpty();
    }

    @Test
    void distinctDependenciesPass() {
        assertThat(run(
                dependency("org.slf4j", "slf4j-api", "2.0.16"),
                dependency("org.slf4j", "slf4j-simple", "2.0.16")
        )).isEmpty();
    }

    @Test
    void sameVersionTwiceIsWarning() {
        assertThat(run(
                dependency("org.slf4j", "slf4j-api", "2.0.16"),
                dependency("org.slf4j", "slf4j-api", "2.0.16")
        )).singleElement().satisfies(f -> {
            assertThat(f.severity()).isEqualTo(Severity.WARNING);
            assertThat(f.ruleId()).isEqualTo("HM-DEP-004");
            assertThat(f.message()).contains("org.slf4j:slf4j-api:jar", "2 times");
        });
    }

    @Test
    void differentVersionsAreListed() {
        assertThat(run(
                dependency("org.slf4j", "slf4j-api", "2.0.1"),
                dependency("org.slf4j", "slf4j-api", "2.0.9")
        )).singleElement().satisfies(f -> assertThat(f.message()).contains("[2.0.1, 2.0.9]"));
    }

    @Test
    void differentClassifiersAreNotDuplicates() {
        assertThat(run(classified("linux-x86_64"), classified("linux-aarch_64"))).isEmpty();
    }

    @Test
    void explicitJarTypeMatchesDefaultType() {
        Dependency typed = dependency("org.slf4j", "slf4j-api", "2.0.16");
        typed.setType("jar");

        assertThat(run(dependency("org.slf4j", "slf4j-api", "2.0.16"), typed)).hasSize(1);
    }

    @Test
    void threeCopiesGiveOneFinding() {
        assertThat(run(
                dependency("com.example", "lib", "1"),
                dependency("com.example", "lib", "2"),
                dependency("com.example", "lib", null)
        )).singleElement().satisfies(f -> assertThat(f.message()).contains("3 times", "(managed)"));
    }

    @Test
    void duplicateInDependencyManagementIsReported() {
        MavenProject project = project(root);
        Model raw = new Model();
        DependencyManagement dm = new DependencyManagement();
        dm.addDependency(dependency("com.example", "bom-entry", "1"));
        dm.addDependency(dependency("com.example", "bom-entry", "2"));
        raw.setDependencyManagement(dm);
        project.setOriginalModel(raw);

        assertThat(validator.validate(context(project))).singleElement()
                .satisfies(f -> assertThat(f.message()).contains("<dependencyManagement>"));
    }

    @Test
    void pointsAtSecondDeclaration() {
        Dependency second = dependency("com.example", "lib", "2");
        second.setLocation("", locationIn(root.resolve("pom.xml"), 41));

        assertThat(run(dependency("com.example", "lib", "1"), second)).singleElement()
                .satisfies(f -> assertThat(f.location()).isEqualTo(FindingLocation.at("pom.xml", 41)));
    }

    @Test
    void readsRawModelNotEffectiveModel() {
        MavenProject project = project(root);
        project.getModel().addDependency(dependency("com.example", "lib", "2"));
        Model raw = new Model();
        raw.addDependency(dependency("com.example", "lib", "1"));
        raw.addDependency(dependency("com.example", "lib", "2"));
        project.setOriginalModel(raw);

        assertThat(validator.validate(context(project))).hasSize(1);
    }
}
