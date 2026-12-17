package io.github.abhinandanjoshii.hygiene.model;

public record FindingLocation(String filePath, int startLine, int endLine) {

    public FindingLocation {
        if (filePath == null || filePath.isBlank()) {
            throw new IllegalArgumentException("filePath must not be blank");
        }
        filePath = filePath.replace('\\', '/');
        if (startLine < 0) throw new IllegalArgumentException("startLine must be >= 0");
        // line 0 means the finding is about the whole file
        if (startLine == 0 && endLine != 0) {
            throw new IllegalArgumentException("endLine must be 0 when startLine is 0");
        }
        if (endLine < startLine) throw new IllegalArgumentException("endLine must be >= startLine");
    }

    public static FindingLocation file(String filePath) {
        return new FindingLocation(filePath, 0, 0);
    }

    public static FindingLocation at(String filePath, int line) {
        return new FindingLocation(filePath, line, line);
    }

    public static FindingLocation range(String filePath, int startLine, int endLine) {
        return new FindingLocation(filePath, startLine, endLine);
    }

    public boolean hasRegion() {
        return startLine > 0;
    }
}
