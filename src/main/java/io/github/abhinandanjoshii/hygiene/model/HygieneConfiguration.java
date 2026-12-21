package io.github.abhinandanjoshii.hygiene.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class HygieneConfiguration {
    private List<String> additionalScannedExtensions        = new ArrayList<>();
    private List<String> additionalSensitiveFilenames       = new ArrayList<>();
    private List<String> additionalSensitiveExtensions      = new ArrayList<>();
    private List<String> readmeCandidates                   = new ArrayList<>();
    private List<String> licenseCandidates                  = new ArrayList<>();
    private List<String> additionalSkipDirectories          = new ArrayList<>();
    private List<String> additionalRequiredGitignorePatterns = new ArrayList<>();
    private int todoThreshold = 20;
    private boolean validateCommits = false;
    private int commitCheckCount = 20;
    private List<String> allowedCommitTypes = new ArrayList<>();
    private boolean entropyDetection = true;
    private double entropyThreshold = 4.5;
    private boolean validateLicenses = false;
    private List<String> allowedLicenses = new ArrayList<>();
    private List<String> deniedLicenses = new ArrayList<>();
    private boolean checkVulnerabilities = false;
    private String osvApiUrl = "https://api.osv.dev";
    private int osvTimeoutSeconds = 30;
    private boolean baseline = false;
    private String baselineBranch = "main";
    private PolicyProfile profile = PolicyProfile.DEFAULT;
    private boolean validateSbom = false;

    public List<String> getAdditionalScannedExtensions() {
        return Collections.unmodifiableList(additionalScannedExtensions);
    }

    public List<String> getAdditionalSensitiveFilenames() {
        return Collections.unmodifiableList(additionalSensitiveFilenames);
    }

    public List<String> getAdditionalSensitiveExtensions() {
        return Collections.unmodifiableList(additionalSensitiveExtensions);
    }

    public List<String> getReadmeCandidates() {
        return Collections.unmodifiableList(readmeCandidates);
    }

    public List<String> getLicenseCandidates() {
        return Collections.unmodifiableList(licenseCandidates);
    }

    public List<String> getAdditionalSkipDirectories() {
        return Collections.unmodifiableList(additionalSkipDirectories);
    }

    public List<String> getAdditionalRequiredGitignorePatterns() {
        return Collections.unmodifiableList(additionalRequiredGitignorePatterns);
    }

    public int getTodoThreshold() {
        return todoThreshold;
    }

    public void setAdditionalScannedExtensions(List<String> v) {
        this.additionalScannedExtensions = v != null ? new ArrayList<>(v) : new ArrayList<>();
    }

    public void setAdditionalSensitiveFilenames(List<String> v) {
        this.additionalSensitiveFilenames = v != null ? new ArrayList<>(v) : new ArrayList<>();
    }

    public void setAdditionalSensitiveExtensions(List<String> v) {
        this.additionalSensitiveExtensions = v != null ? new ArrayList<>(v) : new ArrayList<>();
    }

    public void setReadmeCandidates(List<String> v) {
        this.readmeCandidates = v != null ? new ArrayList<>(v) : new ArrayList<>();
    }

    public void setLicenseCandidates(List<String> v) {
        this.licenseCandidates = v != null ? new ArrayList<>(v) : new ArrayList<>();
    }

    public void setAdditionalSkipDirectories(List<String> v) {
        this.additionalSkipDirectories = v != null ? new ArrayList<>(v) : new ArrayList<>();
    }

    public void setAdditionalRequiredGitignorePatterns(List<String> v) {
        this.additionalRequiredGitignorePatterns = v != null ? new ArrayList<>(v) : new ArrayList<>();
    }

    public void setTodoThreshold(int v) {
        this.todoThreshold = v;
    }

    public boolean isValidateCommits() {
        return validateCommits;
    }

    public void setValidateCommits(boolean v) {
        this.validateCommits = v;
    }

    public int getCommitCheckCount() {
        return commitCheckCount;
    }

    public void setCommitCheckCount(int v) {
        if (v < 1) throw new IllegalArgumentException("commitCheckCount must be >= 1, got: " + v);
        this.commitCheckCount = v;
    }

    public List<String> getAllowedCommitTypes() {
        return Collections.unmodifiableList(allowedCommitTypes);
    }

    public void setAllowedCommitTypes(List<String> v) {
        this.allowedCommitTypes = v != null ? new ArrayList<>(v) : new ArrayList<>();
    }

    public boolean isEntropyDetection() {
        return entropyDetection;
    }

    public void setEntropyDetection(boolean v) {
        this.entropyDetection = v;
    }

    public double getEntropyThreshold() {
        return entropyThreshold;
    }

    public void setEntropyThreshold(double v) {
        if (!(v > 0)) throw new IllegalArgumentException("entropyThreshold must be > 0, got: " + v);
        this.entropyThreshold = v;
    }

    public boolean isValidateLicenses() {
        return validateLicenses;
    }

    public void setValidateLicenses(boolean v) {
        this.validateLicenses = v;
    }

    public List<String> getAllowedLicenses() {
        return Collections.unmodifiableList(allowedLicenses);
    }

    public void setAllowedLicenses(List<String> v) {
        this.allowedLicenses = v != null ? new ArrayList<>(v) : new ArrayList<>();
    }

    public List<String> getDeniedLicenses() {
        return Collections.unmodifiableList(deniedLicenses);
    }

    public void setDeniedLicenses(List<String> v) {
        this.deniedLicenses = v != null ? new ArrayList<>(v) : new ArrayList<>();
    }

    public boolean isCheckVulnerabilities() {
        return checkVulnerabilities;
    }

    public void setCheckVulnerabilities(boolean v) {
        this.checkVulnerabilities = v;
    }

    public String getOsvApiUrl() {
        return osvApiUrl;
    }

    public void setOsvApiUrl(String v) {
        if (v == null || v.isBlank()) throw new IllegalArgumentException("osvApiUrl must not be blank");
        this.osvApiUrl = v.strip();
    }

    public int getOsvTimeoutSeconds() {
        return osvTimeoutSeconds;
    }

    public void setOsvTimeoutSeconds(int v) {
        if (v < 1) throw new IllegalArgumentException("osvTimeoutSeconds must be >= 1, got: " + v);
        this.osvTimeoutSeconds = v;
    }

    public boolean isBaseline() {
        return baseline;
    }

    public void setBaseline(boolean v) {
        this.baseline = v;
    }

    public String getBaselineBranch() {
        return baselineBranch;
    }

    public void setBaselineBranch(String v) {
        if (v == null || v.isBlank()) throw new IllegalArgumentException("baselineBranch must not be blank");
        this.baselineBranch = v.strip();
    }

    public PolicyProfile getProfile() {
        return profile;
    }

    public void setProfile(PolicyProfile v) {
        this.profile = v != null ? v : PolicyProfile.DEFAULT;
    }

    public boolean isValidateSbom() {
        return validateSbom;
    }

    public void setValidateSbom(boolean v) {
        this.validateSbom = v;
    }

    public static Set<String> merge(Set<String> defaults, List<String> additional) {
        if (additional == null || additional.isEmpty()) return defaults;
        Set<String> merged = new HashSet<>(defaults);
        merged.addAll(additional);
        return Collections.unmodifiableSet(merged);
    }

    public static List<String> overrideOrDefault(List<String> defaults, List<String> override) {
        if (override == null || override.isEmpty()) return defaults;
        return Collections.unmodifiableList(override);
    }
}
