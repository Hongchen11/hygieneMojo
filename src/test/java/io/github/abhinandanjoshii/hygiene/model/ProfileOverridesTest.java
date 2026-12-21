package io.github.abhinandanjoshii.hygiene.model;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ProfileOverridesTest {

    private static final FindingLocation LOCATION = FindingLocation.at("pom.xml", 3);

    private static final List<Finding> FINDINGS = List.of(
            Finding.of(Severity.INFO, "TodoCommentValidator", "todo", "HM-SRC-003"),
            Finding.of(Severity.WARNING, "LicenseComplianceValidator", "license", "HM-LIC-001", LOCATION),
            Finding.of(Severity.ERROR, "HardcodedSecretValidator", "secret", "HM-SEC-001"),
            Finding.of(Severity.ERROR, "Custom", "no rule id"));

    private static List<Severity> severities(PolicyProfile profile) {
        return ProfileOverrides.apply(FINDINGS, profile).stream().map(Finding::severity).toList();
    }

    @Test
    void defaultChangesNothing() {
        assertThat(ProfileOverrides.apply(FINDINGS, PolicyProfile.DEFAULT)).isEqualTo(FINDINGS);
    }

    @Test
    void strictRaisesOneLevel() {
        assertThat(severities(PolicyProfile.STRICT))
                .containsExactly(Severity.WARNING, Severity.ERROR, Severity.ERROR, Severity.ERROR);
    }

    @Test
    void relaxedLowersOneLevel() {
        assertThat(severities(PolicyProfile.RELAXED))
                .containsExactly(Severity.INFO, Severity.INFO, Severity.WARNING, Severity.WARNING);
    }

    @Test
    void remappingKeepsEverythingElse() {
        assertThat(ProfileOverrides.apply(FINDINGS, PolicyProfile.STRICT).get(1)).isEqualTo(
                Finding.of(Severity.ERROR, "LicenseComplianceValidator", "license", "HM-LIC-001", LOCATION));
    }

    @Test
    void securityOnlyKeepsSecurityRulesAtTheirSeverity() {
        assertThat(ProfileOverrides.apply(FINDINGS, PolicyProfile.SECURITY_ONLY))
                .containsExactly(FINDINGS.get(1), FINDINGS.get(2));
    }

    @Test
    void parsesNamesLeniently() {
        assertThat(PolicyProfile.parse(null)).isEqualTo(PolicyProfile.DEFAULT);
        assertThat(PolicyProfile.parse(" ")).isEqualTo(PolicyProfile.DEFAULT);
        assertThat(PolicyProfile.parse("strict")).isEqualTo(PolicyProfile.STRICT);
        assertThat(PolicyProfile.parse("security-only")).isEqualTo(PolicyProfile.SECURITY_ONLY);
        assertThatThrownBy(() -> PolicyProfile.parse("lax"))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("lax").hasMessageContaining("RELAXED");
    }
}
