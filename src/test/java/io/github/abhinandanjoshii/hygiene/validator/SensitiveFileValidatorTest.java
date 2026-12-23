package io.github.abhinandanjoshii.hygiene.validator;

import io.github.abhinandanjoshii.hygiene.TestGit;
import io.github.abhinandanjoshii.hygiene.model.FindingLocation;
import io.github.abhinandanjoshii.hygiene.model.HygieneConfiguration;
import io.github.abhinandanjoshii.hygiene.model.Severity;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static io.github.abhinandanjoshii.hygiene.TestProjects.context;
import static io.github.abhinandanjoshii.hygiene.TestProjects.write;
import static org.assertj.core.api.Assertions.assertThat;

class SensitiveFileValidatorTest {

    @TempDir
    Path root;

    private final SensitiveFileValidator validator = new SensitiveFileValidator();

    @Test
    void noSensitiveFilesPasses() throws Exception {
        write(root, "README.md", "# demo");

        assertThat(validator.validate(context(root))).isEmpty();
    }

    @Test
    void unignoredEnvFileIsError() throws Exception {
        write(root, ".env", "A=1");

        assertThat(validator.validate(context(root))).singleElement().satisfies(f -> {
            assertThat(f.severity()).isEqualTo(Severity.ERROR);
            assertThat(f.ruleId()).isEqualTo("HM-SEC-003");
            assertThat(f.location()).isEqualTo(FindingLocation.file(".env"));
        });
    }

    @Test
    void ignoredEnvFilePasses() throws Exception {
        write(root, ".env", "A=1");
        write(root, ".gitignore", ".env\n");

        assertThat(validator.validate(context(root))).isEmpty();
    }

    @Test
    void pemFileIsErrorUnlessWildcardIgnored() throws Exception {
        write(root, "certs/server.pem", "x");
        assertThat(validator.validate(context(root))).singleElement()
                .satisfies(f -> assertThat(f.location().filePath()).isEqualTo("certs/server.pem"));

        write(root, ".gitignore", "*.pem\n");
        assertThat(validator.validate(context(root))).isEmpty();
    }

    @Test
    void customSensitiveFilenameIsChecked() throws Exception {
        write(root, "db-credentials.conf", "x");
        HygieneConfiguration cfg = new HygieneConfiguration();
        cfg.setAdditionalSensitiveFilenames(List.of("db-credentials.conf"));

        assertThat(validator.validate(context(root))).isEmpty();
        assertThat(validator.validate(context(root, cfg))).hasSize(1);
    }

    @Test
    void committedFileIsErrorEvenWhenIgnored() throws Exception {
        TestGit.init(root);
        write(root, ".env", "A=1");
        TestGit.commitAll(root);
        write(root, ".gitignore", ".env\n");

        assertThat(validator.validate(context(root))).singleElement().satisfies(f -> {
            assertThat(f.message()).contains("committed to git", "git rm --cached .env");
            assertThat(f.location()).isEqualTo(FindingLocation.file(".env"));
        });
    }

    @Test
    void gitDecidesWhatIsIgnored() throws Exception {
        TestGit.init(root);
        write(root, "secrets/server.key", "x");
        write(root, "module/config/.env", "A=1");
        write(root, "module/.gitignore", "config/\n");
        assertThat(validator.validate(context(root))).singleElement()
                .satisfies(f -> assertThat(f.location().filePath()).isEqualTo("secrets/server.key"));

        write(root, ".gitignore", "secrets/\n");
        assertThat(validator.validate(context(root))).isEmpty();
    }

    @Test
    void projectBelowTheRepositoryRootIsChecked() throws Exception {
        TestGit.init(root);
        write(root, "service/.env", "A=1");
        TestGit.commitAll(root);

        assertThat(validator.validate(context(root.resolve("service")))).singleElement()
                .satisfies(f -> assertThat(f.location()).isEqualTo(FindingLocation.file(".env")));
    }

    @Test
    void projectInAnIgnoredDirectoryOfAnotherRepositoryIsChecked() throws Exception {
        TestGit.init(root);
        write(root, ".gitignore", "target/\n");
        write(root, "target/unpacked/.env", "A=1");

        assertThat(validator.validate(context(root.resolve("target/unpacked")))).hasSize(1);
    }

    @Test
    void testCertificatesAreSkipped() throws Exception {
        write(root, "src/test/resources/certs/server.key", "x");
        write(root, "module/src/test/resources/keystore.jks", "x");

        assertThat(validator.validate(context(root))).isEmpty();
    }

    @Test
    void gitignoreMatching() {
        assertThat(SensitiveFileValidator.isGitignored(".env", ".env", List.of("/.env"))).isTrue();
        assertThat(SensitiveFileValidator.isGitignored("a.key", "k/a.key", List.of("*.key"))).isTrue();
        assertThat(SensitiveFileValidator.isGitignored(".env.local", ".env.local", List.of(".env*"))).isTrue();
        assertThat(SensitiveFileValidator.isGitignored("x.pem", "certs/x.pem", List.of("certs/x.pem"))).isTrue();
        assertThat(SensitiveFileValidator.isGitignored(".env", ".env", List.of("# .env", ""))).isFalse();
    }
}
