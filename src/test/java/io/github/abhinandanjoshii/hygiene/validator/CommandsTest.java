package io.github.abhinandanjoshii.hygiene.validator;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

@DisabledOnOs(OS.WINDOWS)
class CommandsTest {

    private static ProcessBuilder sh(String script) {
        return new ProcessBuilder("sh", "-c", script);
    }

    @Test
    void returnsExitCodeAndOutput() throws Exception {
        assertThat(Commands.run(sh("echo hi; exit 3"), Commands.TIMEOUT))
                .contains(new Commands.Result(3, "hi\n"));
    }

    @Test
    void readsMoreOutputThanAPipeHolds() throws Exception {
        assertThat(Commands.run(sh("head -c 1000000 /dev/zero"), Commands.TIMEOUT).orElseThrow().output())
                .hasSize(1_000_000);
    }

    @Test
    @Timeout(10)
    void givesUpOnAProcessThatKeepsItsOutputOpen() throws Exception {
        assertThat(Commands.run(sh("echo partial; exec sleep 60"), Duration.ofMillis(200))).isEmpty();
    }

    @Test
    @Timeout(10)
    void givesUpOnAProcessThatOnlyClosesItsOutput() throws Exception {
        assertThat(Commands.run(sh("exec >&-; exec sleep 60"), Duration.ofMillis(200))).isEmpty();
    }
}
