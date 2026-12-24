package io.github.pako25.towerWars.domain.mob;

import io.github.pako25.towerWars.domain.status.StatusCategories;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Closed vocabulary of mob tags and immunity tokens, with case-insensitive canonicalisation.
 *
 * <p>Both category tags ({@code basic}, {@code advanced}, {@code boss}, {@code special}),
 * capability tags ({@code absorber}, {@code healer}, ...) and status categories
 * ({@code DEBUFF}, {@code CROWD_CONTROL}, ...) live in one namespace so config
 * validation can report typos precisely.</p>
 */
public final class MobTags {

    public static final String BASIC = "basic";
    public static final String ADVANCED = "advanced";
    public static final String BOSS = "boss";
    public static final String SPECIAL = "special";
    public static final String ABSORBER = "absorber";
    public static final String HEALER = "healer";
    public static final String SPLITTER = "splitter";
    public static final String RESPAWNER = "respawner";
    public static final String CUSTOM_NAVIGATOR = "custom_navigator";
    public static final String NO_KILL_BONUSES = "no_kill_bonuses";

    private static final Map<String, String> CANONICAL = build();

    private MobTags() {
    }

    /** Returns the canonical spelling of a known tag, or null if unknown. */
    public static String canonical(String tag) {
        return tag == null ? null : CANONICAL.get(tag.trim().toLowerCase(Locale.ROOT));
    }

    public static boolean isKnown(String tag) {
        return canonical(tag) != null;
    }

    public static Set<String> knownTags() {
        return Set.copyOf(CANONICAL.values());
    }

    private static Map<String, String> build() {
        Map<String, String> map = new LinkedHashMap<>();
        add(map, BASIC, ADVANCED, BOSS, SPECIAL, ABSORBER, HEALER, SPLITTER,
                RESPAWNER, CUSTOM_NAVIGATOR, NO_KILL_BONUSES);
        for (String category : StatusCategories.ALL) {
            add(map, category);
        }
        // Convenience aliases for lowercase config spellings.
        map.put("ghast_shield", StatusCategories.GHAST_SHIELD);
        map.put("shield", StatusCategories.GHAST_SHIELD);
        return map;
    }

    private static void add(Map<String, String> map, String... tags) {
        for (String tag : tags) {
            map.put(tag.toLowerCase(Locale.ROOT), tag);
        }
    }
}
