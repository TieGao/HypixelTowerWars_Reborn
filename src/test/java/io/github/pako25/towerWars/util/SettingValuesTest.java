package io.github.pako25.towerWars.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Tests the type parsing and YAML scalar encoding used by
 * {@code /towerwars config set}.
 *
 * <p>Pure Java; no Bukkit configuration object is touched.</p>
 */
class SettingValuesTest {

    // ---------------------------------------------------------------- parsing

    @Test
    void parsesIntegersFromIntegerTypedKeys() {
        assertEquals(30, SettingValues.parse(30, "30"));
        assertEquals(-4, SettingValues.parse(30, "  -4  "));
    }

    @Test
    void rejectsTextForIntegerTypedKeys() {
        assertEquals(SettingValues.BAD_TYPE,
                assertThrows(IllegalArgumentException.class,
                        () -> SettingValues.parse(30, "abc")).getMessage());
        assertEquals(SettingValues.BAD_TYPE,
                assertThrows(IllegalArgumentException.class,
                        () -> SettingValues.parse(30, "1.5")).getMessage());
    }

    @Test
    void parsesLongs() {
        assertEquals(9_000_000_000L, SettingValues.parse(1L, "9000000000"));
    }

    @Test
    void parsesBooleansStrictly() {
        assertEquals(Boolean.TRUE, SettingValues.parse(false, "TRUE"));
        assertEquals(Boolean.FALSE, SettingValues.parse(true, "false"));
        assertThrows(IllegalArgumentException.class, () -> SettingValues.parse(true, "yes"));
    }

    @Test
    void parsesFiniteDoubles() {
        assertEquals(0.125, SettingValues.parse(1.0, "0.125"));
        assertEquals(1000.0, SettingValues.parse(1.0, "1e3"));
    }

    @Test
    void rejectsNaNAndInfinityForDecimalKeys() {
        for (String text : new String[]{"NaN", "Infinity", "-Infinity", "1e999"}) {
            IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                    () -> SettingValues.parse(1.0, text));
            assertEquals(SettingValues.OUT_OF_RANGE, error.getMessage());
        }
    }

    @Test
    void plainStringsAreTrimmedAndNullBecomesEmpty() {
        assertEquals("solo", SettingValues.parse("solo", "  solo  "));
        assertEquals("", SettingValues.parse("solo", null));
    }

    // ---------------------------------------------------------------- rendering

    @Test
    void stringsAreAlwaysDoubleQuotedAndEscaped() {
        assertEquals("\"solo\"", SettingValues.format("solo"));
        assertEquals("\"a\\\\b\"", SettingValues.format("a\\b"));
        assertEquals("\"a\\\"b\"", SettingValues.format("a\"b"));
        assertEquals("\"a#b\"", SettingValues.format("a#b"));
        assertEquals("\"line1\\nline2\"", SettingValues.format("line1\nline2"));
        assertEquals("\"tab\\there\"", SettingValues.format("tab\there"));
    }

    @Test
    void numbersAndBooleansStayPlainScalars() {
        assertEquals("30", SettingValues.format(30));
        assertEquals("0.125", SettingValues.format(0.125));
        assertEquals("true", SettingValues.format(Boolean.TRUE));
    }
}
