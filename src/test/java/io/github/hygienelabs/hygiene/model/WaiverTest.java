package io.github.hygienelabs.hygiene.model;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WaiverTest {

    private static final LocalDate DAY = LocalDate.of(2027, 3, 31);

    @TempDir
    Path dir;

    private List<Waiver> read(String json) throws IOException {
        Path file = dir.resolve("w.json");
        Files.writeString(file, json);
        return Waiver.read(file.toFile());
    }

    @Test
    void readsAllFields() throws Exception {
        assertThat(read("""
                {"waivers": [
                  {"ruleId": "HM-VLN-001", "match": "CVE-2022-1", "reason": " not reachable ", "expires": "2027-03-31",
                   "owner": "platform team", "ticket": "SEC-12"},
                  {"ruleId": "HM-SEC-001", "file": "config\\\\app.properties", "reason": "r", "expires": "2027-03-31"}
                ]}""")).containsExactly(
                new Waiver("HM-VLN-001", null, "CVE-2022-1", "not reachable", DAY),
                new Waiver("HM-SEC-001", "config/app.properties", null, "r", DAY));
        assertThat(read("{\"waivers\": []}")).isEmpty();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', quoteCharacter = '~', value = {
            "nonsense | could not read w.json",
            "{} | needs a \"waivers\" list",
            "{\"waivers\": [1]} | waiver 1 in w.json is not an object",
            "{\"waivers\": [{\"ruleId\": \"X\", \"reason\": \"r\"}]} | needs a text for 'expires'",
            "{\"waivers\": [{\"ruleId\": \"X\", \"expires\": \"2027-01-01\"}]} | needs a text for 'reason'",
            "{\"waivers\": [{\"ruleId\": \"X\", \"reason\": \"r\", \"expires\": \"31.3.2027\"}]} | must be a date",
            "{\"waivers\": [{\"ruleId\": \"X\", \"reason\": \"r\", \"expires\": \"2027-01-01\", \"flie\": \"a\"}]} | unknown key 'flie'",
            "{\"waivers\": [{\"ruleId\": \"X\", \"reason\": \"r\", \"expires\": \"2027-01-01\", \"file\": \"\"}]} | needs a text for 'file'"
    })
    void mistakesAreExplained(String json, String message) {
        assertThatThrownBy(() -> read(json)).isInstanceOf(IllegalArgumentException.class).hasMessageContaining(message);
    }

    // an editor that knows the schema must accept what the plugin accepts
    @Test
    void theSchemaHasTheSameKeys() throws Exception {
        ObjectMapper mapper = new ObjectMapper();
        JsonNode schema = mapper.readTree(Path.of("docs", "schema", "hygiene-waivers.json").toFile());
        JsonNode waiver = schema.at("/properties/waivers/items");
        assertThat(waiver.get("properties").fieldNames()).toIterable().containsExactlyInAnyOrderElementsOf(Waiver.KEYS);
        assertThat(waiver.get("additionalProperties").asBoolean()).isFalse();

        List<String> required = new ArrayList<>();
        for (String missing : Waiver.KEYS) {
            ObjectNode root = mapper.createObjectNode().put("$schema", schema.get("$id").asText());
            ObjectNode entry = root.putArray("waivers").addObject();
            Waiver.KEYS.forEach(key -> entry.put(key, "2027-03-31"));
            assertThat(read(root.toString())).hasSize(1);

            entry.remove(missing);
            try {
                read(root.toString());
            } catch (IllegalArgumentException e) {
                required.add(missing);
            }
        }
        assertThat(waiver.get("required")).extracting(JsonNode::asText).containsExactlyInAnyOrderElementsOf(required);
    }

    @Test
    void coversByRuleFileAndText() {
        Finding finding = Finding.of(Severity.ERROR, "V", "lib 1.0 has CVE-1", "HM-VLN-001", FindingLocation.file("pom.xml"));

        assertThat(new Waiver("hm-vln-001", null, null, "r", DAY).covers(finding, "a/pom.xml")).isTrue();
        assertThat(new Waiver("HM-VLN-001", "a/pom.xml", "CVE-1", "r", DAY).covers(finding, "a/pom.xml")).isTrue();
        assertThat(new Waiver("HM-VLN-001", "pom.xml", null, "r", DAY).covers(finding, "a/pom.xml")).isFalse();
        assertThat(new Waiver("HM-VLN-001", null, "CVE-2", "r", DAY).covers(finding, "a/pom.xml")).isFalse();
        assertThat(new Waiver("HM-VLN-002", null, null, "r", DAY).covers(finding, "a/pom.xml")).isFalse();
        assertThat(new Waiver("HM-VLN-001", "pom.xml", null, "r", DAY).covers(finding, null)).isFalse();
    }

    private static final Finding PRINTED = Finding.of(Severity.ERROR, "V", "prints to the console",
            "HM-SRC-002", FindingLocation.file("src/legacy/old/Printer.java"));

    @Test
    void patternCoversFilesInSubfoldersToo() {
        Waiver waiver = new Waiver("HM-SRC-002", "src/legacy/**", null, "r", DAY);

        assertThat(waiver.covers(PRINTED, "src/legacy/Printer.java")).isTrue();
        assertThat(waiver.covers(PRINTED, "src/legacy/old/Printer.java")).isTrue();
        assertThat(waiver.covers(PRINTED, "src/Printer.java")).isFalse();
    }

    @Test
    void oneStarStaysInTheFolder() {
        Waiver waiver = new Waiver("HM-SRC-002", "src/legacy/*", null, "r", DAY);

        assertThat(waiver.covers(PRINTED, "src/legacy/Printer.java")).isTrue();
        assertThat(waiver.covers(PRINTED, "src/legacy/old/Printer.java")).isFalse();
    }

    @Test
    void oneStarAloneCoversOnlyTheTopLevel() throws Exception {
        Waiver waiver = read("""
                {"waivers": [{"ruleId": "HM-SRC-002", "file": "*", "reason": "r", "expires": "2027-03-31"}]}
                """).get(0);

        assertThat(waiver.covers(PRINTED, "Printer.java")).isTrue();
        assertThat(waiver.covers(PRINTED, "src/Printer.java")).isFalse();
    }

    @Test
    void twoStarsCountOnlyAsAWholeFolderName() {
        Waiver waiver = new Waiver("HM-SRC-002", "src/gen**/A.java", null, "r", DAY);

        assertThat(waiver.covers(PRINTED, "src/genA.java")).isFalse();
        assertThat(waiver.covers(PRINTED, "src/gen/A.java")).isTrue();
    }

    @Test
    void twoStarsInTheMiddleAlsoCoverTheFolderItself() {
        Waiver waiver = new Waiver("HM-SRC-002", "src/**/*.java", null, "r", DAY);

        assertThat(waiver.covers(PRINTED, "src/A.java")).isTrue();
        assertThat(waiver.covers(PRINTED, "src/legacy/A.java")).isTrue();
        assertThat(waiver.covers(PRINTED, "src/legacy/old/A.java")).isTrue();
        assertThat(waiver.covers(PRINTED, "other/A.java")).isFalse();
    }

    @Test
    void twoStarsAtTheStartCoverAFolderAndTheTopLevel() {
        Waiver waiver = new Waiver("HM-SRC-002", "**/*.sql", null, "r", DAY);

        assertThat(waiver.covers(PRINTED, "top.sql")).isTrue();
        assertThat(waiver.covers(PRINTED, "db/top.sql")).isTrue();
        assertThat(waiver.covers(PRINTED, "db/old/top.sql")).isTrue();
    }

    @Test
    void aPathWithoutAStarIsStillTheExactPath() {
        Waiver waiver = new Waiver("HM-SRC-002", "src/legacy/old/Printer.java", null, "r", DAY);

        assertThat(waiver.covers(PRINTED, "src/legacy/old/Printer.java")).isTrue();
        assertThat(waiver.covers(PRINTED, "src/legacy/Printer.java")).isFalse();
    }

    @Test
    void aPatternIsWrittenWithForwardSlashesOnEverySystem() throws Exception {
        Waiver waiver = read("""
                {"waivers": [{"ruleId": "HM-SRC-002", "file": "src\\\\legacy\\\\**", "reason": "r", "expires": "2027-03-31"}]}
                """).get(0);

        assertThat(waiver.covers(PRINTED, "src/legacy/old/Printer.java")).isTrue();
    }

    @Test
    void aPatternThatCoversEveryFileIsRejected() throws Exception {
        assertThatThrownBy(() -> read("""
                {"waivers": [{"ruleId": "HM-SRC-002", "file": "**", "reason": "r", "expires": "2027-03-31"}]}
                """))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("disabledRules");
    }

    @Test
    void lastDayStillCounts() {
        Waiver waiver = new Waiver("X", null, null, "r", DAY);

        assertThat(waiver.isExpired(DAY)).isFalse();
        assertThat(waiver.isExpired(DAY.plusDays(1))).isTrue();
    }
}
