package io.github.abhinandanjoshii.hygiene.validator;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static io.github.abhinandanjoshii.hygiene.TestProjects.context;
import static io.github.abhinandanjoshii.hygiene.TestProjects.link;
import static io.github.abhinandanjoshii.hygiene.TestProjects.write;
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
    void textBehindALinkIsNotRead() throws Exception {
        write(root, "app.properties", "x=1\n");
        link(root.resolve("copy.properties"), root.resolve("app.properties"));

        assertThat(RepositoryFiles.readLines(context(root), "app.properties")).containsExactly("x=1");
        assertThat(RepositoryFiles.readLines(context(root), "copy.properties")).isEmpty();
    }
}
