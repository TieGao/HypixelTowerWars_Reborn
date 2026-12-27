package io.github.pako25.towerWars.contract;

import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pure-JVM schema pre-check for every bundled YAML file.
 *
 * <p>These tests never start a Bukkit server: SnakeYAML parses the resource
 * files directly and only generic map/list/scalar types are inspected.</p>
 */
class ConfigurationYamlContractTest {

    @Test
    void allBundledYamlFilesParse() throws Exception {
        List<Path> files = ResourceTree.yamlFiles();
        assertFalse(files.isEmpty(), "no YAML files found under " + ResourceTree.root());
        for (Path file : files) {
            assertDoesNotThrow(() -> YamlTestSupport.load(file), "failed to parse " + file);
        }
    }

    @Test
    void everyTowerDefinitionHasTheRequiredFields() throws Exception {
        Map<String, Object> towers = YamlTestSupport.loadMap(ResourceTree.resource("towerConfig.yml"));
        assertFalse(towers.isEmpty(), "towerConfig.yml must not be empty");
        for (Map.Entry<String, Object> entry : towers.entrySet()) {
            String tower = entry.getKey();
            Map<String, Object> definition = YamlTestSupport.asMap(entry.getValue(), "tower " + tower);
            for (String required : List.of("name", "type", "shop_material", "levels")) {
                assertTrue(definition.containsKey(required),
                        "tower " + tower + " is missing '" + required + "'");
            }
            Map<String, Object> levels = YamlTestSupport.asMap(definition.get("levels"), tower + ".levels");
            assertFalse(levels.isEmpty(), "tower " + tower + " has no levels");
            for (Map.Entry<String, Object> levelEntry : levels.entrySet()) {
                Map<String, Object> level = YamlTestSupport.asMap(levelEntry.getValue(),
                        tower + ".levels." + levelEntry.getKey());
                for (String required : List.of("cost", "damage", "reload", "range", "splash")) {
                    assertTrue(level.containsKey(required),
                            "tower " + tower + " level " + levelEntry.getKey() + " is missing '" + required + "'");
                }
            }
        }
    }

    @Test
    void everyMobDefinitionHasTheRequiredFields() throws Exception {
        Map<String, Object> mobs = YamlTestSupport.loadMap(ResourceTree.resource("mobConfig.yml"));
        assertFalse(mobs.isEmpty(), "mobConfig.yml must not be empty");
        for (Map.Entry<String, Object> entry : mobs.entrySet()) {
            String mob = entry.getKey();
            Map<String, Object> definition = YamlTestSupport.asMap(entry.getValue(), "mob " + mob);
            for (String required : List.of("name", "category", "cost", "health", "speed",
                    "income", "entity_type", "shop_material")) {
                assertTrue(definition.containsKey(required),
                        "mob " + mob + " is missing '" + required + "'");
            }
        }
    }

    @Test
    void settingsYamlExposesTheCoreSections() throws Exception {
        Map<String, Object> settings = YamlTestSupport.loadMap(ResourceTree.resource("settings.yml"));
        for (String section : List.of("game", "stock", "power_creep", "rewards", "queue",
                "economy", "summon", "language", "teams", "map_events")) {
            assertTrue(settings.containsKey(section), "settings.yml is missing section '" + section + "'");
        }
        Map<String, Object> game = YamlTestSupport.asMap(settings.get("game"), "settings.game");
        for (String key : List.of("income_period_seconds", "lives", "rounds", "starting_gold", "starting_income")) {
            assertTrue(game.containsKey(key), "settings.game is missing '" + key + "'");
        }
    }

    @Test
    void soundsYamlCueLayersAreWellFormed() throws Exception {
        Map<String, Object> sounds = YamlTestSupport.loadMap(ResourceTree.resource("sounds.yml"));
        Map<String, Object> cues = YamlTestSupport.asMap(sounds.get("cues"), "sounds.cues");
        assertFalse(cues.isEmpty(), "sounds.cues must not be empty");
        for (Map.Entry<String, Object> entry : cues.entrySet()) {
            List<Object> layers = YamlTestSupport.asList(entry.getValue(), "sounds.cues." + entry.getKey());
            for (Object layerValue : layers) {
                Map<String, Object> layer = YamlTestSupport.asMap(layerValue, "sounds.cues." + entry.getKey());
                assertTrue(layer.get("sound") instanceof String,
                        "cue " + entry.getKey() + " has a non-string sound");
                assertNotNull(layer.get("volume"), "cue " + entry.getKey() + " has no volume");
                assertNotNull(layer.get("pitch"), "cue " + entry.getKey() + " has no pitch");
            }
        }
    }

    @Test
    void pluginYamlHasTheRequiredMetadata() throws Exception {
        Map<String, Object> plugin = YamlTestSupport.loadMap(ResourceTree.resource("plugin.yml"));
        assertEquals("TowerWarsReborn", plugin.get("name"));
        assertTrue(plugin.get("version") instanceof String, "plugin.yml version must be a string");
        assertTrue(plugin.get("main") instanceof String, "plugin.yml main must be a string");
        assertTrue(plugin.get("api-version") instanceof String, "plugin.yml api-version must be a string");
    }
}
