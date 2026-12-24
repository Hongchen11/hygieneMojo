package io.github.abhinandanjoshii.hygiene;

import io.github.abhinandanjoshii.hygiene.model.HygieneConfiguration;
import io.github.abhinandanjoshii.hygiene.model.ValidationContext;
import org.apache.maven.model.Dependency;
import org.apache.maven.model.InputLocation;
import org.apache.maven.model.InputSource;
import org.apache.maven.project.MavenProject;

import java.io.IOException;
import java.nio.file.FileSystemException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assumptions.abort;

public final class TestProjects {

    private TestProjects() {}

    public static MavenProject project(Path root) {
        MavenProject project = new MavenProject();
        project.setGroupId("com.example");
        project.setArtifactId("demo");
        project.setVersion("1.0.0");
        project.setFile(root.resolve("pom.xml").toFile());
        project.setExecutionRoot(true);
        return project;
    }

    public static ValidationContext context(MavenProject project) {
        return context(project, new HygieneConfiguration());
    }

    public static ValidationContext context(MavenProject project, HygieneConfiguration cfg) {
        return ValidationContext.builder()
                .project(project)
                .configuration(cfg)
                .build();
    }

    public static ValidationContext context(Path root) {
        return context(project(root));
    }

    public static ValidationContext context(Path root, HygieneConfiguration cfg) {
        return context(project(root), cfg);
    }

    public static Path write(Path root, String relativePath, String content) throws IOException {
        Path file = root.resolve(relativePath);
        Files.createDirectories(file.getParent());
        Files.writeString(file, content);
        return file;
    }

    public static void link(Path link, Path target) throws IOException {
        Files.createDirectories(link.getParent());
        try {
            Files.createSymbolicLink(link, target);
        } catch (FileSystemException e) {
            if (!System.getProperty("os.name").startsWith("Windows")) throw e;
            abort("Windows allows links only for administrators and in developer mode");
        }
    }

    public static Dependency dependency(String groupId, String artifactId, String version) {
        Dependency dep = new Dependency();
        dep.setGroupId(groupId);
        dep.setArtifactId(artifactId);
        dep.setVersion(version);
        return dep;
    }

    public static Dependency dependency(String groupId, String artifactId, String version, String scope) {
        Dependency dep = dependency(groupId, artifactId, version);
        dep.setScope(scope);
        return dep;
    }

    public static InputLocation locationIn(Path pom, int line) {
        InputSource source = new InputSource();
        source.setLocation(pom.toString());
        source.setModelId("com.example:demo:1.0.0");
        return new InputLocation(line, 5, source);
    }
}
