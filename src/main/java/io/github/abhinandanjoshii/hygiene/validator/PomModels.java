package io.github.abhinandanjoshii.hygiene.validator;

import org.apache.maven.model.Model;
import org.apache.maven.project.MavenProject;

final class PomModels {

    private PomModels() {}

    // the effective model already collapses duplicates and fills in plugin versions,
    // so checks about what the user actually wrote need the raw pom
    static Model raw(MavenProject project) {
        Model original = project.getOriginalModel();
        return original != null ? original : project.getModel();
    }
}
