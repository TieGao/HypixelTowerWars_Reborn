package io.github.pako25.towerWars.infrastructure.config;

import io.github.pako25.towerWars.infrastructure.config.ConfigFieldSpec.EffectPolicy;
import io.github.pako25.towerWars.infrastructure.config.ConfigMigrationChain.Step;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConfigArchiveTest {

    @TempDir
    Path dir;

    private static final String BUNDLED = """
            # Header comment
            config-version: 1
            game:
              # Lives comment
              lives: 30 # starting lives
              income_period_seconds: 10
              max_game_seconds: 3600
            language:
              default: "en" # locale
            economy:
              sell_refund_ratio: 0.5
            teams:
              default_mode: solo
            arena:
              world: world
            """;

    private static final String BUNDLED_CRLF = BUNDLED.replace("\n", "\r\n");

    private static ConfigSchema schema() {
        return ConfigSchema.builder("settings.yml", 1)
                .add(ConfigFieldSpec.ofInt("game.lives", 30, 1.0, null, EffectPolicy.NEXT_GAME))
                .add(ConfigFieldSpec.ofInt("game.income_period_seconds", 10, 1.0, null, EffectPolicy.NEXT_GAME))
                .add(ConfigFieldSpec.ofInt("game.max_game_seconds", 3600, 1.0, null, EffectPolicy.NEXT_GAME))
                .add(ConfigFieldSpec.ofString("language.default", "en", EffectPolicy.LIVE_NOW))
                .add(ConfigFieldSpec.ofDouble("economy.sell_refund_ratio", 0.5, 0.0, 1.0, EffectPolicy.NEXT_ACTION))
                .add(ConfigFieldSpec.ofEnum("teams.default_mode", "solo", List.of("solo", "team"), EffectPolicy.LIVE_NOW))
                .add(ConfigFieldSpec.ofString("arena.world", "world", EffectPolicy.RESTART_REQUIRED))
                .invariant("max_game >= period", flat -> {
                    Object max = flat.get("game.max_game_seconds");
                    Object period = flat.get("game.income_period_seconds");
                    if (!(max instanceof Number m) || !(period instanceof Number p)) return true;
                    return m.doubleValue() >= p.doubleValue();
                }, "game.max_game_seconds must be >= game.income_period_seconds")
                .build();
    }

    private static ConfigArchive archive(String bundledText) {
        return archive(bundledText, ConfigMigrationChain.EMPTY);
    }

    private static ConfigArchive archive(String bundledText, ConfigMigrationChain chain) {
        return new ConfigArchive("settings.yml", schema(), chain,
                () -> new ByteArrayInputStream(bundledText.getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void firstRunReleasesBundledVerbatimWithoutRewriting() throws Exception {
        Path file = dir.resolve("settings.yml");
        ConfigArchive archive = archive(BUNDLED_CRLF);

        ConfigLoadReport report = archive.load(file);

        assertTrue(report.success(), report.message());
        assertEquals(1, report.version());
        assertEquals(7, report.keyCount());
        assertTrue(report.migrationsApplied().isEmpty());
        assertTrue(report.addedKeys().isEmpty());
        assertFalse(report.written(), "first run must not rewrite comment-preserving YAML");
        assertNull(report.backup());
        assertEquals(BUNDLED_CRLF, Files.readString(file), "CRLF and comments must be byte-identical");
        assertFalse(Files.exists(dir.resolve("config-backups")));
        assertEquals(30, archive.snapshot().getInt("game.lives"));
        assertEquals("en", archive.snapshot().getString("language.default"));
        assertFalse(archive.snapshot().keys().contains(ConfigVersion.KEY));
    }

    @Test
    void updatePreservesCommentsInlineCommentsAndCrlf() throws Exception {
        Path file = dir.resolve("settings.yml");
        ConfigArchive archive = archive(BUNDLED_CRLF);
        archive.load(file);

        ConfigLoadReport report = archive.updateValue(file, "game.lives", 42);
        assertTrue(report.success(), report.message());
        assertEquals(EffectPolicy.NEXT_GAME, report.changedKeys().get("game.lives"));
        String text = Files.readString(file);
        assertTrue(text.contains("\r\n"), "CRLF must be preserved");
        assertTrue(text.contains("# Header comment"));
        assertTrue(text.contains("  # Lives comment"));
        assertTrue(text.contains("  lives: 42 # starting lives"));
        assertEquals(42, archive.snapshot().getInt("game.lives"));
        assertNotNull(report.backup());
        assertTrue(Files.isRegularFile(report.backup()));

        ConfigLoadReport second = archive.updateValue(file, "language.default", "de #tag");
        assertTrue(second.success(), second.message());
        assertEquals(EffectPolicy.LIVE_NOW, second.changedKeys().get("language.default"));
        text = Files.readString(file);
        assertTrue(text.contains("  default: \"de #tag\" # locale"), text);
        assertEquals("de #tag", archive.snapshot().getString("language.default"));
        assertEquals("en", YamlIO.parseFlat(Files.readString(second.backup())).get("language.default"));
    }

    @Test
    void upgradeAddsMissingDefaultKeysIntoCorrectNestedSections() throws Exception {
        Path file = dir.resolve("settings.yml");
        String oldFile = """
                # my header
                config-version: 1
                game:
                  lives: 50 # custom
                """;
        Files.writeString(file, oldFile);
        ConfigArchive archive = archive(BUNDLED);

        ConfigLoadReport report = archive.load(file);

        assertTrue(report.success(), report.message());
        assertTrue(report.written());
        assertTrue(report.addedKeys().contains("arena.world"));
        assertTrue(report.addedKeys().contains("language.default"));
        Map<String, Object> parsed = YamlIO.parseFlat(Files.readString(file));
        assertEquals("world", parsed.get("arena.world"));
        assertEquals(50, parsed.get("game.lives"));
        String text = Files.readString(file);
        assertTrue(text.contains("# my header"));
        assertTrue(text.contains("  lives: 50 # custom"));
        assertTrue(text.contains("arena:") && text.contains("  world:"), text);
        assertFalse(text.contains("game.lives: 50"), "keys must not be appended flat");
        assertEquals("world", archive.snapshot().getString("arena.world"));
        assertEquals(EffectPolicy.RESTART_REQUIRED, report.changedKeys().get("arena.world"));
        assertEquals(EffectPolicy.LIVE_NOW, report.changedKeys().get("language.default"));
        assertEquals(EffectPolicy.NEXT_ACTION, report.changedKeys().get("economy.sell_refund_ratio"));
        assertTrue(Files.isDirectory(dir.resolve("config-backups")));
    }

    @Test
    void nanInfinityAndOutOfRangeAreRejectedWithoutOverwritingSnapshot() throws Exception {
        Path file = dir.resolve("settings.yml");
        ConfigArchive archive = archive(BUNDLED);
        archive.load(file);
        ConfigSnapshot good = archive.snapshot();

        record Case(String yaml, String expectedCode) {}
        List<Case> cases = List.of(
                new Case(BUNDLED.replace("sell_refund_ratio: 0.5", "sell_refund_ratio: .nan"), "non-finite-number"),
                new Case(BUNDLED.replace("sell_refund_ratio: 0.5", "sell_refund_ratio: .inf"), "non-finite-number"),
                new Case(BUNDLED.replace("sell_refund_ratio: 0.5", "sell_refund_ratio: -.inf"), "non-finite-number"),
                new Case(BUNDLED.replace("lives: 30", "lives: 0"), "out-of-range"),
                new Case(BUNDLED.replace("lives: 30", "lives: abc"), "bad-type"),
                new Case(BUNDLED.replace("default_mode: solo", "default_mode: duo"), "not-allowed"),
                new Case(BUNDLED.replace("max_game_seconds: 3600", "max_game_seconds: 5"), "invariant-failed"));

        for (Case testCase : cases) {
            Files.writeString(file, testCase.yaml());
            ConfigLoadReport report = archive.load(file);
            assertFalse(report.success(), "should fail: " + testCase.expectedCode());
            assertEquals(testCase.expectedCode(), report.errorCode(), testCase.yaml());
            assertEquals(testCase.yaml(), Files.readString(file), "bad file must not be overwritten");
            assertSame(good, archive.snapshot(), "previous snapshot must remain published");
        }
    }

    @Test
    void highVersionIsRefusedWithoutOverwriting() throws Exception {
        Path file = dir.resolve("settings.yml");
        ConfigArchive archive = archive(BUNDLED);
        archive.load(file);
        ConfigSnapshot good = archive.snapshot();

        String future = "config-version: 99\ngame:\n  lives: 1\n";
        Files.writeString(file, future);
        ConfigLoadReport report = archive.load(file);

        assertFalse(report.success());
        assertEquals(ConfigVersion.ERROR_FUTURE_VERSION, report.errorCode());
        assertEquals(future, Files.readString(file));
        assertSame(good, archive.snapshot());
    }

    @Test
    void badYamlDoesNotOverwriteOldSnapshot() throws Exception {
        Path file = dir.resolve("settings.yml");
        ConfigArchive archive = archive(BUNDLED);
        archive.load(file);
        ConfigSnapshot good = archive.snapshot();

        for (String broken : List.of(
                "config-version: 1\ngame:\n  lives: [unclosed\n",
                "config-version: 1\ngame:\n  lives: 30\n  lives: 40\n")) {
            Files.writeString(file, broken);
            ConfigLoadReport report = archive.load(file);
            assertFalse(report.success());
            assertEquals(YamlIO.YamlParseException.ERROR_BAD_YAML, report.errorCode());
            assertEquals(broken, Files.readString(file));
            assertSame(good, archive.snapshot());
        }
    }

    @Test
    void sequentialMigrationsAreAppliedOnceAndAreIdempotent() throws Exception {
        Path file = dir.resolve("settings.yml");
        String legacy = """
                # legacy file
                game:
                  life_count: 45
                """;
        Files.writeString(file, legacy);
        ConfigMigrationChain chain = ConfigMigrationChain.of(
                Step.of(0, 1, "v1-rename-lives", ConfigMigration.rename("game.life_count", "game.lives")));
        ConfigArchive archive = archive(BUNDLED, chain);

        ConfigLoadReport first = archive.load(file);
        assertTrue(first.success(), first.message());
        assertEquals(List.of("v1-rename-lives"), first.migrationsApplied());
        assertEquals(1, first.version());
        assertEquals(45, archive.snapshot().getInt("game.lives"));
        String patched = Files.readString(file);
        assertTrue(patched.contains("# legacy file"));
        assertTrue(patched.contains("config-version: 1"));
        assertTrue(patched.contains("  lives: 45"));
        assertFalse(patched.contains("life_count"));
        assertNotNull(first.backup());

        byte[] afterFirst = Files.readAllBytes(file);
        ConfigLoadReport second = archive.load(file);
        assertTrue(second.success(), second.message());
        assertTrue(second.migrationsApplied().isEmpty());
        assertFalse(second.written());
        assertArrayEquals(afterFirst, Files.readAllBytes(file));

        ConfigLoadReport third = archive.load(file);
        assertTrue(third.success());
        assertTrue(third.migrationsApplied().isEmpty());
        assertArrayEquals(afterFirst, Files.readAllBytes(file));
    }

    @Test
    void configVersionIsExcludedFromKeysAndRejectedBySet() throws Exception {
        Path file = dir.resolve("settings.yml");
        ConfigArchive archive = archive(BUNDLED);
        ConfigLoadReport report = archive.load(file);

        assertEquals(7, report.keyCount());
        assertFalse(archive.snapshot().keys().contains(ConfigVersion.KEY));
        assertEquals(1, archive.snapshot().configVersion());
        assertTrue(ConfigSchema.isReservedKey(ConfigVersion.KEY));
        assertTrue(ConfigSchema.isReservedKey(ConfigVersion.KEY + ".meta"));
        String before = Files.readString(file);

        ConfigLoadReport denied = archive.updateValue(file, ConfigVersion.KEY, "2");
        assertFalse(denied.success());
        assertEquals("reserved-key", denied.errorCode());
        assertEquals(before, Files.readString(file));
    }

    @Test
    void groupedReloadReportsIndependentFiles() throws Exception {
        Path goodFile = dir.resolve("settings.yml");
        Files.writeString(goodFile, BUNDLED);
        ConfigArchive good = archive(BUNDLED);
        ConfigArchive bad = new ConfigArchive("broken.yml", schema(), ConfigMigrationChain.EMPTY,
                () -> new ByteArrayInputStream(BUNDLED.getBytes(StandardCharsets.UTF_8)));
        Files.writeString(dir.resolve("broken.yml"), "config-version: 1\ngame:\n  lives: [unclosed\n");

        ConfigReloadReport grouped = ConfigArchive.reloadGrouped(
                List.of(good, bad), name -> name.equals("settings.yml") ? goodFile : dir.resolve(name));

        assertEquals(1, grouped.successCount());
        assertEquals(1, grouped.failureCount());
        assertEquals("broken.yml", grouped.failures().get(0).fileName());
        assertEquals(YamlIO.YamlParseException.ERROR_BAD_YAML, grouped.failures().get(0).errorCode());
    }

    @Test
    void bundledSettingsSchemaUsesGuardsAndExcludesVersionKey() {
        ConfigSchema schema = ConfigSchemas.settings();
        assertFalse(schema.paths().isEmpty());
        assertEquals(52, schema.paths().size());
        assertFalse(schema.paths().contains(ConfigVersion.KEY));
        assertNotNull(schema.field("game.lives"));
        assertEquals(EffectPolicy.NEXT_GAME, schema.effectPolicy("game.lives"));
        assertNotNull(schema.field("game.rounds"));
        assertEquals(EffectPolicy.NEXT_GAME, schema.effectPolicy("game.rounds"));
        assertEquals(1, schema.defaultValue("game.rounds"));
        assertNotNull(schema.validateValue("game.rounds", 0));
        assertNotNull(schema.validateValue("game.rounds", 10));
        assertNotNull(schema.validateValue("game.rounds", -1));
        assertNotNull(schema.validateValue("game.rounds", 1.5));
        assertNull(schema.validateValue("game.rounds", 1));
        assertNull(schema.validateValue("game.rounds", 3));
        assertNull(schema.validateValue("game.rounds", 9));
        assertEquals("reserved-key", schema.validateValue(ConfigVersion.KEY, 1));
        assertNotNull(schema.validateValue("game.lives", 0));
        assertNull(schema.validateValue("game.lives", 30));
        assertEquals("not-allowed", schema.validateValue("teams.default_mode", "duo"));
        assertEquals("not-allowed", schema.validateValue("ruleset", "v9_9"));
        assertNull(schema.validateValue("ruleset", "v0_4"));
        assertThrows(UnsupportedOperationException.class, () -> schema.paths().add("extra"));
    }

    @Test
    void updateValueRejectsCrossFieldInvariantWithoutWritingToDisk() throws Exception {
        Path file = dir.resolve("settings.yml");
        ConfigArchive archive = archive(BUNDLED);
        assertTrue(archive.load(file).success());
        String before = Files.readString(file, StandardCharsets.UTF_8);
        ConfigLoadReport report = archive.updateValue(file, "game.income_period_seconds", 5000);
        assertFalse(report.success());
        assertEquals("invariant-failed", report.errorCode());
        assertEquals(before, Files.readString(file, StandardCharsets.UTF_8), "invalid value must not be written");
        assertEquals(10, archive.snapshot().getInt("game.income_period_seconds"));
        assertTrue(archive.load(file).success());
    }
}
