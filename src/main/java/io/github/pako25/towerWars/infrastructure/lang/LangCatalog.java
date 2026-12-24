package io.github.pako25.towerWars.infrastructure.lang;

import java.io.InputStream;
import java.nio.file.Path;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;

/**
 * Atomic replacement holder for an immutable {@link LangSnapshot}.
 *
 * <p>A reload builds a completely new snapshot off to the side and swaps the
 * single {@link AtomicReference} in one step; readers never observe partially
 * cleared maps, and a failed reload can leave the previous snapshot untouched
 * by simply not calling {@link #replace}.</p>
 */
public final class LangCatalog implements LangLookup {

    private final AtomicReference<LangSnapshot> current;

    public LangCatalog(LangSnapshot initial) {
        this.current = new AtomicReference<>(Objects.requireNonNull(initial, "initial"));
    }

    /** Rescans disk and jar resources and installs the resulting snapshot. */
    public static LangCatalog load(Path diskRoot, Function<String, InputStream> jarOpener,
                                   Collection<String> jarResources, String defaultLocale) {
        LangSnapshot snapshot = build(diskRoot, jarOpener, jarResources, defaultLocale);
        return new LangCatalog(snapshot);
    }

    /** Rescans disk and jar resources using {@code ClassLoader} as the jar source. */
    public static LangCatalog load(Path diskRoot, ClassLoader loader,
                                   Collection<String> jarResources, String defaultLocale) {
        Objects.requireNonNull(loader, "loader");
        return load(diskRoot, loader::getResourceAsStream, jarResources, defaultLocale);
    }

    public static LangSnapshot build(Path diskRoot, Function<String, InputStream> jarOpener,
                                     Collection<String> jarResources, String defaultLocale) {
        LangScanner.ScanResult disk = LangScanner.scanDisk(diskRoot);
        LangScanner.ScanResult jar = jarOpener == null
                ? LangScanner.ScanResult.empty()
                : LangScanner.scanJar(jarOpener, jarResources);
        return new LangSnapshot(disk, jar, defaultLocale);
    }

    public LangSnapshot get() {
        return current.get();
    }

    public void replace(LangSnapshot snapshot) {
        current.set(Objects.requireNonNull(snapshot, "snapshot"));
    }

    public LangSnapshot getAndReplace(LangSnapshot snapshot) {
        return current.getAndSet(Objects.requireNonNull(snapshot, "snapshot"));
    }

    /** Rescans and atomically replaces the snapshot; returns the new snapshot. */
    public LangSnapshot reload(Path diskRoot, Function<String, InputStream> jarOpener,
                               Collection<String> jarResources, String defaultLocale) {
        LangSnapshot rebuilt = build(diskRoot, jarOpener, jarResources, defaultLocale);
        replace(rebuilt);
        return rebuilt;
    }

    /** Updates only the configured default locale, keeping the scanned catalogs. */
    public LangSnapshot changeDefaultLocale(String defaultLocale) {
        LangSnapshot updated = get().withDefaultLocale(defaultLocale);
        replace(updated);
        return updated;
    }

    @Override
    public String resolve(String playerLocale) {
        return get().resolve(playerLocale);
    }

    @Override
    public String template(String locale, String key) {
        return get().template(locale, key);
    }

    @Override
    public List<String> list(String locale, String key) {
        return get().list(locale, key);
    }

    @Override
    public String render(String locale, String key, Object... args) {
        return get().render(locale, key, args);
    }

    @Override
    public List<String> renderList(String locale, String key, Object... args) {
        return get().renderList(locale, key, args);
    }

    @Override
    public boolean has(String key) {
        return get().has(key);
    }

    @Override
    public Set<String> locales() {
        return get().locales();
    }

    @Override
    public String defaultLocale() {
        return get().defaultLocale();
    }
}
