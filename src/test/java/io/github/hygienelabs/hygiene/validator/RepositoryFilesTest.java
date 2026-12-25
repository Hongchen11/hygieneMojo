package io.github.hygienelabs.hygiene.validator;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static io.github.hygienelabs.hygiene.TestProjects.context;
import static io.github.hygienelabs.hygiene.TestProjects.link;
import static io.github.hygienelabs.hygiene.TestProjects.write;
import static org.assertj.core.api.Assertions.assertThat;

class RepositoryFilesTest {

    @TempDir
    Path root;

    @Test
    void linksAreListedButNotFollowed() throws Exception {
        write(root, "app.properties", "x=1\n");
        link(root.resolve("copy.properties"), root.resolve("app.properties"));
        link(root.resolve("docs/project"), root);

        assertThat(RepositoryFiles.list(context(root)))
                .containsExactly("app.properties", "copy.properties", "docs/project");
    }

    @Test
    void filesOfASubmoduleOrACloneInsideTheProjectAreNotListed() throws Exception {
        write(root, "app.properties", "x=1\n");
        write(root, "vendor/lib/.git", "gitdir: ../../.git/modules/lib\n");
        write(root, "vendor/lib/config/app.properties", "db.password=hunter2hunter2\n");
        write(root, "tools/clone/.git/HEAD", "ref: refs/heads/main\n");
        write(root, "tools/clone/app.properties", "db.password=hunter2hunter2\n");
        write(root, "tools/own.properties", "x=1\n");

        assertThat(RepositoryFiles.list(context(root))).containsExactly("app.properties", "tools/own.properties");
    }

    @Test
    void textBehindALinkIsNotRead() throws Exception {
        write(root, "app.properties", "x=1\n");
        link(root.resolve("copy.properties"), root.resolve("app.properties"));

        assertThat(RepositoryFiles.readLines(context(root), "app.properties")).containsExactly("x=1");
        assertThat(RepositoryFiles.readLines(context(root), "copy.properties")).isEmpty();
    }
}
