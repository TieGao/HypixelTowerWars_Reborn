package io.github.pako25.towerWars.infrastructure.config;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConfigMigrationChainTest {

    private static final ConfigMigrationChain CHAIN = ConfigMigrationChain.of(
            ConfigMigrationChain.Step.of(0, 1, "rename-lives",
                    ConfigMigration.rename("game.life_count", "game.lives")),
            ConfigMigrationChain.Step.of(1, 2, "add-new-key",
                    ConfigMigration.addDefault("language.default", "en")),
            ConfigMigrationChain.Step.of(2, 3, "normalize-timeout",
                    ConfigMigration.convert("game.timeout", value -> Integer.valueOf(String.valueOf(value).trim()))));

    @Test
    void executesStepsInOrderAndStampsVersion() {
        Map<String, Object> flat = new LinkedHashMap<>();
        flat.put("game.life_count", 30);
        flat.put("game.timeout", "45");
        flat.put("custom", "keep");

        ConfigMigrationChain.Result result = CHAIN.execute(0, flat, 3);
        assertEquals(0, result.fromVersion());
        assertEquals(3, result.toVersion());
        assertEquals(List.of("rename-lives", "add-new-key", "normalize-timeout"), result.appliedIds());
        assertEquals(30, result.values().get("game.lives"));
        assertEquals(45, result.values().get("game.timeout"));
        assertEquals("en", result.values().get("language.default"));
        assertEquals("keep", result.values().get("custom"));
        assertEquals(3, result.values().get(ConfigVersion.KEY));
        assertEquals(3, flat.size(), "input map must not be mutated");
    }

    @Test
    void isIdempotentWhenReplayOrUpToDate() {
        Map<String, Object> flat = new LinkedHashMap<>();
        flat.put("game.life_count", 30);
        ConfigMigrationChain.Result first = CHAIN.execute(0, flat, 3);
        ConfigMigrationChain.Result second = CHAIN.execute(
                ConfigVersion.of(first.values()), first.values(), 3);
        assertEquals(List.of(), second.appliedIds());
        assertEquals(first.values(), second.values());

        ConfigMigrationChain.Result third = CHAIN.execute(3, first.values(), 3);
        assertEquals(List.of(), third.appliedIds());
        assertEquals(first.values(), third.values());

        // An individual migration is also idempotent on its own.
        Map<String, Object> renamed = ConfigMigration.rename("game.life_count", "game.lives")
                .migrate(first.values());
        assertEquals(renamed, ConfigMigration.rename("game.life_count", "game.lives").migrate(renamed));
    }

    @Test
    void stopsAtSupportedVersionAndRefusesHigherOnes() {
        Map<String, Object> flat = new LinkedHashMap<>();
        flat.put("game.life_count", 30);
        ConfigMigrationChain.Result partial = CHAIN.execute(0, flat, 2);
        assertEquals(2, partial.toVersion());
        assertEquals(List.of("rename-lives", "add-new-key"), partial.appliedIds());
        assertTrue(partial.values().containsKey("game.lives"));
        assertEquals(ConfigVersion.ERROR_FUTURE_VERSION,
                assertThrows(ConfigVersionException.class, () -> CHAIN.execute(3, flat, 1)).code());
    }
}
