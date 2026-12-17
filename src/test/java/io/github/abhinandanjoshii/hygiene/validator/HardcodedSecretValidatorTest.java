package io.github.abhinandanjoshii.hygiene.validator;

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

class HardcodedSecretValidatorTest {

    @TempDir
    Path root;

    private final HardcodedSecretValidator validator = new HardcodedSecretValidator();

    @Test
    void cleanFilePasses() throws Exception {
        write(root, "src/main/resources/application.properties", "server.port=8080\nspring.application.name=demo\n");

        assertThat(validator.validate(context(root))).isEmpty();
    }

    @Test
    void passwordAssignmentIsError() throws Exception {
        write(root, "src/main/resources/application.properties", "server.port=8080\ndb.password=mysecret123\n");

        assertThat(validator.validate(context(root))).singleElement().satisfies(f -> {
            assertThat(f.severity()).isEqualTo(Severity.ERROR);
            assertThat(f.ruleId()).isEqualTo("HM-SEC-001");
            assertThat(f.message()).contains("password").doesNotContain("mysecret123");
            assertThat(f.location())
                    .isEqualTo(FindingLocation.at("src/main/resources/application.properties", 2));
        });
    }

    @Test
    void placeholderIsSkipped() throws Exception {
        write(root, "app.properties", "db.password=${DB_PASS}\n");

        assertThat(validator.validate(context(root))).isEmpty();
    }

    @Test
    void commentIsSkipped() throws Exception {
        write(root, "app.properties", "# password=hunter2hunter2\n");
        write(root, "src/main/java/A.java", "// password = \"hunter2hunter2\";\n");

        assertThat(validator.validate(context(root))).isEmpty();
    }

    @Test
    void awsAccessKeyIsError() throws Exception {
        write(root, "deploy.yml", "aws_key_id: AKIA" + "QWERTYUIOPASDFGH\n");

        assertThat(validator.validate(context(root))).singleElement()
                .satisfies(f -> assertThat(f.message()).contains("AWS access key"));
    }

    @Test
    void pemHeaderIsError() throws Exception {
        write(root, "keys.conf", "-----BEGIN RSA PRIVATE KEY-----\n");

        assertThat(validator.validate(context(root))).hasSize(1);
    }

    @Test
    void testSourcesAreSkipped() throws Exception {
        write(root, "src/test/resources/application.properties", "db.password=mysecret123\n");

        assertThat(validator.validate(context(root))).isEmpty();
    }

    @Test
    void unscannedExtensionIsIgnoredUntilConfigured() throws Exception {
        write(root, "infra/main.tf", "password = \"s3cr3tP4ss\"\n");
        assertThat(validator.validate(context(root))).isEmpty();

        HygieneConfiguration cfg = new HygieneConfiguration();
        cfg.setAdditionalScannedExtensions(List.of(".tf"));
        assertThat(validator.validate(context(root, cfg))).hasSize(1);
    }

    @Test
    void highEntropyValueIsWarning() throws Exception {
        write(root, "app.properties", "client.credential = " + EntropyUtilsTest.RANDOM_40 + "\n");

        assertThat(validator.validate(context(root))).singleElement().satisfies(f -> {
            assertThat(f.severity()).isEqualTo(Severity.WARNING);
            assertThat(f.ruleId()).isEqualTo("HM-SEC-002");
            assertThat(f.message()).contains("bits/char").doesNotContain(EntropyUtilsTest.RANDOM_40);
            assertThat(f.location()).isEqualTo(FindingLocation.at("app.properties", 1));
        });
    }

    @Test
    void lowEntropyValueIsNotFlagged() throws Exception {
        write(root, "app.properties", "greeting = ThisIsJustAVeryLongCamelCaseIdentifierName\n");

        assertThat(validator.validate(context(root))).isEmpty();
    }

    @Test
    void regexHitIsNotReportedTwice() throws Exception {
        write(root, "app.properties", "api_key=" + EntropyUtilsTest.RANDOM_40 + "\n");

        assertThat(validator.validate(context(root))).singleElement()
                .satisfies(f -> assertThat(f.severity()).isEqualTo(Severity.ERROR));
    }

    @Test
    void entropyDetectionCanBeDisabled() throws Exception {
        write(root, "app.properties", "client.credential = " + EntropyUtilsTest.RANDOM_40 + "\n");
        HygieneConfiguration cfg = new HygieneConfiguration();
        cfg.setEntropyDetection(false);

        assertThat(validator.validate(context(root, cfg))).isEmpty();
    }

    @Test
    void thresholdIsConfigurable() throws Exception {
        write(root, "app.properties", "client.credential = " + EntropyUtilsTest.RANDOM_32 + "\n");
        HygieneConfiguration strict = new HygieneConfiguration();
        strict.setEntropyThreshold(5.5);

        assertThat(validator.validate(context(root))).hasSize(1);
        assertThat(validator.validate(context(root, strict))).isEmpty();
    }

    @Test
    void lineWithoutAssignmentIsIgnored() throws Exception {
        write(root, "notes.json", "[\"" + EntropyUtilsTest.RANDOM_40 + "\"]\n");

        assertThat(validator.validate(context(root))).isEmpty();
    }

    @Test
    void lockfilesAreNotEntropyScanned() throws Exception {
        write(root, "package-lock.json", "\"integrity\": \"sha512-" + EntropyUtilsTest.RANDOM_40 + "\"\n");

        assertThat(validator.validate(context(root))).isEmpty();
    }

    @Test
    void uuidValueIsNotFlagged() throws Exception {
        write(root, "app.yml", "instance-id: " + EntropyUtilsTest.UUID + "\n");

        assertThat(validator.validate(context(root))).isEmpty();
    }

    @Test
    void hexDigestIsFlaggedAsPossibleSecret() throws Exception {
        write(root, "app.properties", "signing.digest=" + EntropyUtilsTest.HEX_40 + "\n");

        assertThat(validator.validate(context(root))).singleElement()
                .satisfies(f -> assertThat(f.ruleId()).isEqualTo("HM-SEC-002"));
    }

    @Test
    void assignedValueTakesTextAfterFirstSeparator() {
        assertThat(HardcodedSecretValidator.assignedValue("a.b = c:d")).isEqualTo(" c:d");
        assertThat(HardcodedSecretValidator.assignedValue("key: v=1")).isEqualTo(" v=1");
        assertThat(HardcodedSecretValidator.assignedValue("no separator")).isNull();
        assertThat(HardcodedSecretValidator.assignedValue("trailing=")).isNull();
    }

    @Test
    void moduleTestSourcesAreSkippedFromReactorRoot() throws Exception {
        write(root, "module-a/src/test/resources/application.properties", "db.password=mysecret123\n");
        write(root, "module-a/src/main/resources/application.properties", "db.password=mysecret123\n");

        assertThat(validator.validate(context(root))).singleElement()
                .satisfies(f -> assertThat(f.location().filePath()).startsWith("module-a/src/main"));
    }
}
