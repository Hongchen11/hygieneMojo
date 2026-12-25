package io.github.hygienelabs.hygiene.validator;

import io.github.hygienelabs.hygiene.TestGit;
import io.github.hygienelabs.hygiene.model.Finding;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static io.github.hygienelabs.hygiene.TestProjects.context;
import static io.github.hygienelabs.hygiene.TestProjects.write;
import static org.assertj.core.api.Assertions.assertThat;

@DisabledOnOs(OS.WINDOWS)
class GitHookEnvironmentTest {
    @TempDir
    Path root;

    private Path worktree(boolean explicitWorkTree) throws Exception {
        Path repo = Files.createDirectory(root.resolve("repo"));
        TestGit.init(repo);
        write(repo, "app/.env", "A=1\n");
        TestGit.commitAll(repo);
        write(repo, "app/.gitignore", ".env\n");
        TestGit.commitAll(repo);

        Path worktree = root.resolve("worktree");
        TestGit.git(repo, "worktree", "add", "-b", "demo", worktree.toString());

        String java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        String classpath = System.getProperty("surefire.test.class.path", System.getProperty("java.class.path"));
        Path hook = write(root, "hooks/pre-commit", "#!/bin/sh\nset -e\n"
                + (explicitWorkTree ? "export GIT_WORK_TREE=.\n" : "")
                + "cd app\nexec " + quote(java) + " -cp " + quote(classpath)
                + " " + quote(HookProbe.class.getName()) + " " + quote(root.resolve("findings").toString()) + "\n");
        assertThat(hook.toFile().setExecutable(true)).isTrue();
        return worktree;
    }

    private void commitWithHook(Path worktree, String... args) throws Exception {
        List<String> command = new ArrayList<>(List.of(
                "-c", "user.name=test", "-c", "user.email=test@example.com", "-c", "commit.gpgsign=false",
                "-c", "core.hooksPath=" + root.resolve("hooks"), "commit", "-m", "test: hook"));
        command.addAll(List.of(args));
        TestGit.git(worktree, command.toArray(String[]::new));
    }

    private static String quote(String argument) {
        return "'" + argument.replace("'", "'\"'\"'") + "'";
    }

    private void assertHookFoundCommittedEnv() throws Exception {
        assertThat(Files.readAllLines(root.resolve("findings"))).singleElement()
                .satisfies(f -> assertThat(f).startsWith("HM-SEC-003 .env Sensitive file is committed to git: .env"));
    }

    @Test
    void worktreeHookReportsCommittedIgnoredFileFromSubdirectory() throws Exception {
        Path worktree = worktree(false);
        commitWithHook(worktree, "--allow-empty");
        assertHookFoundCommittedEnv();
    }

    @Test
    void worktreeHookIgnoresExplicitGitWorkTree() throws Exception {
        Path worktree = worktree(true);
        commitWithHook(worktree, "--allow-empty");
        assertHookFoundCommittedEnv();
    }

    @Test
    void partialCommitHookUsesTemporaryIndex() throws Exception {
        Path worktree = worktree(false);
        TestGit.git(worktree, "rm", "--cached", "app/.env");
        write(worktree, "app/.env", "A=2\n");
        assertThat(new SensitiveFileValidator().validate(context(worktree.resolve("app")))).isEmpty();

        // In the hook, Git's temporary index contains the file being committed, unlike the ordinary index.
        commitWithHook(worktree, "--only", "app/.env");
        assertHookFoundCommittedEnv();
    }

    // The hook starts a new JVM, just as running Maven from a hook would inherit Git's environment.
    public static final class HookProbe {
        public static void main(String[] args) throws Exception {
            List<Finding> findings = new SensitiveFileValidator().validate(context(Path.of("").toAbsolutePath()));
            Files.write(Path.of(args[0]), findings.stream()
                    .map(f -> f.ruleId() + " " + f.location().filePath() + " " + f.message()).toList());
        }
    }
}
