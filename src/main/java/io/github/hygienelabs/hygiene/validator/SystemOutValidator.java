package io.github.hygienelabs.hygiene.validator;

import io.github.hygienelabs.hygiene.model.Finding;
import io.github.hygienelabs.hygiene.model.FindingLocation;
import io.github.hygienelabs.hygiene.model.Severity;
import io.github.hygienelabs.hygiene.model.ValidationContext;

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
        State state = State.CODE;

        for(int i = 0 ; i < lines.size(); i++){
            StringBuilder code = new StringBuilder();
            state = appendCode(lines.get(i), state, code);

            Matcher m = CONSOLE_CALL.matcher(code);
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

    private enum State { CODE, BLOCK_COMMENT, TEXT_BLOCK }

    // copies the line without its comments and returns the state for the next line
    private static State appendCode(String line, State state, StringBuilder code) {
        int i = 0;
        while (i < line.length()) {
            char c = line.charAt(i);
            if (state == State.BLOCK_COMMENT) {
                if (line.startsWith("*/", i)) {
                    state = State.CODE;
                    code.append(' ');
                    i += 2;
                } else {
                    i++;
                }
            } else if (line.startsWith("\"\"\"", i)) {
                state = state == State.TEXT_BLOCK ? State.CODE : State.TEXT_BLOCK;
                code.append("\"\"\"");
                i += 3;
            } else if (state == State.TEXT_BLOCK) {
                int end = Math.min(i + (c == '\\' ? 2 : 1), line.length());
                code.append(line, i, end);
                i = end;
            } else if (line.startsWith("//", i)) {
                break;
            } else if (line.startsWith("/*", i)) {
                state = State.BLOCK_COMMENT;
                i += 2;
            } else if (c == '"' || c == '\'') {
                int end = endOfLiteral(line, i);
                code.append(line, i, end);
                i = end;
            } else {
                code.append(c);
                i++;
            }
        }
        return state;
    }

    private static int endOfLiteral(String line, int start) {
        char quote = line.charAt(start);
        int i = start + 1;
        while (i < line.length()) {
            if (line.charAt(i) == '\\') {
                i += 2;
            } else if (line.charAt(i++) == quote) {
                return i;
            }
        }
        return line.length();
    }
}

