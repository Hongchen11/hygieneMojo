package io.github.abhinandanjoshii.hygiene.validator;

import io.github.abhinandanjoshii.hygiene.TestGit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.IntStream;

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
        assertThat(GitDiff.changes(root.toFile(), "main")).hasValueSatisfying(c -> assertThat(c.files()).isEmpty());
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
        assertThat(GitDiff.changes(root.resolve("module").toFile(), "main").orElseThrow().files())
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

        assertThat(GitDiff.changes(root.toFile(), "main").orElseThrow().files()).isEmpty();
    }

    @Test
    void fallsBackToTheRemoteTrackingBranch() throws Exception {
        repoWithBranch();
        TestGit.git(root, "update-ref", "refs/remotes/origin/main", "main");
        TestGit.git(root, "branch", "-q", "-D", "main");
        write(root, "new.txt", "1");

        assertThat(GitDiff.changes(root.toFile(), "main").orElseThrow().files())
                .containsExactly(root.resolve("new.txt"));
    }

    @Test
    void unknownBranchOrNoRepositoryIsNotTheSameAsNoChanges() throws Exception {
        assertThat(GitDiff.changes(root.toFile(), "main")).isEmpty();
        repoWithBranch();
        assertThat(GitDiff.changes(root.toFile(), "nope")).isEmpty();
    }

    private void commitOnMain(String file, String content) throws Exception {
        TestGit.init(root);
        write(root, file, content);
        TestGit.commitAll(root);
    }

    @Test
    void knowsWhichLinesChanged() throws Exception {
        commitOnMain("a.txt", "1\n2\n3\n4\n5\n");
        write(root, "a.txt", "1\ntwo\n3\n5\nnew\n++ b/fake.txt\n");
        write(root, "new.txt", "1\n");
        GitDiff.Changes changes = GitDiff.changes(root.toFile(), "main").orElseThrow();
        Path file = root.resolve("a.txt");

        assertThat(changes.contains(file)).isTrue();
        // 5 only moved up, an added line that looks like a header is still a line
        assertThat(IntStream.rangeClosed(1, 7).filter(i -> changes.contains(file, i, i)))
                .containsExactly(2, 5, 6);
        assertThat(changes.contains(file, 3, 5)).isTrue();
        assertThat(changes.contains(root.resolve("new.txt"), 1, 1)).isTrue();
        assertThat(changes.contains(root.resolve("other.txt"), 1, 1)).isFalse();
    }

    @Test
    void aFileThatOnlyLostLinesHasNoChangedLine() throws Exception {
        commitOnMain("sub dir/é.txt", "1\n2\n3\n");
        write(root, "sub dir/é.txt", "1\n3\n");
        GitDiff.Changes changes = GitDiff.changes(root.toFile(), "main").orElseThrow();
        Path file = root.resolve("sub dir/é.txt");

        assertThat(changes.contains(file)).isTrue();
        assertThat(changes.contains(file, 1, 2)).isFalse();
    }

    @Test
    void gitSettingsOfTheUserDoNotMatter() throws Exception {
        commitOnMain("a.txt", "1\n2\n");
        for (String setting : new String[]{"diff.noprefix", "diff.mnemonicPrefix", "color.ui"}) {
            TestGit.git(root, "config", setting, setting.equals("color.ui") ? "always" : "true");
        }
        write(root, "a.txt", "1\ntwo\n");
        GitDiff.Changes changes = GitDiff.changes(root.toFile(), "main").orElseThrow();

        assertThat(changes.contains(root.resolve("a.txt"), 1, 1)).isFalse();
        assertThat(changes.contains(root.resolve("a.txt"), 2, 2)).isTrue();
    }
}
