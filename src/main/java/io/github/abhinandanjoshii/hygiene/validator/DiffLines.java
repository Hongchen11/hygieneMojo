package io.github.abhinandanjoshii.hygiene.validator;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

// the added lines in the output of git diff -U0, or of git log -p -U0 with COMMIT_FORMAT
final class DiffLines {

    static final String COMMIT_FORMAT = "--format=%x00%h";
    // the user's own git settings must not change the output
    static final List<String> OPTIONS = List.of("-U0", "--no-color", "--no-ext-diff", "--no-textconv",
            "--src-prefix=a/", "--dst-prefix=b/");

    record Added(String commit, String path, int line, String text) {}

    private static final Pattern HUNK = Pattern.compile("@@ -\\d+(?:,(\\d+))? \\+(\\d+)(?:,(\\d+))? @@.*");

    private final List<Added> added = new ArrayList<>();
    private final Set<String> paths = new HashSet<>();

    private DiffLines() {}

    static DiffLines parse(String output) {
        DiffLines result = new DiffLines();
        String commit = "";
        String path = null;
        int line = 0;
        int removedLeft = 0;
        int addedLeft = 0;
        for (String text : output.split("\n", -1)) {
            // counted, because an added line can itself look like a header
            if (addedLeft > 0 && text.startsWith("+")) {
                if (path != null) result.added.add(new Added(commit, path, line, text.substring(1)));
                line++;
                addedLeft--;
            } else if (removedLeft > 0 && text.startsWith("-")) {
                removedLeft--;
            } else if (text.startsWith("\0")) {
                commit = text.substring(1);
            } else if (text.startsWith("+++ ")) {
                path = path(text.substring(4));
            } else {
                Matcher hunk = HUNK.matcher(text);
                if (!hunk.matches()) continue;
                removedLeft = count(hunk.group(1));
                line = Integer.parseInt(hunk.group(2));
                addedLeft = count(hunk.group(3));
                if (path != null) result.paths.add(path);
            }
        }
        return result;
    }

    private static int count(String group) {
        return group == null ? 1 : Integer.parseInt(group);
    }

    // null for /dev/null and for names git had to quote
    private static String path(String header) {
        if (!header.startsWith("b/")) return null;
        // git ends a name that contains a space with a tab
        return header.substring(2, header.endsWith("\t") ? header.length() - 1 : header.length());
    }

    List<Added> added() {
        return added;
    }

    // a file can be in here without added lines, when the change only removed some
    boolean covers(String path) {
        return paths.contains(path);
    }
}
