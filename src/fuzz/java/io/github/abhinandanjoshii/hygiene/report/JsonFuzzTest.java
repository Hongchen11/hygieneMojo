package io.github.abhinandanjoshii.hygiene.report;

import com.code_intelligence.jazzer.api.FuzzedDataProvider;
import com.code_intelligence.jazzer.junit.FuzzTest;

import static org.assertj.core.api.Assertions.assertThat;

class JsonFuzzTest {

    // the files of other tools can be broken in any way, callers only expect this one exception
    @FuzzTest(maxDuration = "2m")
    void readsOrRejects(FuzzedDataProvider data) {
        try {
            JsonReader.parse(data.consumeRemainingAsString());
        } catch (IllegalStateException e) {
            assertThat(e).hasMessageStartingWith("invalid json at ");
        }
    }

    // a message holds parts of the scanned files, and must not break the report
    @FuzzTest(maxDuration = "2m")
    void readsWhatTheReportsWrite(FuzzedDataProvider data) {
        String text = data.consumeRemainingAsString();
        assertThat(JsonReader.parse(Json.quote(text))).isEqualTo(text);
    }
}
