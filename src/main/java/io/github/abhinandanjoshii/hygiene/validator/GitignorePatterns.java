package io.github.abhinandanjoshii.hygiene.validator;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntPredicate;

// the rules of one .gitignore file, for the cases where git itself can't be asked
final class GitignorePatterns {

    // one character, * inside a name, ** or whole directories
    private enum Kind { ONE, NAME, ANY, DIRECTORIES }

    private record Step(Kind kind, IntPredicate fits) {
        Step(Kind kind) {
            this(kind, c -> true);
        }
    }

    private record Rule(List<Step> steps, boolean negated, boolean directoryOnly) {}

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
        return new Rule(steps(anchored ? entry : "**/" + entry), negated, directoryOnly);
    }

    private static List<Step> steps(String glob) {
        List<Step> steps = new ArrayList<>();
        for (int i = 0; i < glob.length(); i++) {
            int c = glob.codePointAt(i);
            boolean nameStarts = i == 0 || glob.charAt(i - 1) == '/';
            // a ] at the start belongs to the set
            int end = c == '[' ? glob.indexOf(']', i + (negatedSet(glob, i + 1) ? 3 : 2)) : -1;
            if (nameStarts && glob.startsWith("**/", i)) {
                steps.add(new Step(Kind.DIRECTORIES));
                i += 2;
            } else if (nameStarts && glob.substring(i).equals("**")) {
                steps.add(new Step(Kind.ANY));
                i++;
            } else if (c == '*') {
                steps.add(new Step(Kind.NAME));
            } else if (c == '?') {
                steps.add(new Step(Kind.ONE, other -> other != '/'));
            } else if (end > 0) {
                steps.add(new Step(Kind.ONE, set(glob.substring(i + 1, end))));
                i = end;
            } else {
                if (c == '\\' && i + 1 < glob.length()) c = glob.codePointAt(++i);
                int expected = c;
                steps.add(new Step(Kind.ONE, other -> other == expected));
                i += Character.charCount(c) - 1;
            }
        }
        return steps;
    }

    private static boolean negatedSet(String glob, int start) {
        return glob.startsWith("!", start) || glob.startsWith("^", start);
    }

    // the text between [ and ], with ranges such as a-z
    private static IntPredicate set(String content) {
        boolean negated = negatedSet(content, 0);
        int[] set = content.substring(negated ? 1 : 0).codePoints().toArray();
        return c -> {
            boolean found = false;
            for (int i = 0; i < set.length; i++) {
                boolean range = i + 2 < set.length && set[i + 1] == '-';
                int last = range ? i + 2 : i;
                found |= c >= set[i] && c <= set[last];
                i = last;
            }
            return found != negated && c != '/';
        };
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
            if (matches(rule.steps(), path)) ignored = !rule.negated();
        }
        return ignored;
    }

    // keeps every step the path can have reached so far. a regex tries them one after the other,
    // which takes minutes when a pattern has many *
    private static boolean matches(List<Step> steps, String path) {
        boolean[] reached = new boolean[steps.size() + 1];
        reached[0] = true;
        skip(steps, reached, true);
        for (int c : path.codePoints().toArray()) {
            boolean[] next = new boolean[reached.length];
            for (int i = 0; i < steps.size(); i++) {
                if (!reached[i]) continue;
                Step step = steps.get(i);
                if (step.kind() == Kind.ONE) next[i + 1] |= step.fits().test(c);
                else next[i] |= step.kind() != Kind.NAME || c != '/';
            }
            skip(steps, next, c == '/');
            reached = next;
        }
        return reached[steps.size()];
    }

    // * and ** can be empty, directories end with a slash
    private static void skip(List<Step> steps, boolean[] reached, boolean nameStarts) {
        for (int i = 0; i < steps.size(); i++) {
            Kind kind = steps.get(i).kind();
            if (reached[i] && kind != Kind.ONE && (kind != Kind.DIRECTORIES || nameStarts)) reached[i + 1] = true;
        }
    }
}
