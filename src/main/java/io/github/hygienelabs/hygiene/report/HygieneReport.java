package io.github.hygienelabs.hygiene.report;

import io.github.hygienelabs.hygiene.model.Finding;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

public final class HygieneReport {
    private final String projectGroupId;
    private final String projectArtifactId;
    private final String projectVersion;
    private final Instant timestamp;
    private final List<Finding> findings;
    private final long errorCount;
    private final long warningCount;
    private final long infoCount;
    private final boolean passed;

    public HygieneReport(String projectGroupId,
                         String projectArtifactId,
                         String projectVersion,
                         Instant timestamp,
                         List<Finding> findings) {
        this(projectGroupId, projectArtifactId, projectVersion, timestamp, findings, false);
    }

    /**
     * @param failOnWarning when true, a warning also makes the report not passed, as it fails the build
     */
    public HygieneReport(String projectGroupId,
                         String projectArtifactId,
                         String projectVersion,
                         Instant timestamp,
                         List<Finding> findings,
                         boolean failOnWarning) {
        this.projectGroupId    = Objects.requireNonNull(projectGroupId);
        this.projectArtifactId = Objects.requireNonNull(projectArtifactId);
        this.projectVersion    = Objects.requireNonNull(projectVersion);
        this.timestamp         = Objects.requireNonNull(timestamp);
        this.findings          = List.copyOf(Objects.requireNonNull(findings));
        this.errorCount   = findings.stream().filter(f -> f.severity().name().equals("ERROR")).count();
        this.warningCount = findings.stream().filter(f -> f.severity().name().equals("WARNING")).count();
        this.infoCount    = findings.stream().filter(f -> f.severity().name().equals("INFO")).count();
        this.passed       = errorCount == 0 && !(failOnWarning && warningCount > 0);
    }

    public String getProjectGroupId()    { return projectGroupId; }
    public String getProjectArtifactId() { return projectArtifactId; }
    public String getProjectVersion()    { return projectVersion; }
    public Instant getTimestamp()        { return timestamp; }
    public List<Finding> getFindings()   { return findings; }
    public long getErrorCount()          { return errorCount; }
    public long getWarningCount()        { return warningCount; }
    public long getInfoCount()           { return infoCount; }
    public boolean isPassed()            { return passed; }
}
