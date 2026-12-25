package io.github.hygienelabs.hygiene.report;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import java.util.regex.Pattern;

// objects become maps, arrays lists, numbers Long or Double
public final class JsonReader {

    private static final int MAX_DEPTH = 200;
    private static final Pattern NUMBER = Pattern.compile("-?(0|[1-9]\\d*)(\\.\\d+)?([eE][+-]?\\d+)?");

    private final String input;
    private int pos;
    private int depth;

    private JsonReader(String input) {
        this.input = input;
    }

    public static Object parse(String json) {
        // editors on Windows put a byte order mark at the start of a file; it is not part of the json
        if (json.startsWith("\uFEFF")) json = json.substring(1);
        JsonReader reader = new JsonReader(json);
        Object value = reader.readValue();
        reader.skipWhitespace();
        if (reader.pos < json.length()) throw reader.error("unexpected trailing content");
        return value;
    }

    @SuppressWarnings("unchecked")
    public static Map<String, Object> parseObject(String json) {
        Object value = parse(json);
        if (value instanceof Map<?, ?> map) return (Map<String, Object>) map;
        throw new IllegalStateException("expected a json object");
    }

    private Object readValue() {
        skipWhitespace();
        return switch (peek()) {
            case '"' -> readString();
            case '{' -> nested(this::readObject);
            case '[' -> nested(this::readArray);
            case 't' -> readLiteral("true", true);
            case 'f' -> readLiteral("false", false);
            case 'n' -> readLiteral("null", null);
            default -> readNumber();
        };
    }

    // deep nesting would overflow the stack, which callers can't catch as an exception
    private Object nested(Supplier<Object> body) {
        if (++depth > MAX_DEPTH) throw error("nested too deeply");
        Object value = body.get();
        depth--;
        return value;
    }

    private Object readObject() {
        expect('{');
        Map<String, Object> map = new LinkedHashMap<>();
        skipWhitespace();
        if (peek() == '}') {
            pos++;
            return map;
        }
        while (true) {
            skipWhitespace();
            String key = readString();
            skipWhitespace();
            expect(':');
            map.put(key, readValue());
            skipWhitespace();
            if (peek() == ',') {
                pos++;
                continue;
            }
            expect('}');
            return map;
        }
    }

    private Object readArray() {
        expect('[');
        List<Object> list = new ArrayList<>();
        skipWhitespace();
        if (peek() == ']') {
            pos++;
            return list;
        }
        while (true) {
            list.add(readValue());
            skipWhitespace();
            if (peek() == ',') {
                pos++;
                continue;
            }
            expect(']');
            return list;
        }
    }

    private String readString() {
        expect('"');
        StringBuilder sb = new StringBuilder();
        while (pos < input.length()) {
            char c = input.charAt(pos++);
            if (c == '"') return sb.toString();
            sb.append(c == '\\' ? readEscape() : c);
        }
        throw error("unterminated string");
    }

    private char readEscape() {
        char esc = peek();
        pos++;
        return switch (esc) {
            case '"', '\\', '/' -> esc;
            case 'b' -> '\b';
            case 'f' -> '\f';
            case 'n' -> '\n';
            case 'r' -> '\r';
            case 't' -> '\t';
            case 'u' -> readUnicode();
            default -> throw error("invalid escape");
        };
    }

    private char readUnicode() {
        if (pos + 4 > input.length()) throw error("invalid unicode escape");
        int code = 0;
        for (int i = 0; i < 4; i++) {
            int digit = Character.digit(input.charAt(pos++), 16);
            if (digit < 0) throw error("invalid unicode escape");
            code = code * 16 + digit;
        }
        return (char) code;
    }

    private Number readNumber() {
        int start = pos;
        while (pos < input.length() && "0123456789.eE+-".indexOf(input.charAt(pos)) >= 0) pos++;
        String number = input.substring(start, pos);
        // stricter than Double.parseDouble, which also takes 01, +1 and 1.
        if (!NUMBER.matcher(number).matches()) throw error("unexpected content");
        if (number.matches("-?\\d{1,18}")) return Long.parseLong(number);
        return Double.parseDouble(number);
    }

    private Object readLiteral(String literal, Object value) {
        if (!input.startsWith(literal, pos)) throw error("unexpected content");
        pos += literal.length();
        return value;
    }

    private char peek() {
        return pos < input.length() ? input.charAt(pos) : '\0';
    }

    private void expect(char c) {
        if (peek() != c) throw error("expected '" + c + "'");
        pos++;
    }

    private void skipWhitespace() {
        while (pos < input.length() && Character.isWhitespace(input.charAt(pos))) pos++;
    }

    private IllegalStateException error(String message) {
        return new IllegalStateException("invalid json at " + pos + ": " + message);
    }
}
