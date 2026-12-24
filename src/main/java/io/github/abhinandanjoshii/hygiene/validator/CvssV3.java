package io.github.abhinandanjoshii.hygiene.validator;

import java.util.HashMap;
import java.util.Map;

/**
 * The base score of a CVSS 3.0 or 3.1 vector, with the formula from the CVSS 3.1 specification,
 * section 7.1. Version 4 needs a large lookup table and is not handled.
 */
final class CvssV3 {

    private CvssV3() {}

    // the rating name for a vector such as CVSS:3.1/AV:N/AC:L/PR:N/UI:N/S:U/C:H/I:H/A:H, null if it isn't one
    static String rating(String vector) {
        Double score = score(vector);
        if (score == null) return null;
        if (score == 0.0) return "NONE";
        if (score < 4.0) return "LOW";
        if (score < 7.0) return "MEDIUM";
        if (score < 9.0) return "HIGH";
        return "CRITICAL";
    }

    static Double score(String vector) {
        if (vector == null || !(vector.startsWith("CVSS:3.0/") || vector.startsWith("CVSS:3.1/"))) return null;

        Map<String, String> metrics = new HashMap<>();
        for (String part : vector.substring("CVSS:3.x/".length()).split("/")) {
            String[] pair = part.split(":", 2);
            if (pair.length != 2 || metrics.putIfAbsent(pair[0], pair[1]) != null) return null;
        }

        String scope = metrics.get("S");
        if (!"U".equals(scope) && !"C".equals(scope)) return null;
        boolean changed = "C".equals(scope);

        Double av = weight(metrics.get("AV"), "N", 0.85, "A", 0.62, "L", 0.55, "P", 0.2);
        Double ac = weight(metrics.get("AC"), "L", 0.77, "H", 0.44);
        Double pr = changed
                ? weight(metrics.get("PR"), "N", 0.85, "L", 0.68, "H", 0.5)
                : weight(metrics.get("PR"), "N", 0.85, "L", 0.62, "H", 0.27);
        Double ui = weight(metrics.get("UI"), "N", 0.85, "R", 0.62);
        Double c = weight(metrics.get("C"), "H", 0.56, "L", 0.22, "N", 0.0);
        Double i = weight(metrics.get("I"), "H", 0.56, "L", 0.22, "N", 0.0);
        Double a = weight(metrics.get("A"), "H", 0.56, "L", 0.22, "N", 0.0);
        if (av == null || ac == null || pr == null || ui == null || c == null || i == null || a == null) return null;

        double iss = 1 - (1 - c) * (1 - i) * (1 - a);
        double impact = changed ? 7.52 * (iss - 0.029) - 3.25 * Math.pow(iss - 0.02, 15) : 6.42 * iss;
        if (impact <= 0) return 0.0;

        double exploitability = 8.22 * av * ac * pr * ui;
        double base = changed ? 1.08 * (impact + exploitability) : impact + exploitability;
        return roundUp(Math.min(base, 10));
    }

    // the specification's Roundup: the smallest number with one decimal that is at least the input
    private static double roundUp(double value) {
        long scaled = Math.round(value * 100_000);
        if (scaled % 10_000 == 0) return scaled / 100_000.0;
        return (Math.floor(scaled / 10_000.0) + 1) / 10.0;
    }

    private static Double weight(String value, Object... pairs) {
        for (int k = 0; k < pairs.length; k += 2) {
            if (pairs[k].equals(value)) return (Double) pairs[k + 1];
        }
        return null;
    }
}
