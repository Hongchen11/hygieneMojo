package io.github.abhinandanjoshii.hygiene.validator;

import io.github.abhinandanjoshii.hygiene.TestGit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import static io.github.abhinandanjoshii.hygiene.TestProjects.write;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

class GitignorePatternsTest {

    private static final List<String> FILES = List.of(
            ".env", ".env.local", "app/.env", "target/a.txt", "module/target/a.txt", "a.log", "logs/a.log",
            "logs/keep.log", "logs/deep/a.log", "docs/a/b/c.md", "docs/c.md", "x1.key", "xa.key", "a.key/b.txt",
            "foo/bar", "foo/x/bar", "space name.txt", "a+b.txt", "sub/foo/bar", "docs/🔑.txt");

    @TempDir
    Path root;

    private static boolean ignored(String path, String... lines) {
        return GitignorePatterns.parse(List.of(lines)).isIgnored(path);
    }

    @Test
    void agreesWithGit() throws Exception {
        List<List<String>> gitignores = List.of(
                List.of(".env*"), List.of("/.env"), List.of("*.env"), List.of(".env*", "!.env.local"),
                List.of("target"), List.of("target/"), List.of("/target/"), List.of("**/target/"), List.of("target/**"),
                List.of("*.log", "!keep.log"), List.of("logs/", "!logs/keep.log"), List.of("logs/*", "!logs/keep.log"),
                List.of("logs/*.log"), List.of("docs/**/c.md"), List.of("docs/*/c.md"), List.of("docs/**"),
                List.of("x[0-9].key"), List.of("x[!0-9].key"), List.of("x?.key"), List.of("x[^b-z].key"), List.of("x[]1].key"), List.of("foo[!a]bar"), List.of("*.key/"), List.of("*.key"),
                List.of("foo/bar"), List.of("foo/**/bar"), List.of("**/foo/bar"), List.of("a+b.txt"),
                List.of("space name.txt  "), List.of("# .env", "", "\\#x"), List.of("*", "!*.md"), List.of("/*", "!/docs/"),
                List.of("[", "x[1.key"), List.of("🔑.txt"), List.of("**a*/**/*c*"), List.of("f*o/**r"));
        TestGit.init(root);
        write(root, "tracked.txt", "x");
        TestGit.commitAll(root);
        for (String file : FILES) write(root, file, "x");

        for (List<String> lines : gitignores) {
            write(root, ".gitignore", String.join("\n", lines) + "\n");
            GitFiles git = GitFiles.of(root.toFile()).orElseThrow();
            List<String> expected = new ArrayList<>(FILES);
            expected.removeAll(git.untracked());

            GitignorePatterns patterns = GitignorePatterns.parse(lines);
            assertThat(FILES.stream().filter(patterns::isIgnored).toList()).as("%s", lines)
                    .containsExactlyElementsOf(expected);
        }
    }

    @Test
    void isFastWithManyStars() {
        String path = "a".repeat(200);
        assertTimeoutPreemptively(Duration.ofSeconds(5), () -> {
            assertThat(ignored(path, "*a".repeat(50) + "b")).isFalse();
            assertThat(ignored(path + "b", "*a".repeat(50) + "*b")).isTrue();
        });
    }

    @Test
    void readsPatternsGitWouldTakeLiterally() {
        assertThat(ignored(".idea/x", "./.idea")).isTrue();
        assertThat(ignored("a", "/")).isFalse();
    }
}
