package io.github.pako25.towerWars.infrastructure.lang;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LangCatalogTest {

    @TempDir
    Path dir;

    private static final List<String> FRAGMENTS = List.of(
            "common", "game", "commands", "inventory", "editor", "misc",
            "features", "teams", "skills", "names", "party", "events");

    private static final Map<String, String> JAR = Map.of(
            "lang/en/common.yml", """
                    common.gold: "&6Gold"
                    game.new_feature: "&aNew feature in {0}"
                    """,
            "lang/zh_cn/common.yml", """
                    common.gold: "&6金"
                    game.new_feature: "&a新功能 {0}"
                    """);

    private static Function<String, InputStream> jarOpener() {
        return path -> {
            String text = JAR.get(path);
            return text == null ? null : new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8));
        };
    }

    @Test
    void oldDiskFilesFallBackToJarDefaultsInsteadOfRawKeys() throws Exception {
        Path root = dir.resolve("lang");
        // Old server file missing the newly added game.new_feature key.
        write(root.resolve("en/common.yml"), "common.gold: \"&6Custom Gold\"\n");
        write(root.resolve("zh_cn/common.yml"), "common.gold: \"&6自定义金\"\n");

        LangCatalog catalog = LangCatalog.load(root, jarOpener(), JAR.keySet(), "en");

        assertEquals("&6Custom Gold", catalog.template("en", "common.gold"));
        assertEquals("&6自定义金", catalog.template("zh_cn", "common.gold"),
                "disk player locale wins over jar player locale");
        assertEquals("&aNew feature in arena", catalog.render("en", "game.new_feature", "arena"));
        assertEquals("&a新功能 arena", catalog.render("zh_cn", "game.new_feature", "arena"));
        assertEquals("&aNew feature in {0}", catalog.template("fr", "game.new_feature"),
                "unknown player locale falls back to jar en");
        assertNull(catalog.template("en", "not.a.key"));
        assertTrue(catalog.has("game.new_feature"));
    }

    @Test
    void replacesWholeSnapshotAtomically() throws Exception {
        Path root = dir.resolve("lang");
        write(root.resolve("en/common.yml"), "common.gold: \"&6Gold\"\n");
        LangCatalog catalog = LangCatalog.load(root, jarOpener(), JAR.keySet(), "en");
        LangSnapshot first = catalog.get();
        assertSame(first, catalog.get());

        write(root.resolve("en/common.yml"), "common.gold: \"&6UPDATED\"\n");
        LangSnapshot second = catalog.reload(root, jarOpener(), JAR.keySet(), "en");

        assertNotSame(first, second);
        assertSame(second, catalog.get());
        assertEquals("&6Gold", first.template("en", "common.gold"), "old snapshot stays immutable");
        assertEquals("&6UPDATED", catalog.template("en", "common.gold"));
        assertEquals("&aNew feature in x", catalog.render("en", "game.new_feature", "x"));

        LangSnapshot third = catalog.changeDefaultLocale("zh_cn");
        assertEquals("zh_cn", catalog.defaultLocale());
        assertEquals("&a新功能 x", catalog.render("xx_YY", "game.new_feature", "x"));
        assertNotSame(second, third);
        assertEquals("&6UPDATED", third.template("en", "common.gold"));
    }

    @Test
    void bundledJarResourcesProvideFullCatalogAndFallback() {
        List<String> jarPaths = LangScanner.discoverJarResources(
                LangCatalogTest.class.getClassLoader()::getResourceAsStream,
                List.of("en", "zh_cn"), FRAGMENTS);
        assertEquals(24, jarPaths.size(), "expected 12 fragments x 2 bundled locales");
        LangScanner.ScanResult jar = LangScanner.scanJar(
                LangCatalogTest.class.getClassLoader(), jarPaths);
        assertEquals(Set.of("en", "zh_cn"), jar.locales().keySet());
        assertTrue(jar.locales().get("en").strings().size() + jar.locales().get("en").lists().size() > 500);
        assertTrue(jar.locales().get("zh_cn").strings().size() + jar.locales().get("zh_cn").lists().size() > 500);

        LangCatalog catalog = new LangCatalog(new LangSnapshot(LangScanner.ScanResult.empty(), jar, "en"));
        assertTrue(catalog.has("game.summon_protection"));
        assertFalse(catalog.template("en", "game.summon_protection").isBlank());
        assertTrue(catalog.template("en", "game.summon_protection")
                .contains("You cannot summon monsters yet ({0}s left)."));
    }

    private static void write(Path path, String content) throws Exception {
        Files.createDirectories(path.getParent());
        Files.writeString(path, content, StandardCharsets.UTF_8);
    }
}
