package io.github.pako25.towerWars.util;

/**
 * Type parsing / YAML scalar rendering for {@code /towerwars config set}.
 *
 * <p>Pure Java so the tricky bits (NaN / Infinity rejection, string quoting and
 * escaping) are unit-testable without Bukkit. {@code Settings} keeps a thin
 * adapter that reads the current key type from its {@code FileConfiguration}.</p>
 */
public final class SettingValues {

    public static final String BAD_TYPE = "bad-type";
    public static final String OUT_OF_RANGE = "out-of-range";

    private SettingValues() {
    }

    /**
     * Parses {@code valueText} using the type of {@code current} (the value that
     * is already stored for the key).
     *
     * @throws IllegalArgumentException with message {@link #BAD_TYPE} when the
     *         text does not fit the current type, or {@link #OUT_OF_RANGE} when
     *         a floating point value is NaN / infinite
     */
    public static Object parse(Object current, String valueText) {
        String text = valueText == null ? "" : valueText.trim();
        if (current instanceof Boolean) {
            if (!text.equalsIgnoreCase("true") && !text.equalsIgnoreCase("false")) {
                throw new IllegalArgumentException(BAD_TYPE);
            }
            return Boolean.valueOf(text);
        }
        if (current instanceof Integer) {
            try {
                return Integer.valueOf(text);
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException(BAD_TYPE, e);
            }
        }
        if (current instanceof Long) {
            try {
                return Long.valueOf(text);
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException(BAD_TYPE, e);
            }
        }
        if (current instanceof Double || current instanceof Float) {
            double parsed;
            try {
                parsed = Double.parseDouble(text);
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException(BAD_TYPE, e);
            }
            if (!Double.isFinite(parsed)) throw new IllegalArgumentException(OUT_OF_RANGE);
            return parsed;
        }
        return text;
    }

    /** Renders a parsed value as a safe YAML scalar for a {@code key: value} line. */
    public static String format(Object value) {
        if (value == null) return "null";
        if (value instanceof String string) return quote(string);
        if (value instanceof Float number) {
            return Float.isFinite(number) ? number.toString() : "null";
        }
        if (value instanceof Double number) {
            return Double.isFinite(number) ? number.toString() : "null";
        }
        return String.valueOf(value);
    }

    /**
     * Always emits a double-quoted YAML scalar. Quoting makes {@code #},
     * {@code :}, leading/trailing spaces and other indicator characters safe;
     * backslashes and control characters are escaped explicitly.
     */
    public static String quote(String value) {
        StringBuilder out = new StringBuilder(value.length() + 2);
        out.append('"');
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '\\' -> out.append("\\\\");
                case '"' -> out.append("\\\"");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                default -> {
                    if (c < 0x20 || c == 0x7f) {
                        out.append(String.format("\\u%04X", (int) c));
                    } else {
                        out.append(c);
                    }
                }
            }
        }
        return out.append('"').toString();
    }
}
