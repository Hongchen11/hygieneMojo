package io.github.abhinandanjoshii.hygiene.validator;

import java.util.Set;
import java.util.regex.Pattern;

// the files that tell ai coding agents what to do, by path relative to the project root
final class AgentFiles {

    private static final Set<String> INSTRUCTIONS = Set.of(
            "AGENTS.md", "CLAUDE.md", "GEMINI.md", "SKILL.md", "copilot-instructions.md",
            ".cursorrules", ".windsurfrules", ".clinerules");
    private static final Pattern INSTRUCTION_PATH = Pattern.compile(
            "(?:.*/)?(?:\\.(?:cursor|windsurf|claude|clinerules)/.*\\.mdc?|\\.github/(?:instructions|prompts)/.*\\.md)");

    private AgentFiles() {}

    static boolean isInstruction(String path) {
        return INSTRUCTIONS.contains(ValidatorFileUtils.fileName(path)) || INSTRUCTION_PATH.matcher(path).matches();
    }

    static boolean isMcpConfig(String path) {
        String name = ValidatorFileUtils.fileName(path);
        return name.equals(".mcp.json") || name.equals("mcp.json") || ("/" + path).endsWith("/.gemini/settings.json");
    }

    static boolean isClaudeSettings(String path) {
        return ("/" + path).endsWith("/.claude/settings.json") || ("/" + path).endsWith("/.claude/settings.local.json");
    }
}
