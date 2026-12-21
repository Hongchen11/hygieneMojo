package io.github.abhinandanjoshii.hygiene.validator;

import io.github.abhinandanjoshii.hygiene.TestGit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static io.github.abhinandanjoshii.hygiene.TestProjects.write;
import static org.assertj.core.api.Assertions.assertThat;

class GitDiffTest {

    @TempDir
    Path dir;

    private Path root;

    @BeforeEach
    void setUp() throws Exception {
        root = dir.toRealPath();
    }

    private void repoWithBranch() throws Exception {
        TestGit.init(root);
        write(root, "old.txt", "old");
        write(root, "gone.txt", "gone");
        write(root, "module/pom.xml", "<project/>");
        write(root, ".gitignore", "ignored.txt\n");
        TestGit.commitAll(root);
        TestGit.git(root, "switch", "-q", "-c", "feature");
    }

    @Test
    void nothingChangedIsAnEmptySet() throws Exception {
        repoWithBranch();
        assertThat(GitDiff.changedFiles(root.toFile(), "main")).hasValueSatisfying(s -> assertThat(s).isEmpty());
    }

    @Test
    void findsCommittedStagedModifiedAndUntrackedFiles() throws Exception {
        repoWithBranch();
        write(root, "committed é.txt", "1");
        Files.delete(root.resolve("gone.txt"));
        TestGit.commitAll(root);
        write(root, "staged.txt", "1");
        TestGit.git(root, "add", "staged.txt");
        write(root, "module/pom.xml", "<project><!-- edited --></project>");
        write(root, "untracked.txt", "1");
        write(root, "ignored.txt", "1");

        // asking from a module still covers the whole repository
        assertThat(GitDiff.changedFiles(root.resolve("module").toFile(), "main").orElseThrow())
                .containsExactlyInAnyOrder(root.resolve("committed é.txt"), root.resolve("staged.txt"),
                        root.resolve("module/pom.xml"), root.resolve("untracked.txt"));
    }

    @Test
    void ignoresWhatChangedOnTheBaselineBranchSince() throws Exception {
        repoWithBranch();
        TestGit.git(root, "switch", "-q", "main");
        write(root, "old.txt", "changed on main");
        TestGit.commitAll(root);
        TestGit.git(root, "switch", "-q", "feature");

        assertThat(GitDiff.changedFiles(root.toFile(), "main").orElseThrow()).isEmpty();
    }

    @Test
    void fallsBackToTheRemoteTrackingBranch() throws Exception {
        repoWithBranch();
        TestGit.git(root, "update-ref", "refs/remotes/origin/main", "main");
        TestGit.git(root, "branch", "-q", "-D", "main");
        write(root, "new.txt", "1");

        assertThat(GitDiff.changedFiles(root.toFile(), "main").orElseThrow())
                .containsExactly(root.resolve("new.txt"));
    }

    @Test
    void unknownBranchOrNoRepositoryIsNotTheSameAsNoChanges() throws Exception {
        assertThat(GitDiff.changedFiles(root.toFile(), "main")).isEmpty();
        repoWithBranch();
        assertThat(GitDiff.changedFiles(root.toFile(), "nope")).isEmpty();
    }
}
