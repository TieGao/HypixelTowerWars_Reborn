package io.github.pako25.towerWars.util;

import java.util.Locale;
import java.util.Set;

/**
 * Maps a client locale (as returned by {@code Player#getLocale()}, e.g.
 * "zh_CN", "en_US", "pt-BR") onto one of the locales the plugin ships.
 *
 * Resolution order: exact match -> base language match -> fallback. Pure Java,
 * no Bukkit types, so it is unit-testable.
 */
public final class LocaleResolver {

    private LocaleResolver() {
    }

    public static String normalize(String raw) {
        if (raw == null) return "en";
        String s = raw.trim().toLowerCase(Locale.ROOT).replace('-', '_');
        return s.isEmpty() ? "en" : s;
    }

    public static String resolve(String playerLocale, Set<String> available, String fallback) {
        String normalized = normalize(playerLocale);
        if (available.contains(normalized)) return normalized;
        int underscore = normalized.indexOf('_');
        if (underscore > 0) {
            String base = normalized.substring(0, underscore);
            if (available.contains(base)) return base;
        }
        return fallback;
    }
}
