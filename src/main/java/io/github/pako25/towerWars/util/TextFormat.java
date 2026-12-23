package io.github.pako25.towerWars.util;

/**
 * Bullet-proof, dependency-free placeholder substitution.
 *
 * Templates use {0}, {1}, ... placeholders; missing arguments are rendered as
 * an empty string. It is deliberately kept free of Bukkit/Adventure types so it
 * can be unit tested outside a running server.
 */
public final class TextFormat {

    private TextFormat() {
    }

    public static String format(String template, Object... args) {
        if (template == null) return "";
        if (args == null || args.length == 0) return template;
        String out = template;
        for (int i = 0; i < args.length; i++) {
            out = out.replace("{" + i + "}", args[i] == null ? "" : args[i].toString());
        }
        return out;
    }
}
