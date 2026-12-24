package io.github.pako25.towerWars.infrastructure.config;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ConfigVersionTest {

    @Test
    void parsesIntegerLongAndStringVersions() {
        assertEquals(0, ConfigVersion.parse(null));
        assertEquals(0, ConfigVersion.parse(""));
        assertEquals(1, ConfigVersion.parse(1));
        assertEquals(2, ConfigVersion.parse(2L));
        assertEquals(3, ConfigVersion.parse(" 3 "));
        assertEquals(4, ConfigVersion.of(Map.of(ConfigVersion.KEY, "4")));
    }

    @Test
    void rejectsMalformedVersionsWithExplicitCode() {
        for (Object bad : new Object[]{"1.5", "-1", "abc", "999999999999", 1.5, -1, Double.NaN, Boolean.TRUE}) {
            ConfigVersionException thrown = assertThrows(ConfigVersionException.class,
                    () -> ConfigVersion.parse(bad), "expected failure for " + bad);
            assertEquals(ConfigVersion.ERROR_INVALID_VERSION, thrown.code());
        }
    }

    @Test
    void refusesToWriteNewerVersionFiles() {
        assertNull(ConfigVersion.writeError(1, 2));
        assertNull(ConfigVersion.writeError(2, 2));
        assertEquals(ConfigVersion.ERROR_FUTURE_VERSION, ConfigVersion.writeError(3, 2));
        ConfigVersionException thrown = assertThrows(ConfigVersionException.class,
                () -> ConfigVersion.requireWritable(99, 2));
        assertEquals(ConfigVersion.ERROR_FUTURE_VERSION, thrown.code());
    }

    @Test
    void withVersionDoesNotMutateInput() {
        Map<String, Object> original = Map.of("game.lives", 30);
        Map<String, Object> stamped = ConfigVersion.withVersion(original, 2);
        assertEquals(1, original.size());
        assertEquals(2, stamped.get(ConfigVersion.KEY));
        assertEquals(30, stamped.get("game.lives"));
    }
}
