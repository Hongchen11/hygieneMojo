package io.github.abhinandanjoshii.hygiene.validator;

import io.github.abhinandanjoshii.hygiene.model.HygieneConfiguration;
import io.github.abhinandanjoshii.hygiene.model.Severity;
import io.github.abhinandanjoshii.hygiene.model.ValidationContext;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static io.github.abhinandanjoshii.hygiene.TestProjects.project;
import static io.github.abhinandanjoshii.hygiene.TestProjects.write;
import static org.assertj.core.api.Assertions.assertThat;

class LargeFileValidatorTest {

    @TempDir
    Path root;

    private final LargeFileValidator validator = new LargeFileValidator();

    private ValidationContext context(HygieneConfiguration cfg) {
        return ValidationContext.builder()
                .project(project(root))
                .maxFileSizeMb(1)
                .configuration(cfg)
                .build();
    }

    private static void sized(Path file, long bytes) throws IOException {
        Files.createDirectories(file.getParent());
        try (RandomAccessFile raf = new RandomAccessFile(file.toFile(), "rw")) {
            raf.setLength(bytes);
        }
    }

    @Test
    void smallFilesPass() throws Exception {
        write(root, "README.md", "hello");
        sized(root.resolve("data/blob.bin"), 512 * 1024);

        assertThat(validator.validate(context(new HygieneConfiguration()))).isEmpty();
    }

    @Test
    void fileOverThresholdIsWarning() throws Exception {
        sized(root.resolve("assets/video.mp4"), 2 * 1024 * 1024);

        assertThat(validator.validate(context(new HygieneConfiguration()))).singleElement().satisfies(f -> {
            assertThat(f.severity()).isEqualTo(Severity.WARNING);
            assertThat(f.ruleId()).isEqualTo("HM-BLD-002");
            assertThat(f.message()).contains("video.mp4", "2.00 MB");
            assertThat(f.location().filePath()).isEqualTo("assets/video.mp4");
            assertThat(f.location().hasRegion()).isFalse();
        });
    }

    @Test
    void targetAndGitAreSkipped() throws Exception {
        sized(root.resolve("target/app.jar"), 2 * 1024 * 1024);
        sized(root.resolve(".git/objects/pack/p.pack"), 2 * 1024 * 1024);

        assertThat(validator.validate(context(new HygieneConfiguration()))).isEmpty();
    }

    @Test
    void buildFolderOfNativeCodeInsideSrcIsSkipped() throws Exception {
        write(root, "src/main/rust/native/Cargo.toml", "[package]\n");
        sized(root.resolve("src/main/rust/native/target/debug/libnative.a"), 2 * 1024 * 1024);

        assertThat(validator.validate(context(new HygieneConfiguration()))).isEmpty();
    }

    @Test
    void customSkipDirectoryIsHonored() throws Exception {
        sized(root.resolve("vendor/big.zip"), 2 * 1024 * 1024);
        HygieneConfiguration cfg = new HygieneConfiguration();
        cfg.setAdditionalSkipDirectories(List.of("vendor"));

        assertThat(validator.validate(context(cfg))).isEmpty();
    }
}
