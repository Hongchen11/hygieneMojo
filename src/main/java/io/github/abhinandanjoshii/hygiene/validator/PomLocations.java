package io.github.abhinandanjoshii.hygiene.validator;

import io.github.abhinandanjoshii.hygiene.model.FindingLocation;
import io.github.abhinandanjoshii.hygiene.model.ValidationContext;
import org.apache.maven.model.InputLocation;
import org.apache.maven.model.InputLocationTracker;

import java.io.File;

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
            if (source.isFile()) sourcePath = ValidatorFileUtils.relativePath(root, source);
        }
        return FindingLocation.at(sourcePath, loc.getLineNumber());
    }

    static FindingLocation pom(ValidationContext context) {
        return of(context, null, null);
    }
}
