package io.github.pako25.towerWars.infrastructure.lang;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LangScannerTest {

    @TempDir
    Path dir;

    @Test
    void scansDiskLocalesAndFragmentsDeterministically() throws Exception {
        Path root = dir.resolve("lang");
        write(root.resolve("en/common.yml"), """
                common.gold: "&6Gold"
                common.list:
                  - "first"
                  - "second"
                nested:
                  key: "nested-value"
                """);
        write(root.resolve("en/game.yml"), "game.started: \"&aStarted\"\n");
        write(root.resolve("en/ignored.txt"), "not yaml");
        write(root.resolve("zh_cn/common.yml"), "common.gold: \"&6金\"\n");
        write(root.resolve("custom-fr/extra.yml"), "custom.hello: \"Bonjour\"\n");
        write(root.resolve("ZH-TW/common.yml"), "common.gold: \"&6金TW\"\n");

        LangScanner.ScanResult result = LangScanner.scanDisk(root);

        assertEquals(Set.of("en", "zh_cn", "custom_fr", "zh_tw"), result.locales().keySet());
        LangScanner.LocaleData en = result.locales().get("en");
        assertEquals(Set.of("common.yml", "game.yml"), en.fragments());
        assertEquals("&6Gold", en.strings().get("common.gold"));
        assertEquals("&aStarted", en.strings().get("game.started"));
        assertEquals("nested-value", en.strings().get("nested.key"));
        assertEquals(List.of("first", "second"), en.lists().get("common.list"));
        assertEquals("&6金", result.locales().get("zh_cn").strings().get("common.gold"));
        assertEquals("Bonjour", result.locales().get("custom_fr").strings().get("custom.hello"));
        assertEquals("&6金TW", result.locales().get("zh_tw").strings().get("common.gold"));
    }

    @Test
    void skipsBrokenFragmentsAndMissingRoots() throws Exception {
        assertTrue(LangScanner.scanDisk(dir.resolve("does-not-exist")).locales().isEmpty());
        Path root = dir.resolve("lang");
        write(root.resolve("en/common.yml"), "common.gold: \"&6Gold\"\n");
        write(root.resolve("en/broken.yml"), "broken: [unclosed\n");
        LangScanner.ScanResult result = LangScanner.scanDisk(root);
        assertEquals("&6Gold", result.locales().get("en").strings().get("common.gold"));
        assertFalse(result.locales().get("en").fragments().isEmpty());
    }

    @Test
    void scansJarResourcesByPath() {
        Map<String, String> resources = Map.of(
                "lang/zh_cn/common.yml", "common.gold: \"&6金\"\n",
                "lang/en/common.yml", "common.gold: \"&6Gold\"\n",
                "lang/pt_BR/game.yml", "game.started: \"&aIniciado\"\n");
        LangScanner.ScanResult result = LangScanner.scanJarText(resources);
        assertEquals(Set.of("en", "zh_cn", "pt_br"), result.locales().keySet());
        assertEquals("&6Gold", result.locales().get("en").strings().get("common.gold"));
        assertEquals("&aIniciado", result.locales().get("pt_br").strings().get("game.started"));
        assertEquals(Set.of("common.yml"), result.locales().get("en").fragments());

        List<String> found = LangScanner.discoverJarResources(
                path -> resources.containsKey(path) ? new ByteArrayInputStream(resources.get(path).getBytes(StandardCharsets.UTF_8)) : null,
                List.of("en", "zh_cn"), List.of("common", "game"));
        assertEquals(List.of("lang/en/common.yml", "lang/zh_cn/common.yml"), found);
    }

    private static void write(Path path, String content) throws Exception {
        Files.createDirectories(path.getParent());
        Files.writeString(path, content, StandardCharsets.UTF_8);
    }
}
