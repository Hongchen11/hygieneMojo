package io.github.hygienelabs.hygiene.model;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

class PackageDependenciesTest {

    @Test
    void modelDoesNotUseReportOrValidator() throws IOException {
        Path model = Path.of("src/main/java/io/github/hygienelabs/hygiene/model");

        List<String> imports = new ArrayList<>();
        try (Stream<Path> paths = Files.walk(model)) {
            for (Path file : paths.filter(p -> p.toString().endsWith(".java")).toList()) {
                Files.readAllLines(file).stream()
                    .filter(line -> line.startsWith("import "))
                    .forEach(imports::add);
            }
        }

        assertThat(imports)
            .isNotEmpty()
            .noneMatch(line -> line.contains(".hygiene.report.")
                || line.contains(".hygiene.validator."));
    }
}
