package io.github.hygienelabs.hygiene.report;

import io.github.hygienelabs.hygiene.json.Json;
import io.github.hygienelabs.hygiene.model.Finding;
import io.github.hygienelabs.hygiene.model.FindingLocation;
import org.apache.maven.plugin.logging.Log;

import java.io.File;
import java.io.IOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

public final class HygieneReportWriter {
    public static final String REPORT_FILENAME = "hygiene-report.json";

    private HygieneReportWriter() {}

    public static void write(HygieneReport report, File buildDirectory, Log log) {
        if (!buildDirectory.exists()) {
            buildDirectory.mkdirs();
        }

        File outputFile = new File(buildDirectory, REPORT_FILENAME);

        try (Writer writer = Files.newBufferedWriter(outputFile.toPath(), StandardCharsets.UTF_8)) {
            writer.write(toJson(report));
            String message = "HygieneMojo: report written to " + outputFile.getAbsolutePath();
            if (report.getFindings().isEmpty()) {
                log.debug(message);
            } else {
                log.info(message);
            }
        } catch (IOException e) {
            log.warn("HygieneMojo: could not write hygiene report — " + e.getMessage());
        }
    }

    static String toJson(HygieneReport report) {
        StringBuilder sb = new StringBuilder();
        sb.append("{\n");

        sb.append("  \"project\": ").append(Json.quote(
                report.getProjectGroupId() + ":"
                        + report.getProjectArtifactId() + ":"
                        + report.getProjectVersion())).append(",\n");

        sb.append("  \"timestamp\": ").append(Json.quote(report.getTimestamp().toString())).append(",\n");
        sb.append("  \"passed\": ").append(report.isPassed()).append(",\n");

        sb.append("  \"summary\": {\n");
        sb.append("    \"errors\": ").append(report.getErrorCount()).append(",\n");
        sb.append("    \"warnings\": ").append(report.getWarningCount()).append(",\n");
        sb.append("    \"infos\": ").append(report.getInfoCount()).append("\n");
        sb.append("  },\n");

        sb.append("  \"findings\": [");
        if (report.getFindings().isEmpty()) {
            sb.append("]");
        } else {
            sb.append("\n");
            for (int i = 0; i < report.getFindings().size(); i++) {
                Finding f = report.getFindings().get(i);
                sb.append("    {\n");
                sb.append("      \"severity\": ").append(Json.quote(f.severity().name())).append(",\n");
                sb.append("      \"validator\": ").append(Json.quote(f.validatorName())).append(",\n");
                sb.append("      \"ruleId\": ").append(Json.quote(f.ruleId())).append(",\n");
                sb.append("      \"message\": ").append(Json.quote(f.message()));
                FindingLocation loc = f.location();
                if (loc != null) {
                    sb.append(",\n      \"location\": {\"file\": ").append(Json.quote(loc.filePath()));
                    if (loc.hasRegion()) {
                        sb.append(", \"startLine\": ").append(loc.startLine())
                          .append(", \"endLine\": ").append(loc.endLine());
                    }
                    sb.append("}");
                }
                sb.append("\n    }");
                if (i < report.getFindings().size() - 1) sb.append(",");
                sb.append("\n");
            }
            sb.append("  ]");
        }

        sb.append("\n}");
        return sb.toString();
    }
}
