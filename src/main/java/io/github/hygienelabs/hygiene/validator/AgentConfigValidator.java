package io.github.hygienelabs.hygiene.validator;

import io.github.hygienelabs.hygiene.model.Finding;
import io.github.hygienelabs.hygiene.model.FindingLocation;
import io.github.hygienelabs.hygiene.model.Severity;
import io.github.hygienelabs.hygiene.model.ValidationContext;
import io.github.hygienelabs.hygiene.report.JsonReader;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

// committed settings of ai coding agents, they take effect for everyone who opens the repository
public final class AgentConfigValidator implements HygieneValidator {

    static final String UNPINNED_SERVER = "HM-AI-001";
    static final String CREDENTIAL = "HM-AI-002";
    static final String UNRESTRICTED = "HM-AI-003";
    static final String LOCAL_PATH = "HM-AI-004";

    private static final Pattern CREDENTIAL_NAME = Pattern.compile(
            "(?i).*(token|secret|passwo?r?d|pwd|api[_-]?key|access[_-]?key|private[_-]?key|credential|authorization).*");
    // these say where or which, and not what
    private static final Pattern REFERENCE_NAME = Pattern.compile("(?i).*[_-](file|path|dir|url|uri|name|id|type)");
    private static final Pattern AUTH_SCHEME = Pattern.compile("(?i)^(bearer|basic|token)\\s+");
    private static final Pattern NOT_A_SECRET = Pattern.compile("(?i)[\\d.]+|true|false|[/~.$<{].*|https?://.*");

    private static final Set<String> EVERY_COMMAND = Set.of("Bash", "Bash(*)", "Bash(:*)");

    private static final Pattern HOME = Pattern.compile("(?:/Users/|/home/|[A-Za-z]:\\\\{1,2}Users\\\\{1,2})([\\w.-]+)");
    private static final Set<String> NOBODY = Set.of(
            "user", "username", "you", "me", "name", "your-name", "yourname", "your-username", "example", "shared",
            "public", "runner", "node", "vscode", "ubuntu", "app", "linuxbrew", "jenkins");

    @Override
    public ValidationScope scope() {
        return ValidationScope.ROOT_ONLY;
    }

    @Override
    public List<Finding> validate(ValidationContext context) {
        List<Finding> findings = new ArrayList<>();
        for (String path : RepositoryFiles.list(context)) {
            boolean mcp = AgentFiles.isMcpConfig(path);
            boolean claude = AgentFiles.isClaudeSettings(path);
            if (!mcp && !claude && !AgentFiles.isInstruction(path)) continue;

            List<String> lines = RepositoryFiles.readLines(context, path);
            if (mcp || claude) {
                Map<?, ?> json = parse(lines);
                if (mcp) checkServers(path, lines, json, findings);
                if (claude) checkPermissions(path, lines, json, findings);
            }
            checkLocalPaths(path, lines, findings);
        }
        return List.copyOf(findings);
    }

    // a broken file is the problem of the tool that reads it
    private static Map<?, ?> parse(List<String> lines) {
        try {
            return JsonReader.parseObject(JsonComments.remove(String.join("\n", lines)));
        } catch (IllegalStateException e) {
            return Map.of();
        }
    }

    private void checkServers(String path, List<String> lines, Map<?, ?> json, List<Finding> findings) {
        // vs code calls them servers, everybody else mcpServers
        Map<?, ?> servers = map(json.get("mcpServers") != null ? json.get("mcpServers") : json.get("servers"));
        servers.forEach((name, value) -> {
            Map<?, ?> server = map(value);
            List<String> args = strings(server.get("args"));

            String unpinned = server.get("command") instanceof String command && !command.isBlank()
                    ? McpServer.unpinned(command, args) : null;
            if (unpinned != null) {
                findings.add(finding(Severity.WARNING, UNPINNED_SERVER, path, lineOf(lines, unpinned),
                        "MCP server '" + name + "' in " + path + " runs " + McpServer.printable(unpinned) + " without a fixed version"
                                + " — every start can download different code. Name an exact version."));
            }

            map(server.get("env")).forEach((k, v) -> checkCredential(path, lines, name, k, v, findings));
            map(server.get("headers")).forEach((k, v) -> checkCredential(path, lines, name, k, v, findings));
            for (int i = 0; i + 1 < args.size(); i++) {
                // --api-key x, the form with a = is found by the secret scan
                if (args.get(i).startsWith("-")) checkCredential(path, lines, name, args.get(i), args.get(i + 1), findings);
            }
        });
    }

    private void checkCredential(String path, List<String> lines, Object server, Object key, Object value,
                                 List<Finding> findings) {
        String name = String.valueOf(key);
        if (!(value instanceof String text) || !CREDENTIAL_NAME.matcher(name).matches()
                || REFERENCE_NAME.matcher(name).matches()) return;

        String secret = AUTH_SCHEME.matcher(text.strip()).replaceFirst("");
        if (secret.length() < 8 || secret.contains("${") || SecretPatterns.isPlaceholder(secret)
                || SecretPatterns.looksLikeName(secret) || NOT_A_SECRET.matcher(secret).matches()) return;

        int line = lineOf(lines, text);
        // already reported by the secret scan
        if (line > 0 && SecretPatterns.match(path, lines.get(line - 1), "", false) != null) return;
        findings.add(finding(Severity.ERROR, CREDENTIAL, path, line,
                "Credential for MCP server '" + server + "' in " + path + ": " + name
                        + " — replace it, and read the new one from an environment variable such as ${"
                        + name.replaceFirst("^-+", "").replace('-', '_').toUpperCase(Locale.ROOT) + "}."));
    }

    private void checkPermissions(String path, List<String> lines, Map<?, ?> json, List<Finding> findings) {
        if (Boolean.TRUE.equals(json.get("enableAllProjectMcpServers"))) {
            findings.add(finding(Severity.WARNING, UNRESTRICTED, path, lineOf(lines, "enableAllProjectMcpServers"),
                    path + " enables every MCP server defined in the repository without asking, for everyone who trusts this repository."
                            + " Approve each server by name in enabledMcpjsonServers instead."));
        }
        for (String rule : strings(map(json.get("permissions")).get("allow"))) {
            if (!EVERY_COMMAND.contains(rule.strip())) continue;
            findings.add(finding(Severity.WARNING, UNRESTRICTED, path, lineOf(lines, rule),
                    path + " allows " + rule + " — the agent may run any shell command without asking,"
                            + " for everyone who trusts this repository. Allow single commands instead, such as Bash(mvn test)."));
        }
    }

    private void checkLocalPaths(String path, List<String> lines, List<Finding> findings) {
        for (int i = 0; i < lines.size(); i++) {
            Matcher matcher = HOME.matcher(lines.get(i));
            if (matcher.find() && !NOBODY.contains(matcher.group(1).toLowerCase(Locale.ROOT))) {
                findings.add(finding(Severity.INFO, LOCAL_PATH, path, i + 1,
                        "Home directory of one developer at " + path + ":" + (i + 1)
                                + " — it does not exist on other machines, use a path relative to the repository."));
            }
        }
    }

    private Finding finding(Severity severity, String ruleId, String path, int line, String message) {
        return Finding.of(severity, getClass().getSimpleName(), message, ruleId,
                line > 0 ? FindingLocation.at(path, line) : FindingLocation.file(path));
    }

    // 0 when the text is written differently in the file, with an escape for example
    private static int lineOf(List<String> lines, String text) {
        // the whole value first, a short one can be part of another
        for (String wanted : List.of("\"" + text + "\"", text)) {
            for (int i = 0; i < lines.size(); i++) {
                if (lines.get(i).contains(wanted)) return i + 1;
            }
        }
        return 0;
    }

    private static Map<?, ?> map(Object value) {
        return value instanceof Map<?, ?> m ? m : Map.of();
    }

    private static List<String> strings(Object value) {
        return value instanceof List<?> l
                ? l.stream().filter(String.class::isInstance).map(String.class::cast).toList() : List.of();
    }
}
