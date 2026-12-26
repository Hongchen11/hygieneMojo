package io.github.hygienelabs.hygiene.model;

import io.github.hygienelabs.hygiene.report.JsonReader;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

// a finding that is accepted for a while. file and match are null when they don't matter
public record Waiver(String ruleId, String file, String match, String reason, LocalDate expires) {

    // owner and ticket are for people. docs/schema/hygiene-waivers.json has the same keys
    static final Set<String> KEYS = Set.of("ruleId", "file", "match", "reason", "expires", "owner", "ticket");

    // path is relative to the directory maven was started from, null when the finding has no file
    public boolean covers(Finding finding, String path) {
        return ruleId.equalsIgnoreCase(finding.ruleId())
                && (file == null || coversPath(path))
                && (match == null || finding.message().contains(match));
    }

    // a path without * or ? is compared as before, a pattern is matched against the whole path
    private boolean coversPath(String path) {
        if (file.indexOf('*') < 0 && file.indexOf('?') < 0) {
            return file.equals(path);
        }
        return path != null && path.matches(pattern(file));
    }

    /**
     * Turns a path pattern into a regular expression: {@code *} matches within one folder, {@code **} across folders
     * and {@code ?} matches a single character that is not a slash. As in git, {@code **}{@code /} also matches when
     * there is no folder in between, so {@code src/**}{@code /*.java} covers {@code src/A.java} too.
     */
    private static String pattern(String glob) {
        StringBuilder regex = new StringBuilder();
        for (int i = 0; i < glob.length(); i++) {
            char c = glob.charAt(i);
            if (c == '*') {
                if (i + 1 < glob.length() && glob.charAt(i + 1) == '*') {
                    if (glob.startsWith("/", i + 2) && (i == 0 || glob.charAt(i - 1) == '/')) {
                        // like git, **/ also matches when there is no folder in between
                        regex.append("(?:.*/)?");
                        i += 2;
                    } else {
                        regex.append(".*");
                        i++;
                    }
                } else {
                    regex.append("[^/]*");
                }
            } else if (c == '?') {
                regex.append("[^/]");
            } else {
                if ("\\.[]{}()+-^$|".indexOf(c) >= 0) regex.append('\\');
                regex.append(c);
            }
        }
        return regex.toString();
    }

    // a waiver for every file hides every finding, disabledRules is the way to turn a rule off for the whole project
    private static void checkPattern(String file, String where) {
        boolean blanket = file.contains("**") && file.chars().allMatch(c -> c == '*' || c == '?' || c == '/');
        if (blanket) {
            throw new IllegalArgumentException(where + ": '" + file
                    + "' covers every file, use disabledRules to turn a rule off for the whole project");
        }
    }

    // the last day still counts
    public boolean isExpired(LocalDate today) {
        return today.isAfter(expires);
    }

    // throws IllegalArgumentException when a waiver could be misunderstood, a typo must not hide a finding for good
    public static List<Waiver> read(File json) {
        Map<String, Object> root;
        try {
            root = JsonReader.parseObject(Files.readString(json.toPath()));
        } catch (IOException | IllegalStateException e) {
            throw new IllegalArgumentException("could not read " + json.getName() + ": " + e.getMessage(), e);
        }
        if (!(root.get("waivers") instanceof List<?> entries)) {
            throw new IllegalArgumentException(json.getName() + " needs a \"waivers\" list");
        }

        List<Waiver> waivers = new ArrayList<>();
        for (int i = 0; i < entries.size(); i++) {
            String where = "waiver " + (i + 1) + " in " + json.getName();
            if (!(entries.get(i) instanceof Map<?, ?> entry)) {
                throw new IllegalArgumentException(where + " is not an object");
            }
            for (Object key : entry.keySet()) {
                if (!KEYS.contains(key)) throw new IllegalArgumentException(where + " has an unknown key '" + key + "'");
            }
            String file = text(entry, "file", false, where);
            if (file != null) {
                file = file.replace('\\', '/');
                checkPattern(file, where);
            }
            waivers.add(new Waiver(
                    text(entry, "ruleId", true, where),
                    file,
                    text(entry, "match", false, where),
                    text(entry, "reason", true, where),
                    date(text(entry, "expires", true, where), where)));
        }
        return List.copyOf(waivers);
    }

    private static String text(Map<?, ?> entry, String key, boolean required, String where) {
        Object value = entry.get(key);
        if (value == null && !required) return null;
        if (value instanceof String s && !s.isBlank()) return s.strip();
        throw new IllegalArgumentException(where + " needs a text for '" + key + "'");
    }

    private static LocalDate date(String value, String where) {
        try {
            return LocalDate.parse(value);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException(where + ": 'expires' must be a date such as 2027-03-31, got: " + value, e);
        }
    }
}
