package io.github.pako25.towerWars.infrastructure.lang;

import io.github.pako25.towerWars.infrastructure.config.YamlIO;
import io.github.pako25.towerWars.util.LocaleResolver;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Stream;

/**
 * Deterministic scanner for disk {@code lang/<locale>/<fragment>.yml} files and
 * the matching read-only jar resources.
 *
 * <p>Directories and fragments are sorted by name, locale names are normalized
 * through {@link LocaleResolver}, and every YAML fragment is flattened into
 * dotted keys (flat dotted keys and nested mappings both work). Later fragments
 * in sorted order override earlier ones for the same key.</p>
 */
public final class LangScanner {

    private LangScanner() {
    }

    /** Translation entries for one locale. */
    public record LocaleData(Map<String, String> strings,
                             Map<String, List<String>> lists,
                             Set<String> fragments) {
        public LocaleData {
            strings = Collections.unmodifiableMap(new LinkedHashMap<>(strings));
            Map<String, List<String>> copiedLists = new LinkedHashMap<>();
            for (Map.Entry<String, List<String>> entry : lists.entrySet()) {
                copiedLists.put(entry.getKey(), List.copyOf(entry.getValue()));
            }
            lists = Collections.unmodifiableMap(copiedLists);
            fragments = Collections.unmodifiableSet(new LinkedHashSet<>(fragments));
        }

        public static LocaleData empty() {
            return new LocaleData(Map.of(), Map.of(), Set.of());
        }
    }

    /** Result of a locale scan, keyed by normalized locale. */
    public record ScanResult(Map<String, LocaleData> locales) {
        public ScanResult {
            locales = Collections.unmodifiableMap(new LinkedHashMap<>(locales));
        }

        public static ScanResult empty() {
            return new ScanResult(Map.of());
        }

        /** Aggregated string templates keyed by locale. */
        public Map<String, Map<String, String>> strings() {
            Map<String, Map<String, String>> out = new LinkedHashMap<>();
            for (Map.Entry<String, LocaleData> entry : locales.entrySet()) {
                out.put(entry.getKey(), entry.getValue().strings());
            }
            return Collections.unmodifiableMap(out);
        }

        /** Aggregated list templates keyed by locale. */
        public Map<String, Map<String, List<String>>> lists() {
            Map<String, Map<String, List<String>>> out = new LinkedHashMap<>();
            for (Map.Entry<String, LocaleData> entry : locales.entrySet()) {
                out.put(entry.getKey(), entry.getValue().lists());
            }
            return Collections.unmodifiableMap(out);
        }
    }

    /** Scans all locale directories and {@code *.yml} fragments under {@code langRoot}. */
    public static ScanResult scanDisk(Path langRoot) {
        if (langRoot == null || !Files.isDirectory(langRoot)) return ScanResult.empty();
        Map<String, MutableLocale> collected = new LinkedHashMap<>();
        List<Path> dirs;
        try (Stream<Path> stream = Files.list(langRoot)) {
            dirs = stream.filter(Files::isDirectory)
                    .sorted(Comparator.comparing(path -> path.getFileName().toString()))
                    .toList();
        } catch (IOException e) {
            return ScanResult.empty();
        }
        for (Path dir : dirs) {
            String locale = LocaleResolver.normalize(dir.getFileName().toString());
            List<Path> files;
            try (Stream<Path> stream = Files.list(dir)) {
                files = stream.filter(Files::isRegularFile)
                        .filter(path -> path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".yml"))
                        .sorted(Comparator.comparing(path -> path.getFileName().toString()))
                        .toList();
            } catch (IOException e) {
                continue;
            }
            MutableLocale target = collected.computeIfAbsent(locale, ignored -> new MutableLocale());
            for (Path file : files) {
                try {
                    String yaml = Files.readString(file, StandardCharsets.UTF_8);
                    merge(target, yaml, file.getFileName().toString());
                } catch (IOException | RuntimeException e) {
                    // A broken custom fragment must not take down the whole catalog.
                    continue;
                }
            }
        }
        return toResult(collected);
    }

    /** Scans jar resources using a resource-path → stream opener. */
    public static ScanResult scanJar(Function<String, InputStream> opener, Collection<String> resourcePaths) {
        Map<String, MutableLocale> collected = new LinkedHashMap<>();
        List<String> sorted = new ArrayList<>(resourcePaths);
        Collections.sort(sorted);
        for (String resource : sorted) {
            String normalized = resource.startsWith("/") ? resource.substring(1) : resource;
            String[] parts = normalized.split("/");
            if (parts.length < 3 || !parts[0].equals("lang")) continue;
            String locale = LocaleResolver.normalize(parts[1]);
            String fragment = parts[parts.length - 1];
            if (!fragment.toLowerCase(Locale.ROOT).endsWith(".yml")) continue;
            try (InputStream in = opener.apply(normalized)) {
                if (in == null) continue;
                String yaml = new String(in.readAllBytes(), StandardCharsets.UTF_8);
                merge(collected.computeIfAbsent(locale, ignored -> new MutableLocale()), yaml, fragment);
            } catch (IOException | RuntimeException e) {
                continue;
            }
        }
        return toResult(collected);
    }

    /** Convenience overload using a {@link ClassLoader}. */
    public static ScanResult scanJar(ClassLoader loader, Collection<String> resourcePaths) {
        Objects.requireNonNull(loader, "loader");
        return scanJar(loader::getResourceAsStream, resourcePaths);
    }

    /** Convenience overload for tests that hold YAML text in memory. */
    public static ScanResult scanJarText(Map<String, String> yamlByResource) {
        return scanJar(resource -> {
            String text = yamlByResource.get(resource);
            return text == null ? null : new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8));
        }, yamlByResource.keySet());
    }

    /** Probes {@code lang/<locale>/<fragment>.yml} paths against a resource opener. */
    public static List<String> discoverJarResources(Function<String, InputStream> opener,
                                                    Collection<String> locales,
                                                    Collection<String> fragments) {
        List<String> found = new ArrayList<>();
        for (String locale : locales) {
            for (String fragment : fragments) {
                String path = "lang/" + LocaleResolver.normalize(locale) + "/" + fragment + ".yml";
                try (InputStream in = opener.apply(path)) {
                    if (in != null) found.add(path);
                } catch (IOException ignored) {
                    // skip unreadable resource
                }
            }
        }
        return List.copyOf(found);
    }

    private static void merge(MutableLocale target, String yaml, String fragment) {
        Map<String, Object> flat = YamlIO.parseFlat(yaml);
        target.fragments.add(fragment);
        for (Map.Entry<String, Object> entry : flat.entrySet()) {
            Object value = entry.getValue();
            if (value instanceof List<?> list) {
                List<String> items = new ArrayList<>(list.size());
                for (Object element : list) {
                    if (element != null) items.add(String.valueOf(element));
                }
                target.lists.put(entry.getKey(), List.copyOf(items));
                target.strings.remove(entry.getKey());
            } else if (value != null) {
                target.strings.put(entry.getKey(), String.valueOf(value));
                target.lists.remove(entry.getKey());
            }
        }
    }

    private static ScanResult toResult(Map<String, MutableLocale> collected) {
        Map<String, LocaleData> out = new LinkedHashMap<>();
        for (Map.Entry<String, MutableLocale> entry : collected.entrySet()) {
            MutableLocale data = entry.getValue();
            out.put(entry.getKey(), new LocaleData(data.strings, data.lists, data.fragments));
        }
        return new ScanResult(out);
    }

    private static final class MutableLocale {
        final Map<String, String> strings = new LinkedHashMap<>();
        final Map<String, List<String>> lists = new LinkedHashMap<>();
        final Set<String> fragments = new LinkedHashSet<>();
    }
}
