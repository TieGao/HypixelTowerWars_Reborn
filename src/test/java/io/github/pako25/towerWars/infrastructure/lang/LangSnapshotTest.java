package io.github.pako25.towerWars.infrastructure.lang;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LangSnapshotTest {

    private static LangSnapshot sample() {
        Map<String, Map<String, String>> diskStrings = Map.of(
                "fr", Map.of(
                        "key.disk.player", "DISK_PLAYER",
                        "key.shared", "DISK_PLAYER_SHARED"),
                "en", Map.of(
                        "key.disk.default", "DISK_DEFAULT",
                        "key.shared", "DISK_DEFAULT_SHARED"));
        Map<String, Map<String, List<String>>> diskLists = Map.of(
                "en", Map.of("key.list", List.of("disk-default-line")));
        Map<String, Map<String, String>> jarStrings = Map.of(
                "fr", Map.of(
                        "key.jar.player", "JAR_PLAYER",
                        "key.shared", "JAR_PLAYER_SHARED"),
                "en", Map.of(
                        "key.jar.default", "JAR_DEFAULT",
                        "key.new", "JAR_NEW_EN",
                        "key.template", "&cLost {0} lives to {1}",
                        "key.shared", "JAR_EN_SHARED"));
        Map<String, Map<String, List<String>>> jarLists = Map.of(
                "fr", Map.of("key.list", List.of("jar-player-line"),
                        "key.jar.player.list", List.of("fr-line")),
                "en", Map.of("key.list", List.of("jar-en-line"),
                        "key.jar.en.list", List.of("en-line")));
        return new LangSnapshot(diskStrings, diskLists, jarStrings, jarLists, "en");
    }

    @Test
    void followsExactFiveStepFallbackOrder() {
        LangSnapshot snapshot = sample();
        // 1. disk player locale
        assertEquals("DISK_PLAYER", snapshot.template("fr", "key.disk.player"));
        assertEquals("DISK_PLAYER_SHARED", snapshot.template("fr", "key.shared"));
        // 2. disk default locale beats jar player locale
        assertEquals("DISK_DEFAULT", snapshot.template("fr", "key.disk.default"));
        // 3. jar player locale
        assertEquals("JAR_PLAYER", snapshot.template("fr", "key.jar.player"));
        // 4. jar default locale
        assertEquals("JAR_DEFAULT", snapshot.template("fr", "key.jar.default"));
        // 5. jar en
        assertEquals("JAR_NEW_EN", snapshot.template("fr", "key.new"));
        assertNull(snapshot.template("fr", "key.absent"));
        assertEquals("disk-default-line", snapshot.list("fr", "key.list").get(0),
                "disk default locale beats jar player locale for lists");
        assertEquals("fr-line", snapshot.list("fr", "key.jar.player.list").get(0));
        assertEquals("en-line", snapshot.list("fr", "key.jar.en.list").get(0),
                "jar en is the final fallback for lists");
    }

    @Test
    void oldDiskFilesMissingNewKeysFallBackToJarDefaults() {
        LangSnapshot snapshot = sample();
        assertFalse(snapshot.diskStrings().get("fr").containsKey("key.new"));
        assertEquals("JAR_NEW_EN", snapshot.template("fr", "key.new"));
        assertEquals("JAR_NEW_EN", snapshot.render("fr", "key.new"));
        assertNull(snapshot.render("fr", "key.absent"));
        assertTrue(snapshot.has("key.new"));
        assertFalse(snapshot.has("key.absent"));
    }

    @Test
    void rendersPlaceholdersThroughTextFormat() {
        assertEquals("&cLost 3 lives to Zombie",
                LangSnapshot.renderTemplate("&cLost {0} lives to {1}", 3, "Zombie"));
        assertEquals("&cLost 3 lives to {1}",
                LangSnapshot.renderTemplate("&cLost {0} lives to {1}", 3));
        assertEquals("no placeholders", LangSnapshot.renderTemplate("no placeholders"));
        assertNull(LangSnapshot.renderTemplate(null, "x"));

        LangSnapshot snapshot = sample();
        assertEquals("&cLost 3 lives to Zombie",
                snapshot.render("fr", "key.template", 3, "Zombie"));
        LangSnapshot withList = new LangSnapshot(Map.of(),
                Map.of("en", Map.of("key.lore", List.of("line {0}", "&7second {0}"))),
                Map.of(), Map.of(), "en");
        assertEquals(List.of("line 3", "&7second 3"), withList.renderList("en", "key.lore", 3));
        assertNull(withList.renderList("en", "key.absent", 3));
    }

    @Test
    void exposesNoMutableCollections() {
        LangSnapshot snapshot = sample();
        assertThrows(UnsupportedOperationException.class,
                () -> snapshot.diskStrings().put("de", Map.of()));
        assertThrows(UnsupportedOperationException.class,
                () -> snapshot.list("en", "key.list").add("extra"));
        assertThrows(UnsupportedOperationException.class,
                () -> snapshot.locales().add("de"));
        assertEquals(Set.of("fr", "en"), snapshot.locales());
        assertEquals(Set.of("fr", "en"), snapshot.diskLocales());
        assertEquals(Set.of("fr", "en"), snapshot.jarLocales());
    }

    @Test
    void resolvesLocalesAndAllowsDefaultLocaleChange() {
        LangSnapshot snapshot = sample().withDefaultLocale("fr");
        assertEquals("fr", snapshot.defaultLocale());
        assertEquals("fr", snapshot.resolve("fr_CA"));
        assertEquals("fr", snapshot.resolve("xx_YY"));
        assertEquals("JAR_NEW_EN", snapshot.template("xx_YY", "key.new"));
    }
}
