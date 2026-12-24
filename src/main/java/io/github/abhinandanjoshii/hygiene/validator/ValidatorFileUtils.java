package io.github.abhinandanjoshii.hygiene.validator;

import io.github.abhinandanjoshii.hygiene.model.ValidationContext;

import java.io.File;
import java.io.IOException;
import java.nio.charset.MalformedInputException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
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
    private static final String BUILD_DIRECTORY = "target";
    static final Set<String> SCRIPT_EXTENSIONS = Set.of(".js", ".mjs", ".cjs", ".jsx", ".ts", ".tsx");
    private static final int MAX_SCRIPT_LINE = 500;

    private ValidatorFileUtils() {}

    static boolean shouldSkipDirectory(File dir, ValidationContext context) {
        List<String> additional = context.getConfiguration().getAdditionalSkipDirectories();
        if (dir.getName().equals(BUILD_DIRECTORY)
                && isPackageNamedTarget(context.getProjectRoot(), relativePath(context.getProjectRoot(), dir))) {
            return additional != null && additional.contains(BUILD_DIRECTORY);
        }
        return shouldSkipDirectory(dir.getName(), additional);
    }

    // com/acme/target is a package. the build folder of a module has the pom next to it and is never inside src
    static boolean isPackageNamedTarget(File root, String relativeDir) {
        String[] parts = relativeDir.split("/");
        if (parts.length < 2 || !parts[parts.length - 1].equals(BUILD_DIRECTORY)) return false;

        boolean inSources = false;
        for (int i = 0; i < parts.length - 1; i++) {
            if (parts[i].equals("src")) inSources = true;
        }
        String parent = relativeDir.substring(0, relativeDir.length() - BUILD_DIRECTORY.length() - 1);
        return inSources && !new File(new File(root, parent), "pom.xml").isFile();
    }

    public static boolean shouldSkipDirectory(String dirName, List<String> additionalSkips) {
        return DEFAULT_SKIP_DIRS.contains(dirName)
                || (additionalSkips != null && additionalSkips.contains(dirName));
    }

    // git stores a link, not what it points to. that can be a parent directory, a device or a file of another project
    static boolean isLink(File file) {
        try {
            return Files.isSymbolicLink(file.toPath());
        } catch (InvalidPathException e) {
            // the machine's character set doesn't have the letters of this name
            return false;
        }
    }

    // null when the directory can't be read, like File.listFiles
    static File[] listWithoutLinks(File directory) {
        return directory.listFiles(entry -> !isLink(entry));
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

    // nobody writes lines like that, they come from a bundler or a minifier
    static boolean isBundledScript(String fileName, String line) {
        return fileName.endsWith(".min.js")
                || (line.length() > MAX_SCRIPT_LINE && hasExtension(fileName, SCRIPT_EXTENSIONS));
    }

    static String fileName(String path) {
        return path.substring(path.lastIndexOf('/') + 1);
    }

    static List<String> readGitignoreLines(File projectRoot) {
        File gitignore = new File(projectRoot, ".gitignore");
        if (!gitignore.exists() || !gitignore.isFile()) {
            return Collections.emptyList();
        }
        return readLinesSilently(gitignore);
    }
}
