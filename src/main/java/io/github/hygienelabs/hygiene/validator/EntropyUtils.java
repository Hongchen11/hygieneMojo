package io.github.hygienelabs.hygiene.validator;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

final class EntropyUtils {

    static final int MIN_LENGTH = 20;

    // standard + url-safe base64, jwt segments use the latter
    private static final String BASE64_CHARS =
            "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/=-_";
    private static final String HEX_CHARS = "0123456789abcdefABCDEF";

    // hex tops out at 4 bits/char so it gets a lower bar than base64 (~6)
    static final double HEX_THRESHOLD_OFFSET = 1.5;

    private EntropyUtils() {}

    static double shannonEntropy(String s) {
        if (s == null || s.isEmpty()) return 0.0;

        Map<Character, Integer> freq = new HashMap<>();
        for (int i = 0; i < s.length(); i++) {
            freq.merge(s.charAt(i), 1, Integer::sum);
        }

        double entropy = 0.0;
        double len = s.length();
        for (int count : freq.values()) {
            double p = count / len;
            entropy -= p * (Math.log(p) / Math.log(2));
        }
        return entropy;
    }

    static List<String> findHighEntropyBase64(String text, double threshold) {
        return findHighEntropySubstrings(text, BASE64_CHARS, threshold);
    }

    static List<String> findHighEntropyHex(String text, double threshold) {
        return findHighEntropySubstrings(text, HEX_CHARS, threshold - HEX_THRESHOLD_OFFSET);
    }

    // charset constants like "0123456789abcdef" have every char distinct, so entropy maxes out.
    // random tokens almost never contain a run of 6 consecutive code points
    static boolean looksLikeAlphabet(String s) {
        int run = 1;
        for (int i = 1; i < s.length(); i++) {
            run = s.charAt(i) == s.charAt(i - 1) + 1 ? run + 1 : 1;
            if (run >= 6) return true;
        }
        return false;
    }

    // slash-separated paths of ordinary words merge into one base64 candidate because '/' is in the charset
    static boolean looksLikePath(String s) {
        int slashes = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '/') slashes++;
            else if (!((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || c == '-' || c == '_')) return false;
        }
        return slashes >= 2;
    }

    private static List<String> findHighEntropySubstrings(String text, String charset, double threshold) {
        List<String> results = new ArrayList<>();
        if (text == null) return results;

        StringBuilder current = new StringBuilder();
        for (int i = 0; i <= text.length(); i++) {
            char c = i < text.length() ? text.charAt(i) : '\0';
            if (i < text.length() && charset.indexOf(c) >= 0) {
                current.append(c);
                continue;
            }
            if (current.length() >= MIN_LENGTH) {
                String candidate = current.toString();
                if (shannonEntropy(candidate) >= threshold
                        && !looksLikeAlphabet(candidate)
                        && !looksLikePath(candidate)) {
                    results.add(candidate);
                }
            }
            current.setLength(0);
        }
        return results;
    }
}
