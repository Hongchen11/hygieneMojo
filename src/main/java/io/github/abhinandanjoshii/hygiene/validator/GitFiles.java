package io.github.abhinandanjoshii.hygiene.validator;

import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.Optional;
import java.util.Set;

// what git knows about the files below a directory, paths are relative to it and use /
record GitFiles(Set<String> tracked, Set<String> untracked) {

    // empty when git can't answer, ignored files are in neither set
    static Optional<GitFiles> of(File directory) {
        try {
            String tracked = Commands.gitOutput(directory, "ls-files", "-z");
            String untracked = Commands.gitOutput(directory, "ls-files", "--others", "--exclude-standard", "-z");
            if (tracked == null || untracked == null) return Optional.empty();

            // a project unpacked into an ignored directory of another repository is not part of that repository
            if (tracked.isEmpty() && Commands.gitOutput(directory, "check-ignore", "-q", ".") != null) {
                return Optional.empty();
            }
            return Optional.of(new GitFiles(paths(tracked), paths(untracked)));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Optional.empty();
        } catch (IOException e) {
            return Optional.empty();
        }
    }

    private static Set<String> paths(String output) {
        return output.isEmpty() ? Set.of() : Set.copyOf(List.of(output.split("\0")));
    }
}
