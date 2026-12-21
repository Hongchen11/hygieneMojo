package io.github.abhinandanjoshii.hygiene;

import io.github.abhinandanjoshii.hygiene.model.Finding;
import io.github.abhinandanjoshii.hygiene.model.ValidationContext;
import io.github.abhinandanjoshii.hygiene.validator.ValidationScope;
import org.apache.maven.plugin.MojoFailureException;
import org.apache.maven.project.MavenProject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static io.github.abhinandanjoshii.hygiene.TestProjects.dependency;
import static io.github.abhinandanjoshii.hygiene.TestProjects.project;
import static io.github.abhinandanjoshii.hygiene.TestProjects.write;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class HygieneMojoTest {

    static final String GITIGNORE = String.join("\n",
            "target/", ".env", "*.class", "*.log", "*.iml", ".idea/", "*.pem", "application-local.properties");

    @TempDir
    Path root;

    private HygieneMojo mojo;
    private MavenProject project;

    @BeforeEach
    void setUp() throws Exception {
        project = project(root);
        project.getProperties().setProperty("maven.compiler.release", "17");
        mojo = new HygieneMojo();
        // mirror the @Parameter defaults maven would inject
        set("project", project);
        set("buildDirectory", root.resolve("target").toFile());
        set("maxFileSizeMb", 10);
        set("failOnError", true);
        set("generateReport", true);
        set("generateSarif", true);
        set("todoThreshold", 20);
        set("commitCheckCount", 20);
        set("entropyDetection", true);
        set("entropyThreshold", 4.5);
        set("osvApiUrl", "https://api.osv.dev");
        set("osvTimeoutSeconds", 30);
        set("baselineBranch", "main");
        for (String list : new String[]{"additionalScannedExtensions", "additionalSensitiveFilenames",
                "additionalSensitiveExtensions", "readmeCandidates", "licenseCandidates",
                "additionalSkipDirectories", "additionalRequiredGitignorePatterns", "allowedCommitTypes",
                "allowedLicenses", "deniedLicenses"}) {
            set(list, new ArrayList<String>());
        }
    }

    private void set(String name, Object value) throws Exception {
        Field f = HygieneMojo.class.getDeclaredField(name);
        f.setAccessible(true);
        f.set(mojo, value);
    }

    private void cleanProject() throws Exception {
        write(root, "README.md", "# demo");
        write(root, "LICENSE", "MIT");
        write(root, ".gitignore", GITIGNORE);
    }

    @Test
    void cleanProjectPassesAndWritesReport() throws Exception {
        cleanProject();

        assertThatCode(mojo::execute).doesNotThrowAnyException();

        String json = Files.readString(root.resolve("target/hygiene-report.json"));
        assertThat(json).contains("\"passed\": true", "\"errors\": 0");
    }

    @Test
    void errorFindingFailsBuild() throws Exception {
        cleanProject();
        project.getModel().addDependency(dependency("com.example", "lib", "1.0-SNAPSHOT"));

        assertThatThrownBy(mojo::execute).isInstanceOf(MojoFailureException.class)
                .hasMessageContaining("ERROR-level");
        assertThat(Files.readString(root.resolve("target/hygiene-report.json")))
                .contains("\"ruleId\": \"HM-DEP-001\"");
    }

    @Test
    void errorsAreToleratedWhenFailOnErrorIsOff() throws Exception {
        cleanProject();
        project.getModel().addDependency(dependency("com.example", "lib", "1.0-SNAPSHOT"));
        set("failOnError", false);

        assertThatCode(mojo::execute).doesNotThrowAnyException();
    }

    @Test
    void warningFailsBuildOnlyWithFailOnWarning() throws Exception {
        write(root, "README.md", "# demo");
        write(root, ".gitignore", GITIGNORE);

        assertThatCode(mojo::execute).doesNotThrowAnyException();

        set("failOnWarning", true);
        assertThatThrownBy(mojo::execute).hasMessageContaining("WARNING-level");
    }

    @Test
    void skipDoesNothing() throws Exception {
        set("skip", true);
        project.getModel().addDependency(dependency("com.example", "lib", "1.0-SNAPSHOT"));

        assertThatCode(mojo::execute).doesNotThrowAnyException();
        assertThat(root.resolve("target/hygiene-report.json")).doesNotExist();
    }

    @Test
    void reportCanBeDisabled() throws Exception {
        cleanProject();
        set("generateReport", false);

        mojo.execute();

        assertThat(root.resolve("target/hygiene-report.json")).doesNotExist();
    }

    @Test
    void allValidatorsAreRegistered() {
        assertThat(mojo.buildValidators())
                .extracting(v -> v.getClass().getSimpleName())
                .contains("DuplicateDependencyValidator", "PluginVersionPinningValidator",
                        "ConventionalCommitValidator", "HardcodedSecretValidator")
                .hasSize(17)
                .doesNotHaveDuplicates();
    }

    @Test
    void moduleRunsOnlyPerModuleValidators() throws Exception {
        // no README, LICENSE or .gitignore here, a module relies on the reactor root for those
        project.setExecutionRoot(false);
        project.getModel().addDependency(dependency("com.example", "lib", "1.0-SNAPSHOT"));
        write(root, "src/main/java/A.java", "class A { void f() { System.out.println(1); } }");
        set("failOnError", false);

        List<Finding> findings = mojo.runValidators(ValidationContext.builder()
                .project(project)
                .executionRoot(false)
                .build());

        assertThat(findings).extracting(Finding::validatorName)
                .containsExactly("SnapshotDependencyValidator");
    }

    @Test
    void rootOnlyValidatorsAreTheRepoWideOnes() {
        assertThat(mojo.buildValidators())
                .filteredOn(v -> v.scope() == ValidationScope.ROOT_ONLY)
                .extracting(v -> v.getClass().getSimpleName())
                .containsExactlyInAnyOrder("FileExistenceValidator", "GitignoreValidator",
                        "HardcodedSecretValidator", "SensitiveFileValidator", "LargeFileValidator",
                        "MergeConflictValidator", "TodoCommentValidator", "SystemOutValidator",
                        "ConventionalCommitValidator", "SbomExistenceValidator");
    }

    @Test
    void writesSarifAlongsideJson() throws Exception {
        cleanProject();
        project.getModel().addDependency(dependency("com.example", "lib", "1.0-SNAPSHOT"));
        set("failOnError", false);

        mojo.execute();

        String sarif = Files.readString(root.resolve("target/hygiene-report.sarif"));
        assertThat(sarif).contains("\"version\": \"2.1.0\"", "HM-DEP-001");
    }

    @Test
    void sarifCanBeDisabled() throws Exception {
        cleanProject();
        set("generateSarif", false);

        mojo.execute();

        assertThat(root.resolve("target/hygiene-report.sarif")).doesNotExist();
    }
}
