package io.github.abhinandanjoshii.hygiene.model;

import org.apache.maven.project.MavenProject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static io.github.abhinandanjoshii.hygiene.TestProjects.project;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ValidationContextTest {

    @TempDir
    Path root;

    @Test
    void defaults() {
        ValidationContext ctx = ValidationContext.builder().project(project(root)).build();

        assertThat(ctx.getMaxFileSizeMb()).isEqualTo(10);
        assertThat(ctx.isExecutionRoot()).isTrue();
        assertThat(ctx.getConfiguration()).isNotNull();
    }

    @Test
    void projectRootIsPomDirectory() {
        MavenProject project = project(root);

        assertThat(ValidationContext.builder().project(project).build().getProjectRoot())
                .isEqualTo(root.toFile());
    }

    @Test
    void executionRootCanBeTurnedOff() {
        ValidationContext ctx = ValidationContext.builder().project(project(root)).executionRoot(false).build();

        assertThat(ctx.isExecutionRoot()).isFalse();
    }

    @Test
    void projectIsRequired() {
        assertThatThrownBy(() -> ValidationContext.builder().build()).isInstanceOf(NullPointerException.class);
    }

    @Test
    void maxFileSizeMustBePositive() {
        assertThatThrownBy(() -> ValidationContext.builder().maxFileSizeMb(0))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void configurationMustNotBeNull() {
        assertThatThrownBy(() -> ValidationContext.builder().configuration(null))
                .isInstanceOf(NullPointerException.class);
    }
}
