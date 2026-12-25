package io.github.hygienelabs.hygiene.report;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JsonReaderTest {

    @Test
    void skipsAByteOrderMarkAtTheStart() {
        assertThat(JsonReader.parseObject("\uFEFF{\"waivers\":[]}")).containsEntry("waivers", List.of());
    }

    @Test
    void stillRejectsAByteOrderMarkInsideTheText() {
        assertThatThrownBy(() -> JsonReader.parse("{\"a\":\uFEFF1}")).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void readsScalars() {
        assertThat(JsonReader.parse(" \"a\" ")).isEqualTo("a");
        assertThat(JsonReader.parse("true")).isEqualTo(true);
        assertThat(JsonReader.parse("false")).isEqualTo(false);
        assertThat(JsonReader.parse("null")).isNull();
        assertThat(JsonReader.parse("-42")).isEqualTo(-42L);
        assertThat(JsonReader.parse("0")).isEqualTo(0L);
        assertThat(JsonReader.parse("-0.5")).isEqualTo(-0.5);
        assertThat(JsonReader.parse("1.5e3")).isEqualTo(1500.0);
        assertThat(JsonReader.parse("2E+2")).isEqualTo(200.0);
        assertThat(JsonReader.parse("123456789012345678901234567890")).isEqualTo(1.2345678901234568e29);
    }

    @Test
    void readsNestedStructures() {
        Map<String, Object> value = JsonReader.parseObject("""
                {"results": [ {"vulns": [{"id": "X-1"}, {"id": "X-2"}]}, {} ], "empty": [], "n": null}
                """);

        assertThat(value.get("results")).isEqualTo(List.of(
                Map.of("vulns", List.of(Map.of("id", "X-1"), Map.of("id", "X-2"))), Map.of()));
        assertThat(value.get("empty")).isEqualTo(List.of());
        assertThat(value).containsEntry("n", null);
    }

    @Test
    void readsEscapes() {
        assertThat(JsonReader.parse("\"\\\"\\\\\\/\\b\\f\\n\\r\\t\\u00e9\"")).isEqualTo("\"\\/\b\f\n\r\t\u00e9");
    }

    @Test
    void readsBackWhatTheWriterQuotes() {
        String text = "line\n\"quoted\" \\ tab\t \u0001 \u2014";
        assertThat(JsonReader.parse(Json.quote(text))).isEqualTo(text);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "{", "[1,", "[1 2]", "{\"a\"}", "{\"a\":1,}", "{a:1}", "\"open", "\"\\", "\"\\x\"",
            "\"\\u12\"", "\"\\u12zz\"", "tru", "nul", "-", "1-2", "01", "-01", "+1", "1.", ".5", "1e", "1e+", "<html>", "{} {}"})
    void malformedInputIsRejected(String json) {
        assertThatThrownBy(() -> JsonReader.parse(json)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void extremeNestingIsRejectedInsteadOfOverflowingTheStack() {
        assertThatThrownBy(() -> JsonReader.parse("[".repeat(100_000)))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("nested too deeply");
    }

    @Test
    void parseObjectRejectsOtherValues() {
        assertThatThrownBy(() -> JsonReader.parseObject("[]")).isInstanceOf(IllegalStateException.class);
    }
}
