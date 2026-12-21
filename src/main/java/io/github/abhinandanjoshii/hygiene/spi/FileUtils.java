package io.github.abhinandanjoshii.hygiene.spi;

import io.github.abhinandanjoshii.hygiene.validator.ValidatorFileUtils;

import java.io.File;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

// the supported file helpers for rule authors, ValidatorFileUtils itself may change
public final class FileUtils {

    private FileUtils() {}

    public static boolean shouldSkipDirectory(String dirName, List<String> additionalSkips) {
        return ValidatorFileUtils.shouldSkipDirectory(dirName, additionalSkips);
    }

    public static boolean hasExtension(Path path, String... extensions) {
        Path name = path.getFileName();
        return name != null && ValidatorFileUtils.hasExtension(name.toString(), Set.of(extensions));
    }

    public static List<String> readLinesSilently(File file) {
        return ValidatorFileUtils.readLinesSilently(file);
    }

    public static String relativePath(File root, File file) {
        return ValidatorFileUtils.relativePath(root, file);
    }
}
