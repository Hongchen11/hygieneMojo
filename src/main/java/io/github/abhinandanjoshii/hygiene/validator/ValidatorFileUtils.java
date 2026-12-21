package io.github.abhinandanjoshii.hygiene.validator;

import io.github.abhinandanjoshii.hygiene.model.ValidationContext;

import java.io.File;
import java.io.IOException;
import java.nio.charset.MalformedInputException;
import java.nio.file.Files;
import java.util.Collections;
import java.util.List;
import java.util.Set;

public final class ValidatorFileUtils {
    static final Set<String> DEFAULT_SKIP_DIRS = Set.of(
            "target",
            ".git",
            ".idea",
            ".mvn",
            "node_modules"
    );

    private ValidatorFileUtils() {}

    static boolean shouldSkipDirectory(File dir, ValidationContext context) {
        return shouldSkipDirectory(dir.getName(), context.getConfiguration().getAdditionalSkipDirectories());
    }

    public static boolean shouldSkipDirectory(String dirName, List<String> additionalSkips) {
        return DEFAULT_SKIP_DIRS.contains(dirName)
                || (additionalSkips != null && additionalSkips.contains(dirName));
    }

    public static boolean hasExtension(String fileName, Set<String> extensions) {
        for (String ext : extensions) {
            if (fileName.endsWith(ext)) return true;
        }
        return false;
    }

    public static String relativePath(File root, File file) {
        if (root == null) return file.getPath().replace(File.separatorChar, '/');
        return root.toPath().toAbsolutePath().normalize()
                .relativize(file.toPath().toAbsolutePath().normalize())
                .toString()
                .replace(File.separatorChar, '/');
    }

    // src/test at any depth so module test dirs are skipped when scanning from the reactor root
    static boolean isTestSourceDirectory(File projectRoot, File directory) {
        String rel = "/" + relativePath(projectRoot, directory) + "/";
        return rel.contains("/src/test/");
    }

    public static List<String> readLinesSilently(File file) {
        try {
            return Files.readAllLines(file.toPath());
        } catch (MalformedInputException e) {
            return Collections.emptyList();
        } catch (IOException e) {
            return Collections.emptyList();
        }
    }

    static List<String> readGitignoreLines(File projectRoot) {
        File gitignore = new File(projectRoot, ".gitignore");
        if (!gitignore.exists() || !gitignore.isFile()) {
            return Collections.emptyList();
        }
        return readLinesSilently(gitignore);
    }
}
