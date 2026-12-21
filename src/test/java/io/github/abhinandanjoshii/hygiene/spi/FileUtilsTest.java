package io.github.abhinandanjoshii.hygiene.spi;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static io.github.abhinandanjoshii.hygiene.TestProjects.write;
import static org.assertj.core.api.Assertions.assertThat;

class FileUtilsTest {

    @TempDir
    Path root;

    @Test
    void exposesTheBuiltInFileHandling() throws Exception {
        Path file = write(root, "src/App.java", "a\nb");

        assertThat(FileUtils.shouldSkipDirectory("target", null)).isTrue();
        assertThat(FileUtils.shouldSkipDirectory("vendor", List.of("vendor"))).isTrue();
        assertThat(FileUtils.shouldSkipDirectory("src", List.of())).isFalse();
        assertThat(FileUtils.hasExtension(file, ".xml", ".java")).isTrue();
        assertThat(FileUtils.hasExtension(file, ".xml")).isFalse();
        assertThat(FileUtils.readLinesSilently(file.toFile())).containsExactly("a", "b");
        assertThat(FileUtils.relativePath(root.toFile(), file.toFile())).isEqualTo("src/App.java");
    }
}
