package studyquiz.util;

/**
 * Json.java
 * A very small JSON helper built with plain String methods only.
 * The assignment forbids external JSON libraries, so both building
 * (escape + join) and parsing (indexOf + substring) are done by hand.
 * This is NOT a general JSON parser: it is just enough for the fixed
 * JSON shapes this application sends and receives.
 */
public final class Json {

    private Json() {
        // Utility class - no objects needed.
    }

    /** Escape a text value so it is safe inside a JSON string. */
    public static String escape(String text) {
        if (text == null) {
            return "";
        }
        StringBuilder safe = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '"') {
                safe.append("\\\"");
            } else if (c == '\\') {
                safe.append("\\\\");
            } else if (c == '\n') {
                safe.append("\\n");
            } else if (c == '\r') {
                safe.append("\\r");
            } else if (c == '\t') {
                safe.append("\\t") ;
            } else if (c < 32) {
                safe.append(' ');
            } else {
                safe.append(c);
            }
        }
        return safe.toString();
    }

    /**
     * Extract the string value of a top-level or simple key.
     * Example: valueOf("{\"topic\":\"Java OOP\"}", "topic") -> "Java OOP"
     * Returns null when the key is absent.
     */
    public static String valueOf(String json, String key) {
        String token = "\"" + key + "\":";
        int keyPos = json.indexOf(token);
        if (keyPos < 0) {
            token = "\"" + key + "\" :";
            keyPos = json.indexOf(token);
        }
        if (keyPos < 0) {
            return null;
        }
        int scan = skipSpaces(json, keyPos + token.length());
        if (scan >= json.length()) {
            return null;
        }
        if (json.charAt(scan) == '"') {
            return readString(json, scan);
        }
        if (json.charAt(scan) == 't' || json.charAt(scan) == 'f') {
            return json.substring(scan, Math.min(scan + 5, json.length()));
        }
        int end = scan;
        while (end < json.length() && ",}] \n\r\t".indexOf(json.charAt(end)) < 0) {
            end++;
        }
        return json.substring(scan, end);
    }

    /** Read one JSON string starting at the opening quote position. */
    private static String readString(String json, int start) {
        StringBuilder value = new StringBuilder();
        int i = start + 1;
        while (i < json.length()) {
            char c = json.charAt(i);
            if (c == '\\' && i + 1 < json.length()) {
                char next = json.charAt(i + 1);
                if (next == 'n') { value.append('\n'); }
                else if (next == 'r') { value.append('\r'); }
                else if (next == 't') { value.append('\t'); }
                else { value.append(next); }
                i += 2;
                continue;
            }
            if (c == '"') {
                break;
            }
            value.append(c);
            i++;
        }
        return value.toString();
    }

    /** Skip whitespace starting at position; returns the first non-space index. */
    private static int skipSpaces(String json, int from) {
        int i = from;
        while (i < json.length() && " \n\r\t".indexOf(json.charAt(i)) >= 0) {
            i++;
        }
        return i;
    }

    /**
     * Extract a boolean value: true only when the raw text is exactly "true".
     */
    public static boolean boolOf(String json, String key, boolean fallback) {
        String raw = valueOf(json, key);
        if (raw == null) {
            return fallback;
        }
        return raw.startsWith("true");
    }

    /** Extract a number value; returns the fallback when missing or not numeric. */
    public static int intOf(String json, String key, int fallback) {
        String raw = valueOf(json, key);
        if (raw == null) {
            return fallback;
        }
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException error) {
            return fallback;
        }
    }

    /** Extract a trimmed string; returns "" instead of null for convenience. */
    public static String textOf(String json, String key) {
        String raw = valueOf(json, key);
        return raw == null ? "" : raw.trim();
    }
}
