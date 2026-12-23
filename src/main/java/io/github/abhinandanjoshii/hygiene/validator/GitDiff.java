package io.github.abhinandanjoshii.hygiene.validator;

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;

public final class GitDiff {

    private GitDiff() {}

    // absolute paths of files that differ from the merge base, uncommitted and untracked ones included
    // empty optional means git could not tell, which is not the same as nothing changed
    public static Optional<Set<Path>> changedFiles(File projectRoot, String baselineBranch) {
        try {
            String topLevel = Commands.gitOutput(projectRoot, "rev-parse", "--show-toplevel");
            if (topLevel == null) return Optional.empty();
            Path root = Path.of(topLevel.strip()).toRealPath();

            String base = Commands.gitOutput(projectRoot, "merge-base", baselineBranch, "HEAD");
            // a ci checkout usually has only the remote-tracking branch
            if (base == null) base = Commands.gitOutput(projectRoot, "merge-base", "origin/" + baselineBranch, "HEAD");
            if (base == null) return Optional.empty();

            String diff = Commands.gitOutput(root.toFile(), "diff", "--name-only", "-z", "--diff-filter=ACMRT", base.strip());
            String untracked = Commands.gitOutput(root.toFile(), "ls-files", "--others", "--exclude-standard", "-z");
            if (diff == null || untracked == null) return Optional.empty();

            Set<Path> changed = new HashSet<>();
            for (String path : (diff + untracked).split("\0")) {
                if (!path.isEmpty()) changed.add(root.resolve(path).normalize());
            }
            return Optional.of(changed);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Optional.empty();
        } catch (IOException e) {
            return Optional.empty();
        }
    }
}
