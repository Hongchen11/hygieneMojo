package io.github.abhinandanjoshii.hygiene.model;

import org.apache.maven.project.MavenProject;

import java.io.File;
import java.util.Objects;

public final class ValidationContext {
    private final MavenProject       project;
    private final int                maxFileSizeMb;
    private final HygieneConfiguration configuration;
    private final boolean executionRoot;

    private ValidationContext(Builder builder) {
        this.project       = Objects.requireNonNull(builder.project,        "project must not be null");
        this.maxFileSizeMb = builder.maxFileSizeMb;
        this.configuration = Objects.requireNonNull(builder.configuration,  "configuration must not be null");
        this.executionRoot = builder.executionRoot;
    }

    public MavenProject getProject() {
        return project;
    }

    public File getProjectRoot() {
        return project.getBasedir();
    }

    public int getMaxFileSizeMb() {
        return maxFileSizeMb;
    }

    public HygieneConfiguration getConfiguration() {
        return configuration;
    }

    public boolean isExecutionRoot() {
        return executionRoot;
    }

    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {
        private MavenProject         project;
        private int                  maxFileSizeMb = 10;
        private HygieneConfiguration configuration = new HygieneConfiguration();
        private boolean              executionRoot = true;

        private Builder() {}

        public Builder project(MavenProject project) {
            this.project = project;
            return this;
        }

        public Builder maxFileSizeMb(int maxFileSizeMb) {
            if (maxFileSizeMb <= 0) {
                throw new IllegalArgumentException(
                        "maxFileSizeMb must be positive, got: " + maxFileSizeMb);
            }
            this.maxFileSizeMb = maxFileSizeMb;
            return this;
        }

        public Builder configuration(HygieneConfiguration configuration) {
            this.configuration = Objects.requireNonNull(configuration);
            return this;
        }

        public Builder executionRoot(boolean executionRoot) {
            this.executionRoot = executionRoot;
            return this;
        }

        public ValidationContext build() {
            return new ValidationContext(this);
        }
    }
}
