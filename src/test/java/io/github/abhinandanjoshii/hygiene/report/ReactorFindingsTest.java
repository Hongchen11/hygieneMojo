package io.github.abhinandanjoshii.hygiene.report;

import io.github.abhinandanjoshii.hygiene.TestProjects;
import io.github.abhinandanjoshii.hygiene.model.Finding;
import io.github.abhinandanjoshii.hygiene.model.FindingLocation;
import io.github.abhinandanjoshii.hygiene.model.Severity;
import org.apache.maven.project.MavenProject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ReactorFindingsTest {

    @TempDir
    Path root;

    private List<Finding> add(MavenProject project, int index, String module, Finding... findings) {
        return ReactorFindings.add(project, index, List.of(findings), root.resolve(module).toFile(), root.toFile());
    }

    private static Finding finding(String message, FindingLocation location) {
        return new Finding(Severity.ERROR, "V", message, null, location);
    }

    @Test
    void collectsModulesInOrderWithPathsFromTheRoot() {
        MavenProject project = TestProjects.project(root);

        add(project, 2, "b", finding("second", null));
        assertThat(add(project, 1, "a", finding("first", FindingLocation.at("src/A.java", 3)))).containsExactly(
                finding("first", FindingLocation.at("a/src/A.java", 3)),
                finding("second", FindingLocation.file("b/pom.xml")));
    }

    @Test
    void whatAParentPomPassesOnIsReportedOnce() {
        MavenProject project = TestProjects.project(root);

        add(project, 1, "a", finding("inherited", FindingLocation.at("../pom.xml", 5)));
        assertThat(add(project, 2, "b", finding("inherited", FindingLocation.at("../pom.xml", 5))))
                .containsExactly(finding("inherited", FindingLocation.at("pom.xml", 5)));
    }

    @Test
    void laterExecutionInTheSameModuleReplacesTheFirst() {
        MavenProject project = TestProjects.project(root);

        add(project, 0, ".", finding("validate", null));
        assertThat(add(project, 0, ".", finding("verify", null))).extracting(Finding::message).containsExactly("verify");
    }
}
