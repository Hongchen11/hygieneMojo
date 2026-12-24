package io.github.abhinandanjoshii.hygiene.validator;

import io.github.abhinandanjoshii.hygiene.TestGit;
import io.github.abhinandanjoshii.hygiene.model.Finding;
import io.github.abhinandanjoshii.hygiene.model.FindingLocation;
import io.github.abhinandanjoshii.hygiene.model.HygieneConfiguration;
import io.github.abhinandanjoshii.hygiene.model.Severity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static io.github.abhinandanjoshii.hygiene.TestProjects.context;
import static io.github.abhinandanjoshii.hygiene.TestProjects.link;
import static io.github.abhinandanjoshii.hygiene.TestProjects.write;
import static org.assertj.core.api.Assertions.assertThat;

class CommitHistoryValidatorTest {

    private static final String SECRET = "db.password=hunter2hunter2\n";

    @TempDir
    Path root;

    private final HygieneConfiguration cfg = new HygieneConfiguration();

    @BeforeEach
    void branch() throws Exception {
        cfg.setScanCommitHistory(true);
        TestGit.init(root);
        write(root, "app.properties", "x=1\n");
        TestGit.commitAll(root);
        TestGit.git(root, "switch", "-q", "-c", "feature");
    }

    private List<Finding> run() {
        return new CommitHistoryValidator().validate(context(root, cfg));
    }

    private void commit(String file, String content) throws Exception {
        write(root, file, content);
        TestGit.commitAll(root);
    }

    @Test
    void doesNothingUnlessEnabled() throws Exception {
        commit("app.properties", SECRET);
        commit("app.properties", "x=1\n");
        cfg.setScanCommitHistory(false);

        assertThat(run()).isEmpty();
    }

    @Test
    void removedSecretIsError() throws Exception {
        commit("app.properties", "x=1\n" + SECRET);
        commit("app.properties", "x=1\n");

        assertThat(run()).singleElement().satisfies(f -> {
            assertThat(f.severity()).isEqualTo(Severity.ERROR);
            assertThat(f.ruleId()).isEqualTo("HM-SEC-004");
            assertThat(f.message()).contains("app.properties:2", "password").doesNotContain("hunter2");
            assertThat(f.location()).isEqualTo(FindingLocation.file("app.properties"));
        });
    }

    @Test
    void secretInAFileThatIsALinkNowIsError() throws Exception {
        commit("app.properties", SECRET);
        // the same text, but outside the repository
        Path outside = write(root, ".git/app.properties", SECRET);
        Files.delete(root.resolve("app.properties"));
        link(root.resolve("app.properties"), outside);
        TestGit.commitAll(root);

        assertThat(run()).singleElement().satisfies(f -> assertThat(f.ruleId()).isEqualTo("HM-SEC-004"));
    }

    @Test
    void secretInADeletedFileIsReportedWithoutALocation() throws Exception {
        commit("old/app.properties", SECRET);
        Files.delete(root.resolve("old/app.properties"));
        TestGit.commitAll(root);

        assertThat(run()).singleElement().satisfies(f -> assertThat(f.location()).isNull());
    }

    @Test
    void secretThatIsStillThereIsLeftToTheFileScan() throws Exception {
        commit("app.properties", SECRET);
        commit("app.properties", "x=1\n" + SECRET);

        assertThat(run()).isEmpty();
        assertThat(new HardcodedSecretValidator().validate(context(root))).hasSize(1);
    }

    @Test
    void envFileThatIsIgnoredNowIsReported() throws Exception {
        commit(".env", "DB_PASSWORD=hunter2hunter2\n");
        TestGit.git(root, "rm", "-q", "--cached", ".env");
        commit(".gitignore", ".env\n");

        assertThat(root.resolve(".env")).exists();
        assertThat(run()).hasSize(1);
    }

    @Test
    void whatIsNotScannedInFilesIsNotScannedInCommits() throws Exception {
        commit("src/test/resources/app.properties", SECRET);
        commit("node_modules/x/app.properties", SECRET);
        commit("app.properties", "db.password=${DB_PASSWORD}\n# db.password=hunter2hunter2\n");
        TestGit.git(root, "rm", "-q", "-r", "src", "node_modules");
        commit("app.properties", "x=1\n");

        assertThat(run()).isEmpty();
    }

    @Test
    void commitsOfTheBaselineBranchAreNotScanned() throws Exception {
        TestGit.git(root, "switch", "-q", "main");
        commit("app.properties", SECRET);
        commit("app.properties", "x=1\n");

        assertThat(run()).isEmpty();
    }

    @Test
    void unknownBranchIsInfo() {
        cfg.setBaselineBranch("nope");

        assertThat(run()).singleElement().satisfies(f -> {
            assertThat(f.severity()).isEqualTo(Severity.INFO);
            assertThat(f.message()).contains("could not compare with 'nope'");
        });
    }

    @Test
    void worksBelowTheRepositoryRoot() throws Exception {
        commit("service/app.properties", SECRET);
        commit("other/app.properties", SECRET);
        commit("service/app.properties", "x=1\n");
        commit("other/app.properties", "x=1\n");

        assertThat(new CommitHistoryValidator().validate(context(root.resolve("service"), cfg))).singleElement()
                .satisfies(f -> assertThat(f.location()).isEqualTo(FindingLocation.file("app.properties")));
    }
}
