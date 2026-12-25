package io.github.hygienelabs.hygiene;

import org.apache.maven.project.MavenProject;

import java.lang.reflect.Field;
import java.nio.file.Path;
import java.util.ArrayList;

final class TestMojo {

    private TestMojo() {}

    // mirrors the @Parameter defaults maven would inject
    static HygieneMojo create(MavenProject project, Path root) throws Exception {
        HygieneMojo mojo = new HygieneMojo();
        set(mojo, "project", project);
        set(mojo, "buildDirectory", root.resolve("target").toFile());
        set(mojo, "maxFileSizeMb", 10);
        set(mojo, "failOnError", true);
        set(mojo, "generateReport", true);
        set(mojo, "generateSarif", true);
        set(mojo, "todoThreshold", 20);
        set(mojo, "commitCheckCount", 20);
        set(mojo, "entropyDetection", true);
        set(mojo, "entropyThreshold", 4.5);
        set(mojo, "osvApiUrl", "https://api.osv.dev");
        set(mojo, "osvTimeoutSeconds", 30);
        set(mojo, "baselineBranch", "main");
        set(mojo, "waiverFile", "hygiene-waivers.json");
        set(mojo, "migrationPath", "db/migration");
        for (String list : new String[]{"additionalScannedExtensions", "additionalSensitiveFilenames",
                "additionalSensitiveExtensions", "readmeCandidates", "licenseCandidates",
                "additionalSkipDirectories", "additionalRequiredGitignorePatterns", "allowedCommitTypes",
                "allowedLicenses", "deniedLicenses", "disabledRules"}) {
            set(mojo, list, new ArrayList<String>());
        }
        return mojo;
    }

    static void set(HygieneMojo mojo, String name, Object value) throws Exception {
        Field f = HygieneMojo.class.getDeclaredField(name);
        f.setAccessible(true);
        f.set(mojo, value);
    }
}
