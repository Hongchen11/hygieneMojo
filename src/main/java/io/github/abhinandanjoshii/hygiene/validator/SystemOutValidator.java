package io.github.abhinandanjoshii.hygiene.validator;

import io.github.abhinandanjoshii.hygiene.model.Finding;
import io.github.abhinandanjoshii.hygiene.model.FindingLocation;
import io.github.abhinandanjoshii.hygiene.model.Severity;
import io.github.abhinandanjoshii.hygiene.model.ValidationContext;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class SystemOutValidator implements HygieneValidator{

    private static final Set<String> SCANNED_EXTENSIONS = Set.of(".java");

    // require the call parens so the names inside string literals don't count
    private static final Pattern CONSOLE_CALL = Pattern.compile(
            "System\\s*\\.\\s*(out|err)\\s*\\.\\s*(print|println|printf|format)\\s*\\("
                    + "|\\.\\s*printStackTrace\\s*\\(\\s*\\)");

    @Override
    public ValidationScope scope() {
        return ValidationScope.ROOT_ONLY;
    }

    @Override
    public List<Finding> validate(ValidationContext context) {
        if (!context.getConfiguration().isCheckSystemOut()) return List.of();

        List<Finding> findings = new ArrayList<>();
        scanDirectory(context.getProjectRoot(), context.getProjectRoot(), findings, context);
        return List.copyOf(findings);
    }

    private void scanDirectory(File projectRoot, File directory, List<Finding> findings, ValidationContext context) {
        File[] entries = ValidatorFileUtils.listWithoutLinks(directory);
        if (entries == null) return;

        for(File entry : entries){
            if(entry.isDirectory()){
                if(ValidatorFileUtils.shouldSkipDirectory(entry, context)) continue;
                if (ValidatorFileUtils.isTestSourceDirectory(projectRoot, entry)) continue;
                scanDirectory(projectRoot, entry, findings, context);
            } else if (ValidatorFileUtils.hasExtension(entry.getName(), SCANNED_EXTENSIONS)){
                scanFile(projectRoot, entry, findings);
            }
        }
    }

    private void scanFile(File projectRoot, File file, List<Finding> findings){
        List<String> lines = ValidatorFileUtils.readLinesSilently(file);

        for(int i = 0 ; i < lines.size(); i++){
            String trimmed = lines.get(i).trim();
            if(isComment(trimmed)) continue;

            Matcher m = CONSOLE_CALL.matcher(trimmed);
            if (m.find()) {
                String call = m.group().replaceAll("\\s+", "");
                findings.add(Finding.of(Severity.WARNING,
                        getClass().getSimpleName(),
                        "Console output call detected: "
                                + file.getAbsolutePath() + ":" + (i + 1)
                                + " — '" + call + "' should be replaced with a logger.",
                        "HM-SRC-002",
                        FindingLocation.at(ValidatorFileUtils.relativePath(projectRoot, file), i + 1)
                ));
            }
        }
    }

    private static boolean isComment(String trimmed){
        return trimmed.startsWith("//")
                || trimmed.startsWith("*")
                || trimmed.startsWith("/*")
                || trimmed.startsWith("<!--");
    }
}
