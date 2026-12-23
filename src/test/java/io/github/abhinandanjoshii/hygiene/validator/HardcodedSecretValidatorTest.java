package io.github.abhinandanjoshii.hygiene.validator;

import io.github.abhinandanjoshii.hygiene.model.FindingLocation;
import io.github.abhinandanjoshii.hygiene.model.HygieneConfiguration;
import io.github.abhinandanjoshii.hygiene.model.Severity;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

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

    @ParameterizedTest
    @ValueSource(strings = {
            "String token = parseToken(pattern, indexRef);",
            "String password = request.getParameter(\"password\");",
            "this.clientSecret = clientSecret;",
            "TypeToken<?> typeToken = TypeToken.get(type);",
            "for (TypeToken<?> typeToken : allTokens) {",
            ".transform(TypeToken::getRawType)",
            "sb.append(\", password=\").append(password);",
            "String url = \"SELECT 1 WHERE password=:password\";",
            "String sql = \"UPDATE t SET lease_token=lease_token+1, lease_expire_at=?\";",
            "char quote = '\"'; String token = nextToken(quote);",
            "boolean pkcs1 = text.contains(\"-----BEGIN RSA PRIVATE KEY-----\");"
    })
    void codeThatHandlesCredentialsIsNotASecret(String line) throws Exception {
        write(root, "src/main/java/A.java", line + "\n");

        assertThat(validator.validate(context(root))).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "static final String PASSWORD = \"password\";",
            "static final String SOCKS_PASSWORD = \"java.net.socks.password\";",
            "static final String CLIENT_SECRET = \"client-secret\";",
            "static final String TLS_PWD = \".tls.certPrivateKeyPassword\";",
            "static final String ENV_API_KEY = \"OPENAI_API_KEY\";",
            "static final String AUTH_DISABLED_TOKEN = \"AUTH_DISABLED\";"
    })
    void namesOfSettingsAreNotSecrets(String line) throws Exception {
        write(root, "src/main/java/A.java", line + "\n");

        assertThat(validator.validate(context(root))).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "String password = \"hunter2hunter2\";",
            "private static final String DB_PASSWORD = \"Tr0ub4dor&3\";",
            "@Login(user = \"sa\", password = \"hunter2hunter2\")",
            "String url = \"jdbc:mysql://db/app?user=sa&password=hunter2hunter2\";",
            "char quote = '\"'; String token = \"s3cr3t-t0ken-value\";"
    })
    void literalCredentialInCodeIsError(String line) throws Exception {
        write(root, "src/main/java/A.java", line + "\n");

        assertThat(validator.validate(context(root))).singleElement()
                .satisfies(f -> assertThat(f.ruleId()).isEqualTo("HM-SEC-001"));
    }

    @Test
    void literalCredentialInTextBlockIsError() throws Exception {
        write(root, "src/main/java/A.java",
                "String p = \"\"\"\n  user=sa\n  password=hunter2hunter2\n  \"\"\";\nString token = nextToken();\n");

        assertThat(validator.validate(context(root))).singleElement()
                .satisfies(f -> assertThat(f.location().startLine()).isEqualTo(3));
    }

    @Test
    void privateKeyInCodeIsErrorWhenItHasABody() throws Exception {
        write(root, "src/main/java/A.java", "String key = \"-----BEGIN PRIVATE KEY-----\\n\"\n    + \""
                + "MIIEvQIBADANBgkqhkiG9w0BAQEFAASCBKcw" + "ggSjAgEAAoIBAQ" + "\";\n");

        assertThat(validator.validate(context(root)))
                .filteredOn(f -> f.ruleId().equals("HM-SEC-001")).singleElement()
                .satisfies(f -> assertThat(f.location().startLine()).isEqualTo(1));
    }

    @Test
    void settingNameIsStillAValueInConfigFiles() throws Exception {
        write(root, "application.yml", "jwt:\n  secret: mall-admin-secret\n");

        assertThat(validator.validate(context(root))).hasSize(1);
    }

    @ParameterizedTest
    @ValueSource(strings = {"Dockerfile", "Dockerfile.dev", "docker/api.Dockerfile", "deploy.sh", ".mvn/jvm.config",
            ".mvn/settings.xml"})
    void buildAndDeployFilesAreScanned(String path) throws Exception {
        write(root, path, "KEY=AKIA" + "QWERTYUIOPASDFGH\n");

        assertThat(validator.validate(context(root))).singleElement()
                .satisfies(f -> assertThat(f.location().filePath()).isEqualTo(path));
    }

    @Test
    void mavenDirectoryCanBeSkipped() throws Exception {
        write(root, ".mvn/jvm.config", "-Dtoken=s3cr3t-t0ken-value\n");
        HygieneConfiguration cfg = new HygieneConfiguration();
        cfg.setAdditionalSkipDirectories(List.of(".mvn"));

        assertThat(validator.validate(context(root))).hasSize(1);
        assertThat(validator.validate(context(root, cfg))).isEmpty();
    }

    @Test
    void valuesProducedAtRunTimeAreNotSecrets() throws Exception {
        write(root, "deploy.sh", String.join("\n",
                "PASSWORD=\"it-$(openssl rand -hex 16)\"",
                "TOKEN=`cat /run/secrets/token`",
                "PASSWORD=$1",
                "echo \"usage: deploy --password=<password>\"") + "\n");
        write(root, "pom.xml", "<replace token=\"javax.servlet\" value=\"jakarta.servlet\">\n");

        assertThat(validator.validate(context(root))).isEmpty();
    }

    @Test
    void pinsAndChecksumsAreNotHighEntropySecrets() throws Exception {
        String hex = EntropyUtilsTest.HEX_40;
        write(root, ".github/workflows/ci.yml", "      - uses: actions/checkout@" + hex + " # v6\n");
        write(root, "Dockerfile", "ARG BASE=eclipse-temurin@sha256:" + hex + hex.substring(0, 24) + "\n");
        write(root, ".mvn/wrapper/maven-wrapper.properties", "distributionSha256Sum=" + hex + "\n");

        assertThat(validator.validate(context(root))).isEmpty();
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
