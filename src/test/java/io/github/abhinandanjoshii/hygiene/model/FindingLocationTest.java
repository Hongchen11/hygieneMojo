package io.github.abhinandanjoshii.hygiene.model;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FindingLocationTest {

    @Test
    void atCreatesSingleLineRegion() {
        FindingLocation loc = FindingLocation.at("src/main/App.java", 42);

        assertThat(loc.filePath()).isEqualTo("src/main/App.java");
        assertThat(loc.startLine()).isEqualTo(42);
        assertThat(loc.endLine()).isEqualTo(42);
        assertThat(loc.hasRegion()).isTrue();
    }

    @Test
    void rangeKeepsBothLines() {
        FindingLocation loc = FindingLocation.range("pom.xml", 10, 14);

        assertThat(loc.startLine()).isEqualTo(10);
        assertThat(loc.endLine()).isEqualTo(14);
    }

    @Test
    void fileHasNoRegion() {
        FindingLocation loc = FindingLocation.file(".env");

        assertThat(loc.hasRegion()).isFalse();
        assertThat(loc.startLine()).isZero();
    }

    @Test
    void backslashesAreNormalized() {
        assertThat(FindingLocation.at("src\\main\\App.java", 1).filePath())
                .isEqualTo("src/main/App.java");
    }

    @Test
    void rejectsBlankPath() {
        assertThatThrownBy(() -> FindingLocation.at(" ", 1))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> FindingLocation.at(null, 1))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsNegativeStartLine() {
        assertThatThrownBy(() -> FindingLocation.at("a.txt", -1))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsEndBeforeStart() {
        assertThatThrownBy(() -> FindingLocation.range("a.txt", 5, 4))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsEndLineWithoutStartLine() {
        assertThatThrownBy(() -> new FindingLocation("a.txt", 0, 3))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
