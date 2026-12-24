package io.github.pako25.towerWars.infrastructure.lang;

import io.github.pako25.towerWars.util.LocaleResolver;
import io.github.pako25.towerWars.util.TextFormat;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Immutable translation catalog with an ordered five-level fallback chain:
 *
 * <ol>
 *   <li>disk player locale</li>
 *   <li>disk default locale</li>
 *   <li>jar player locale</li>
 *   <li>jar default locale</li>
 *   <li>jar {@code en}</li>
 * </ol>
 *
 * <p>Because the read-only jar catalog is always consulted, an old server
 * {@code lang/<locale>/*.yml} that predates a newly shipped translation key
 * falls back to the jar default instead of displaying the raw key. No mutable
 * collection is exposed; {@link LangCatalog} replaces the entire snapshot
 * atomically.</p>
 */
public final class LangSnapshot implements LangLookup {

    public static final String FALLBACK_LOCALE = "en";

    private final Map<String, Map<String, String>> diskStrings;
    private final Map<String, Map<String, List<String>>> diskLists;
    private final Map<String, Map<String, String>> jarStrings;
    private final Map<String, Map<String, List<String>>> jarLists;
    private final Set<String> locales;
    private final String defaultLocale;

    public LangSnapshot(LangScanner.ScanResult disk, LangScanner.ScanResult jar, String defaultLocale) {
        this(deepCopyStrings(disk.strings()), deepCopyLists(disk.lists()),
                deepCopyStrings(jar.strings()), deepCopyLists(jar.lists()), defaultLocale);
    }

    public LangSnapshot(Map<String, Map<String, String>> diskStrings,
                        Map<String, Map<String, List<String>>> diskLists,
                        Map<String, Map<String, String>> jarStrings,
                        Map<String, Map<String, List<String>>> jarLists,
                        String defaultLocale) {
        this.diskStrings = freezeStrings(diskStrings);
        this.diskLists = freezeLists(diskLists);
        this.jarStrings = freezeStrings(jarStrings);
        this.jarLists = freezeLists(jarLists);
        this.defaultLocale = LocaleResolver.normalize(defaultLocale);
        Set<String> all = new LinkedHashSet<>();
        all.addAll(this.diskStrings.keySet());
        all.addAll(this.diskLists.keySet());
        all.addAll(this.jarStrings.keySet());
        all.addAll(this.jarLists.keySet());
        this.locales = Collections.unmodifiableSet(all);
    }

    public static LangSnapshot empty(String defaultLocale) {
        return new LangSnapshot(Map.of(), Map.of(), Map.of(), Map.of(), defaultLocale);
    }

    /** Returns a copy with a different default locale (e.g. after {@code language.default} changed). */
    public LangSnapshot withDefaultLocale(String locale) {
        return new LangSnapshot(diskStrings, diskLists, jarStrings, jarLists, locale);
    }

    public Map<String, Map<String, String>> diskStrings() {
        return diskStrings;
    }

    public Map<String, Map<String, List<String>>> diskLists() {
        return diskLists;
    }

    public Map<String, Map<String, String>> jarStrings() {
        return jarStrings;
    }

    public Map<String, Map<String, List<String>>> jarLists() {
        return jarLists;
    }

    public Set<String> diskLocales() {
        Set<String> all = new LinkedHashSet<>(diskStrings.keySet());
        all.addAll(diskLists.keySet());
        return Collections.unmodifiableSet(all);
    }

    public Set<String> jarLocales() {
        Set<String> all = new LinkedHashSet<>(jarStrings.keySet());
        all.addAll(jarLists.keySet());
        return Collections.unmodifiableSet(all);
    }

    @Override
    public Set<String> locales() {
        return locales;
    }

    @Override
    public String defaultLocale() {
        return defaultLocale;
    }

    @Override
    public String resolve(String playerLocale) {
        return LocaleResolver.resolve(playerLocale, locales, defaultLocale);
    }

    @Override
    public String template(String locale, String key) {
        if (key == null) return null;
        String player = LocaleResolver.normalize(locale);
        String def = defaultLocale;
        String found = get(diskStrings, player, key);
        if (found == null) found = get(diskStrings, def, key);
        if (found == null) found = get(jarStrings, player, key);
        if (found == null) found = get(jarStrings, def, key);
        if (found == null) found = get(jarStrings, FALLBACK_LOCALE, key);
        return found;
    }

    @Override
    public List<String> list(String locale, String key) {
        if (key == null) return null;
        String player = LocaleResolver.normalize(locale);
        String def = defaultLocale;
        List<String> found = getList(diskLists, player, key);
        if (found == null) found = getList(diskLists, def, key);
        if (found == null) found = getList(jarLists, player, key);
        if (found == null) found = getList(jarLists, def, key);
        if (found == null) found = getList(jarLists, FALLBACK_LOCALE, key);
        return found;
    }

    /** Renders a template with {@code {0}/{1}} placeholders, keeping legacy {@code &} codes. */
    public static String renderTemplate(String template, Object... args) {
        return template == null ? null : TextFormat.format(template, args);
    }

    @Override
    public String render(String locale, String key, Object... args) {
        return renderTemplate(template(locale, key), args);
    }

    @Override
    public List<String> renderList(String locale, String key, Object... args) {
        List<String> templates = list(locale, key);
        if (templates == null) return null;
        List<String> out = new ArrayList<>(templates.size());
        for (String template : templates) out.add(renderTemplate(template, args));
        return List.copyOf(out);
    }

    @Override
    public boolean has(String key) {
        return template(defaultLocale, key) != null || list(defaultLocale, key) != null;
    }

    private static String get(Map<String, Map<String, String>> catalog, String locale, String key) {
        Map<String, String> map = catalog.get(locale);
        return map == null ? null : map.get(key);
    }

    private static List<String> getList(Map<String, Map<String, List<String>>> catalog,
                                        String locale, String key) {
        Map<String, List<String>> map = catalog.get(locale);
        return map == null ? null : map.get(key);
    }

    private static Map<String, Map<String, String>> deepCopyStrings(
            Map<String, Map<String, String>> source) {
        Map<String, Map<String, String>> out = new LinkedHashMap<>();
        for (Map.Entry<String, Map<String, String>> entry : source.entrySet()) {
            out.put(LocaleResolver.normalize(entry.getKey()), Map.copyOf(entry.getValue()));
        }
        return out;
    }

    private static Map<String, Map<String, List<String>>> deepCopyLists(
            Map<String, Map<String, List<String>>> source) {
        Map<String, Map<String, List<String>>> out = new LinkedHashMap<>();
        for (Map.Entry<String, Map<String, List<String>>> entry : source.entrySet()) {
            Map<String, List<String>> inner = new LinkedHashMap<>();
            for (Map.Entry<String, List<String>> item : entry.getValue().entrySet()) {
                inner.put(item.getKey(), List.copyOf(item.getValue()));
            }
            out.put(LocaleResolver.normalize(entry.getKey()), Collections.unmodifiableMap(inner));
        }
        return out;
    }

    private static Map<String, Map<String, String>> freezeStrings(
            Map<String, Map<String, String>> source) {
        return Collections.unmodifiableMap(deepCopyStrings(Objects.requireNonNull(source, "diskStrings")));
    }

    private static Map<String, Map<String, List<String>>> freezeLists(
            Map<String, Map<String, List<String>>> source) {
        return Collections.unmodifiableMap(deepCopyLists(Objects.requireNonNull(source, "diskLists")));
    }
}
