package io.github.abhinandanjoshii.hygiene.validator;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

// the rules of one .gitignore file, for the cases where git itself can't be asked
final class GitignorePatterns {

    private record Rule(Pattern pattern, boolean negated, boolean directoryOnly) {}

    private final List<Rule> rules;

    private GitignorePatterns(List<Rule> rules) {
        this.rules = rules;
    }

    static GitignorePatterns parse(List<String> lines) {
        List<Rule> rules = new ArrayList<>();
        for (String line : lines) {
            Rule rule = parse(line.strip());
            if (rule != null) rules.add(rule);
        }
        return new GitignorePatterns(rules);
    }

    private static Rule parse(String entry) {
        if (entry.isEmpty() || entry.startsWith("#")) return null;
        boolean negated = entry.startsWith("!");
        if (negated) entry = entry.substring(1);
        // git takes this literally, but it is clear what was meant
        if (entry.startsWith("./")) entry = entry.substring(1);

        boolean directoryOnly = entry.endsWith("/");
        if (directoryOnly) entry = entry.substring(0, entry.length() - 1);
        // a slash at the start or in the middle ties the pattern to the directory of the .gitignore
        boolean anchored = entry.contains("/");
        if (entry.startsWith("/")) entry = entry.substring(1);
        if (entry.isEmpty()) return null;
        try {
            return new Rule(Pattern.compile((anchored ? "" : "(?:.*/)?") + regex(entry)), negated, directoryOnly);
        } catch (PatternSyntaxException e) {
            return null;
        }
    }

    private static String regex(String glob) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < glob.length(); i++) {
            char c = glob.charAt(i);
            if (glob.startsWith("**/", i) && (i == 0 || glob.charAt(i - 1) == '/')) {
                sb.append("(?:.*/)?");
                i += 2;
            } else if (glob.startsWith("**", i)) {
                sb.append(".*");
                i++;
            } else if (c == '*') {
                sb.append("[^/]*");
            } else if (c == '?') {
                sb.append("[^/]");
            } else if (c == '[' && glob.indexOf(']', i + 2) > 0) {
                int end = glob.indexOf(']', i + 2);
                String set = glob.substring(i + 1, end).replace("\\", "\\\\").replace("[", "\\[").replace("&&", "&\\&");
                sb.append('[').append(set.startsWith("!") ? "^" + set.substring(1) : set).append(']');
                i = end;
            } else {
                if (c == '\\' && i + 1 < glob.length()) c = glob.charAt(++i);
                sb.append(Pattern.quote(String.valueOf(c)));
            }
        }
        return sb.toString();
    }

    // path of a file, relative to the .gitignore and with /
    boolean isIgnored(String path) {
        for (int slash = path.indexOf('/'); slash > 0; slash = path.indexOf('/', slash + 1)) {
            // nothing below an ignored directory can be included again
            if (matches(path.substring(0, slash), true)) return true;
        }
        return matches(path, false);
    }

    private boolean matches(String path, boolean directory) {
        boolean ignored = false;
        for (Rule rule : rules) {
            if (rule.directoryOnly() && !directory) continue;
            // the last rule that matches decides
            if (rule.pattern().matcher(path).matches()) ignored = !rule.negated();
        }
        return ignored;
    }
}
