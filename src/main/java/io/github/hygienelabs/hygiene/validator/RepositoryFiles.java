package io.github.hygienelabs.hygiene.validator;

import io.github.hygienelabs.hygiene.model.ValidationContext;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.regex.Pattern;

// the files that are, or would be, committed. what git ignores can't leak through the repository
final class RepositoryFiles {

    private static final String MAVEN_DIRECTORY = ".mvn";

    // maven's directory, and the names that javascript, go and python use
    private static final Pattern TEST_SOURCE = Pattern.compile("(^|/)(src/test/|__tests__/|test_[^/]*\\.py$|conftest\\.py$)"
            + "|\\.(test|spec)\\.[jt]sx?$|_test\\.(go|py)$");

    private RepositoryFiles() {}

    // paths relative to the project root, with / and in a fixed order
    static List<String> list(ValidationContext context) {
        List<String> files = new ArrayList<>();
        walk(context, context.getProjectRoot(), "", ignored(context.getProjectRoot()), files);
        return files;
    }

    private static void walk(ValidationContext context, File directory, String prefix,
                             Predicate<String> ignored, List<String> files) {
        File[] entries = directory.listFiles();
        if (entries == null) return;
        Arrays.sort(entries);

        for (File entry : entries) {
            String path = prefix + entry.getName();
            // for git a link is one entry, also when it points to a directory
            if (!entry.isDirectory() || ValidatorFileUtils.isLink(entry)) {
                if (!ignored.test(path)) files.add(path);
            } else if (!isSkippedDirectory(path, context) && !ignored.test(path + "/")
                    && !ValidatorFileUtils.isOtherRepository(entry)) {
                walk(context, entry, path + "/", ignored, files);
            }
        }
    }

    // empty for a link, the text behind it is not in the repository
    static List<String> readLines(ValidationContext context, String path) {
        File file = new File(context.getProjectRoot(), path);
        return ValidatorFileUtils.isLink(file) ? List.of() : ValidatorFileUtils.readLinesSilently(file);
    }

    // .mvn is noise for the other checks, but jvm.config and maven.config can hold credentials.
    // path is the directory relative to the project root
    static boolean isSkippedDirectory(String path, ValidationContext context) {
        List<String> additional = context.getConfiguration().getAdditionalSkipDirectories();
        String name = ValidatorFileUtils.fileName(path);
        if (name.equals(MAVEN_DIRECTORY)
                || ValidatorFileUtils.isPackageNamedTarget(context.getProjectRoot(), path)) {
            return additional.contains(name);
        }
        return ValidatorFileUtils.shouldSkipDirectory(name, additional);
    }

    private static Predicate<String> ignored(File root) {
        Optional<GitFiles> git = GitFiles.of(root);
        if (git.isPresent()) return git.get().ignored()::contains;

        GitignorePatterns patterns = GitignorePatterns.parse(ValidatorFileUtils.readGitignoreLines(root));
        // a directory is covered by the check of the files in it
        return path -> !path.endsWith("/") && patterns.isIgnored(path);
    }

    // src/test at any depth, fixtures are full of fake credentials
    static boolean isTestSource(String path) {
        return TEST_SOURCE.matcher(path).find();
    }
}
