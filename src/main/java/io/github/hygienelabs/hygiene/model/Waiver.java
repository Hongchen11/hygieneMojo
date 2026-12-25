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
                && (file == null || file.equals(path))
                && (match == null || finding.message().contains(match));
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
            waivers.add(new Waiver(
                    text(entry, "ruleId", true, where),
                    file == null ? null : file.replace('\\', '/'),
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
