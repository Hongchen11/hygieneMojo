package io.github.abhinandanjoshii.hygiene.model;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FindingTest {

    @Test
    void threeArgFactoryLeavesRuleIdAndLocationEmpty() {
        Finding f = Finding.of(Severity.WARNING, "SomeValidator", "something is off");

        assertThat(f.ruleId()).isNull();
        assertThat(f.location()).isNull();
    }

    @Test
    void fourArgFactorySetsRuleId() {
        Finding f = Finding.of(Severity.ERROR, "SomeValidator", "bad", "HM-DEP-001");

        assertThat(f.ruleId()).isEqualTo("HM-DEP-001");
        assertThat(f.location()).isNull();
    }

    @Test
    void fiveArgFactorySetsLocation() {
        FindingLocation loc = FindingLocation.at("pom.xml", 7);
        Finding f = Finding.of(Severity.INFO, "SomeValidator", "fyi", "HM-BLD-001", loc);

        assertThat(f.location()).isEqualTo(loc);
    }

    @Test
    void logLineWithoutRuleId() {
        assertThat(Finding.of(Severity.INFO, "V", "msg").toLogLine()).isEqualTo("[V] msg");
    }

    @Test
    void logLineIncludesRuleId() {
        assertThat(Finding.of(Severity.INFO, "V", "msg", "HM-SRC-003").toLogLine())
                .isEqualTo("[HM-SRC-003 V] msg");
    }

    @Test
    void rejectsNullRequiredFields() {
        assertThatThrownBy(() -> Finding.of(null, "V", "m")).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> Finding.of(Severity.INFO, null, "m")).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> Finding.of(Severity.INFO, "V", null)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void rejectsBlankFields() {
        assertThatThrownBy(() -> Finding.of(Severity.INFO, " ", "m")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Finding.of(Severity.INFO, "V", "")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Finding.of(Severity.INFO, "V", "m", " ")).isInstanceOf(IllegalArgumentException.class);
    }
}
