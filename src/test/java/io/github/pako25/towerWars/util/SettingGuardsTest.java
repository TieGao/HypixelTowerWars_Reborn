package io.github.pako25.towerWars.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Range-table tests for the central configuration guards.
 *
 * <p>Pure Java; runs with plain JUnit outside paperweight's remapped runtime.</p>
 */
class SettingGuardsTest {

    @Test
    void livesMustBeAtLeastOne() {
        assertEquals("integer >= 1", SettingGuards.violation("game.lives", 0));
        assertEquals("integer >= 1", SettingGuards.violation("game.lives", -5));
        assertNull(SettingGuards.violation("game.lives", 1));
        assertNull(SettingGuards.violation("game.lives", 30));
    }

    @Test
    void powerCreepMultiplierMustBeStrictlyGreaterThanMinusOne() {
        assertEquals("number > -1", SettingGuards.violation("power_creep.multiplier", -1.0));
        assertEquals("number > -1", SettingGuards.violation("power_creep.multiplier", -2.5));
        assertNull(SettingGuards.violation("power_creep.multiplier", -0.999));
        assertNull(SettingGuards.violation("power_creep.multiplier", 0.125));
    }

    @Test
    void evolutionParamsAreGuarded() {
        assertEquals("integer >= 1", SettingGuards.violation("mob_evolution.income_evolution_base", 0));
        assertNull(SettingGuards.violation("mob_evolution.income_evolution_base", 1));

        assertEquals("number > 1", SettingGuards.violation("mob_evolution.cost_multiplier", 1.0));
        assertEquals("number > 1", SettingGuards.violation("mob_evolution.cost_multiplier", 0.5));
        assertNull(SettingGuards.violation("mob_evolution.cost_multiplier", 1.7));

        assertEquals("integer >= 1",
                SettingGuards.violation("summoning_bonus.max_summons_for_bonus", 0));
        assertNull(SettingGuards.violation("summoning_bonus.max_summons_for_bonus", 1));
    }

    @Test
    void refundRatioMustStayWithinZeroAndOne() {
        assertEquals("number between 0 and 1", SettingGuards.violation("economy.sell_refund_ratio", -0.01));
        assertEquals("number between 0 and 1", SettingGuards.violation("economy.sell_refund_ratio", 1.01));
        assertNull(SettingGuards.violation("economy.sell_refund_ratio", 0.0));
        assertNull(SettingGuards.violation("economy.sell_refund_ratio", 1.0));
        assertNull(SettingGuards.violation("economy.sell_refund_ratio", 0.5));
    }

    @Test
    void integerRulesRejectFractionsAndNonFiniteNumbers() {
        assertEquals("integer >= 1", SettingGuards.violation("game.max_towers_per_lane", 1.5));
        assertEquals("number > -1", SettingGuards.violation("power_creep.multiplier", Double.NaN));
        assertEquals("number > -1", SettingGuards.violation("power_creep.multiplier",
                Double.POSITIVE_INFINITY));
    }

    @Test
    void guardedNumericKeysRejectNonNumericValues() {
        assertEquals("integer >= 1", SettingGuards.violation("game.lives", "abc"));
        assertEquals("number > -1", SettingGuards.violation("power_creep.multiplier", "NaN"));
    }

    @Test
    void unguardedOrNullValuesPassThrough() {
        assertNull(SettingGuards.violation("language.default", "en"));
        assertNull(SettingGuards.violation("game.lives", null));
        assertFalse(SettingGuards.isGuarded("language.default"));
        assertTrue(SettingGuards.isGuarded("game.lives"));
    }

    @Test
    void describeExplainsTheExpectedRange() {
        assertEquals("integer >= 1", SettingGuards.describe("game.income_period_seconds"));
        assertEquals("number between 0 and 1", SettingGuards.describe("economy.sell_refund_ratio"));
        assertNull(SettingGuards.describe("language.default"));
    }

    @Test
    void matchRoundsMustStayBetweenOneAndNine() {
        assertEquals("integer between 1 and 9", SettingGuards.violation("game.rounds", 0));
        assertEquals("integer between 1 and 9", SettingGuards.violation("game.rounds", 10));
        assertEquals("integer between 1 and 9", SettingGuards.violation("game.rounds", 1.5));
        assertNull(SettingGuards.violation("game.rounds", 1));
        assertNull(SettingGuards.violation("game.rounds", 3));
        assertNull(SettingGuards.violation("game.rounds", 9));
        assertEquals("integer between 1 and 9", SettingGuards.describe("game.rounds"));
    }

    @Test
    void maxEvolutionHasAnUpperBoundSoTheLoopCannotBeUnbounded() {
        assertEquals("integer between 0 and 1000",
                SettingGuards.violation("mob_evolution.max_evolution", 1001));
        assertNull(SettingGuards.violation("mob_evolution.max_evolution", 1000));
        assertNull(SettingGuards.violation("mob_evolution.max_evolution", 0));
    }
}
