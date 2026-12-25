package io.github.hygienelabs.hygiene;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public final class TestGit {

    private TestGit() {}

    public static void init(Path root) throws Exception {
        git(root, "init", "-q", "-b", "main");
    }

    public static void commitAll(Path root) throws Exception {
        git(root, "add", "-A");
        commit(root, "test");
    }

    // also without any change
    public static void commit(Path root, String message) throws Exception {
        // independent of the developer's own git identity, hooks and signing setup
        git(root, "-c", "user.name=test", "-c", "user.email=test@example.com", "-c", "commit.gpgsign=false",
                "-c", "core.hooksPath=/dev/null", "commit", "-q", "--allow-empty", "-m", message);
    }

    public static void git(Path root, String... args) throws Exception {
        List<String> command = new ArrayList<>(List.of("git"));
        command.addAll(List.of(args));
        Process process = new ProcessBuilder(command).directory(root.toFile()).redirectErrorStream(true).start();
        String output = new String(process.getInputStream().readAllBytes());
        if (process.waitFor() != 0) throw new IllegalStateException(command + " failed: " + output);
    }
}
