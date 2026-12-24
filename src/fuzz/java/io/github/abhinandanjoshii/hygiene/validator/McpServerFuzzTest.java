package io.github.abhinandanjoshii.hygiene.validator;

import com.code_intelligence.jazzer.api.FuzzedDataProvider;
import com.code_intelligence.jazzer.junit.FuzzTest;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class McpServerFuzzTest {

    private static final String HIDDEN = "hunter2hunter2";

    // the message ends up in build logs, which more people can read than the code
    @FuzzTest(maxDuration = "2m")
    void neverPrintsPassword(FuzzedDataProvider data) {
        String before = data.consumeString(40);
        String after = data.consumeRemainingAsString();
        if (before.endsWith("npm")) return;

        assertThat(McpServer.printable(before + ":" + HIDDEN + "@" + after)).doesNotContain(HIDDEN);
    }

    @FuzzTest(maxDuration = "2m")
    void takesAnyCommand(FuzzedDataProvider data) {
        String command = data.pickValue(List.of("npx ", "uvx ", "docker run ", "cmd /c npx ", ""));
        McpServer.unpinned(command + data.consumeString(100), List.of(data.consumeRemainingAsString().split(" ")));
    }
}
