package io.github.abhinandanjoshii.hygiene.validator;

// editors accept comments and a comma after the last entry in their json settings
final class JsonComments {

    private JsonComments() {}

    static String remove(String json) {
        StringBuilder sb = new StringBuilder(json.length());
        boolean inString = false;
        for (int i = 0; i < json.length(); i++) {
            char c = json.charAt(i);
            if (inString) {
                sb.append(c);
                if (c == '\\' && i + 1 < json.length()) {
                    sb.append(json.charAt(++i));
                } else if (c == '"') {
                    inString = false;
                }
            } else if (json.startsWith("//", i)) {
                int end = json.indexOf('\n', i);
                i = end < 0 ? json.length() : end - 1;
            } else if (json.startsWith("/*", i)) {
                int end = json.indexOf("*/", i + 2);
                i = end < 0 ? json.length() : end + 1;
            } else {
                if (c == '}' || c == ']') removeTrailingComma(sb);
                inString = c == '"';
                sb.append(c);
            }
        }
        return sb.toString();
    }

    private static void removeTrailingComma(StringBuilder sb) {
        int last = sb.length() - 1;
        while (last >= 0 && Character.isWhitespace(sb.charAt(last))) last--;
        if (last >= 0 && sb.charAt(last) == ',') sb.setLength(last);
    }
}
