package io.github.pako25.towerWars.infrastructure.config;

import io.github.pako25.towerWars.infrastructure.config.ConfigFieldSpec.EffectPolicy;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ConfigFieldSpecTest {

    @Test
    void validatesIntegersAndRanges() {
        ConfigFieldSpec spec = ConfigFieldSpec.ofInt("game.lives", 30, 1.0, 100.0, EffectPolicy.NEXT_GAME);
        assertNull(spec.validate(30));
        assertNull(spec.validate(1));
        assertNull(spec.validate(100));
        assertEquals("out-of-range", spec.validate(0));
        assertEquals("out-of-range", spec.validate(101));
        assertEquals("bad-type", spec.validate(3.5));
        assertEquals("bad-type", spec.validate("30"));
        assertEquals("non-finite-number", spec.validate(Double.NaN));
        assertEquals("non-finite-number", spec.validate(Double.POSITIVE_INFINITY));
        assertEquals(EffectPolicy.NEXT_GAME, spec.effectPolicy());
    }

    @Test
    void rejectsNanAndInfinityForDoubles() {
        ConfigFieldSpec spec = ConfigFieldSpec.ofDouble("economy.ratio", 0.5, 0.0, 1.0, EffectPolicy.NEXT_ACTION);
        assertNull(spec.validate(0.25));
        assertEquals("non-finite-number", spec.validate(Double.NaN));
        assertEquals("non-finite-number", spec.validate(Double.NEGATIVE_INFINITY));
        assertEquals("out-of-range", spec.validate(1.1));
        assertEquals("bad-type", spec.validate(true));
    }

    @Test
    void validatesAllowedValuesAndImmutability() {
        Set<String> allowed = new java.util.HashSet<>(Set.of("solo", "team"));
        ConfigFieldSpec spec = ConfigFieldSpec.ofEnum("teams.default_mode", "solo", allowed, EffectPolicy.LIVE_NOW);
        allowed.add("cheated");
        assertNull(spec.validate("solo"));
        assertNull(spec.validate("team"));
        assertEquals("not-allowed", spec.validate("cheated"));
        assertThrows(UnsupportedOperationException.class, () -> spec.allowedValues().add("x"));
    }

    @Test
    void validatesListsAndNormalizesNumbers() {
        ConfigFieldSpec list = ConfigFieldSpec.ofStringList("names.lines", List.of("a", "b"), EffectPolicy.RESTART_REQUIRED);
        assertNull(list.validate(List.of("x")));
        assertEquals("bad-type", list.validate(java.util.Arrays.asList("x", null)));
        assertEquals("bad-type", list.validate("x"));
        assertEquals(List.of("a", "b"), list.defaultValue());

        ConfigFieldSpec integer = ConfigFieldSpec.ofInt("game.lives", 30, null, null, EffectPolicy.NEXT_GAME);
        assertEquals(42, integer.normalize(42L));
        ConfigFieldSpec decimal = ConfigFieldSpec.ofDouble("game.ratio", 0.5, null, null, EffectPolicy.LIVE_NOW);
        assertEquals(0.25D, decimal.normalize(0.25F));
    }

    @Test
    void rejectsReservedConfigVersionPath() {
        assertThrows(IllegalArgumentException.class,
                () -> ConfigFieldSpec.ofInt(ConfigSchema.CONFIG_VERSION_KEY, 1, null, null, EffectPolicy.RESTART_REQUIRED));
    }
}
