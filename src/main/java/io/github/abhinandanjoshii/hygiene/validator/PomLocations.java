package io.github.abhinandanjoshii.hygiene.validator;

import io.github.abhinandanjoshii.hygiene.model.FindingLocation;
import io.github.abhinandanjoshii.hygiene.model.ValidationContext;
import org.apache.maven.model.InputLocation;
import org.apache.maven.model.InputLocationTracker;
import org.apache.maven.model.Parent;

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Objects;

final class PomLocations {

    private PomLocations() {}

    static FindingLocation of(ValidationContext context, InputLocationTracker element, String key) {
        File root = context.getProjectRoot();
        File pom = context.getProject().getFile();
        String pomPath = pom != null ? ValidatorFileUtils.relativePath(root, pom) : "pom.xml";

        if (element == null) return FindingLocation.file(pomPath);

        InputLocation loc = element.getLocation(key);
        if (loc == null) loc = element.getLocation("");
        if (loc == null || loc.getLineNumber() < 1) return FindingLocation.file(pomPath);

        // the element can come from a parent pom, point at that file instead
        String sourcePath = pomPath;
        if (loc.getSource() != null && loc.getSource().getLocation() != null) {
            File source = new File(loc.getSource().getLocation());
            if (source.isFile()) {
                // a parent from the local repository is not in the repository, nobody can open it there.
                // the <parent> of the project's own pom is what brings it in
                if (isExternal(context, source)) return parentOf(context, pomPath);
                sourcePath = ValidatorFileUtils.relativePath(root, source);
            }
        }
        return FindingLocation.at(sourcePath, loc.getLineNumber());
    }

    private static FindingLocation parentOf(ValidationContext context, String pomPath) {
        Parent parent = PomModels.raw(context.getProject()).getParent();
        InputLocation loc = parent != null ? parent.getLocation("") : null;
        return loc != null && loc.getLineNumber() > 0
                ? FindingLocation.at(pomPath, loc.getLineNumber())
                : FindingLocation.file(pomPath);
    }

    // a pom in the local repository, also when that is inside the project (-Dmaven.repo.local=.m2),
    // or on another drive on windows, where no relative path leads to it
    static boolean isExternal(ValidationContext context, File source) {
        File localRepository = context.getLocalRepositoryDir();
        if (localRepository != null && isInside(localRepository, source)) return true;
        File root = context.getProjectRoot();
        return root != null && !Objects.equals(absolute(root).getRoot(), absolute(source).getRoot());
    }

    static boolean isInside(File dir, File file) {
        if (absolute(file).startsWith(absolute(dir))) return true;
        // /tmp can be a link, compare where both really are
        try {
            return file.toPath().toRealPath().startsWith(dir.toPath().toRealPath());
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }

    private static Path absolute(File file) {
        return file.toPath().toAbsolutePath().normalize();
    }

    static FindingLocation pom(ValidationContext context) {
        return of(context, null, null);
    }
}
