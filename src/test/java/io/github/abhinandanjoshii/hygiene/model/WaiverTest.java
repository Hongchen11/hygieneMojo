package io.github.abhinandanjoshii.hygiene.model;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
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

    @Test
    void lastDayStillCounts() {
        Waiver waiver = new Waiver("X", null, null, "r", DAY);

        assertThat(waiver.isExpired(DAY)).isFalse();
        assertThat(waiver.isExpired(DAY.plusDays(1))).isTrue();
    }
}
