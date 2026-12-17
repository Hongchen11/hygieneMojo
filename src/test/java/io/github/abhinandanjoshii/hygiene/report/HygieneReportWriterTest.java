package io.github.abhinandanjoshii.hygiene.report;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.abhinandanjoshii.hygiene.model.Finding;
import io.github.abhinandanjoshii.hygiene.model.FindingLocation;
import io.github.abhinandanjoshii.hygiene.model.Severity;
import org.apache.maven.plugin.logging.SystemStreamLog;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class HygieneReportWriterTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @TempDir
    Path root;

    private static HygieneReport report(Finding... findings) {
        return new HygieneReport("com.example", "demo", "1.0.0",
                Instant.parse("2026-12-17T10:00:00Z"), List.of(findings));
    }

    @Test
    void emptyReportStructure() throws Exception {
        JsonNode json = MAPPER.readTree(HygieneReportWriter.toJson(report()));

        assertThat(json.get("project").asText()).isEqualTo("com.example:demo:1.0.0");
        assertThat(json.get("timestamp").asText()).isEqualTo("2026-12-17T10:00:00Z");
        assertThat(json.get("passed").asBoolean()).isTrue();
        assertThat(json.at("/summary/errors").asInt()).isZero();
        assertThat(json.get("findings")).isEmpty();
    }

    @Test
    void summaryCountsAndFindingFields() throws Exception {
        JsonNode json = MAPPER.readTree(HygieneReportWriter.toJson(report(
                Finding.of(Severity.ERROR, "SnapshotDependencyValidator", "snapshot", "HM-DEP-001",
                        FindingLocation.at("pom.xml", 12)),
                Finding.of(Severity.WARNING, "FileExistenceValidator", "no license", "HM-GOV-002"),
                Finding.of(Severity.INFO, "TodoCommentValidator", "3 todos")
        )));

        assertThat(json.get("passed").asBoolean()).isFalse();
        assertThat(json.at("/summary/errors").asInt()).isEqualTo(1);
        assertThat(json.at("/summary/warnings").asInt()).isEqualTo(1);
        assertThat(json.at("/summary/infos").asInt()).isEqualTo(1);

        JsonNode first = json.get("findings").get(0);
        assertThat(first.get("severity").asText()).isEqualTo("ERROR");
        assertThat(first.get("validator").asText()).isEqualTo("SnapshotDependencyValidator");
        assertThat(first.get("ruleId").asText()).isEqualTo("HM-DEP-001");
        assertThat(first.at("/location/file").asText()).isEqualTo("pom.xml");
        assertThat(first.at("/location/startLine").asInt()).isEqualTo(12);

        assertThat(json.get("findings").get(1).has("location")).isFalse();
        assertThat(json.get("findings").get(2).get("ruleId").isNull()).isTrue();
    }

    @Test
    void wholeFileLocationOmitsLines() throws Exception {
        JsonNode loc = MAPPER.readTree(HygieneReportWriter.toJson(report(
                Finding.of(Severity.ERROR, "SensitiveFileValidator", "env", "HM-SEC-003", FindingLocation.file(".env"))
        ))).at("/findings/0/location");

        assertThat(loc.get("file").asText()).isEqualTo(".env");
        assertThat(loc.has("startLine")).isFalse();
    }

    @Test
    void messagesWithControlCharactersAreEscaped() throws Exception {
        String message = "line1\nline2 \"quoted\" back\\slash \u0001";
        JsonNode json = MAPPER.readTree(HygieneReportWriter.toJson(report(Finding.of(Severity.INFO, "V", message))));

        assertThat(json.at("/findings/0/message").asText()).isEqualTo(message);
    }

    @Test
    void writeCreatesBuildDirectory() throws Exception {
        File target = root.resolve("target").toFile();

        HygieneReportWriter.write(report(), target, new SystemStreamLog());

        assertThat(Files.readString(target.toPath().resolve(HygieneReportWriter.REPORT_FILENAME))).contains("\"passed\": true");
    }
}
