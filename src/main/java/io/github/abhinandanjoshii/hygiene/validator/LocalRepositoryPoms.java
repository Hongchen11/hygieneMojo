package io.github.abhinandanjoshii.hygiene.validator;

import org.apache.maven.model.License;
import org.apache.maven.model.Model;
import org.apache.maven.model.Parent;
import org.apache.maven.model.io.xpp3.MavenXpp3Reader;

import java.io.File;
import java.io.InputStream;
import java.nio.file.Files;
import java.util.List;
import java.util.Optional;

final class LocalRepositoryPoms {

    private static final int MAX_PARENTS = 20;

    private final File repository;

    LocalRepositoryPoms(File repository) {
        this.repository = repository;
    }

    // empty optional means a pom needed for the answer is missing, an empty list means none is declared
    Optional<List<License>> licenses(String groupId, String artifactId, String version) {
        String g = groupId;
        String a = artifactId;
        String v = version;
        for (int i = 0; i < MAX_PARENTS; i++) {
            Model model = read(g, a, v);
            if (model == null) return Optional.empty();
            if (!model.getLicenses().isEmpty()) return Optional.of(model.getLicenses());

            // most libraries declare the license only in a parent pom
            Parent parent = model.getParent();
            if (parent == null) return Optional.of(List.of());
            g = parent.getGroupId();
            a = parent.getArtifactId();
            v = parent.getVersion();
        }
        return Optional.empty();
    }

    private Model read(String groupId, String artifactId, String version) {
        if (repository == null || groupId == null || artifactId == null || version == null) return null;
        File pom = new File(repository, groupId.replace('.', '/') + "/" + artifactId + "/" + version
                + "/" + artifactId + "-" + version + ".pom");
        if (!pom.isFile()) return null;
        try (InputStream in = Files.newInputStream(pom.toPath())) {
            // lenient, old poms on central are not always valid
            return new MavenXpp3Reader().read(in, false);
        } catch (Exception e) {
            return null;
        }
    }
}
