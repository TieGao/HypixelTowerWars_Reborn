package io.github.pako25.towerWars.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Tests the dependency-free placeholder substitution in TextFormat.
 *
 * Pure Java, so these run with plain JUnit outside paperweight's remapped
 * runtime.
 *
 * Note on "missing" arguments: only indices that were actually supplied are
 * replaced. A null argument renders as an empty string, while a placeholder
 * whose index is beyond the supplied argument count is left untouched.
 */
class TextFormatTest {

    @Test
    void replacesNumberedPlaceholders() {
        assertEquals("Tower costs 150 gold",
                TextFormat.format("Tower costs {0} gold", 150));
        assertEquals("Player bought Archer for 100",
                TextFormat.format("{0} bought {1} for {2}", "Player", "Archer", 100));
    }

    @Test
    void replacesRepeatedPlaceholdersEverywhere() {
        assertEquals("50/50", TextFormat.format("{0}/{0}", 50));
        assertEquals("a-b-a-b", TextFormat.format("{0}-{1}-{0}-{1}", "a", "b"));
    }

    @Test
    void nullTemplateBecomesEmptyString() {
        assertEquals("", TextFormat.format(null));
        assertEquals("", TextFormat.format(null, "ignored"));
    }

    @Test
    void noArgumentsReturnsTemplateVerbatim() {
        // no args -> placeholders are left untouched (not stripped)
        assertEquals("hello {0} world", TextFormat.format("hello {0} world"));
        // explicit null varargs behaves the same as no varargs
        assertEquals("hello {0}", TextFormat.format("hello {0}", (Object[]) null));
    }

    @Test
    void nullArgumentIsRenderedAsEmpty() {
        assertEquals("x--y", TextFormat.format("x-{0}-y", (Object) null));
        assertEquals("value=", TextFormat.format("value={0}", (Object) null));
    }

    @Test
    void placeholdersBeyondSuppliedArgumentsAreLeftIntact() {
        // only {0} has an argument; {1} and {2} are not touched
        assertEquals("Player bought {1} for {2}",
                TextFormat.format("{0} bought {1} for {2}", "Player"));
        // placeholders are substituted by index, not by order of appearance
        assertEquals("{1} then 42", TextFormat.format("{1} then {0}", 42));
    }

    @Test
    void extraArgumentsAreIgnored() {
        assertEquals("one", TextFormat.format("{0}", "one", "two", "three"));
    }

    @Test
    void leavesUnrelatedBracesAlone() {
        // braces that are not numeric placeholders are never touched
        assertEquals("{name} costs 42 gold",
                TextFormat.format("{name} costs {0} gold", 42));
        // non-placeholder text without any supplied index match is returned as-is
        assertEquals("plain text", TextFormat.format("plain text", "unused"));
    }

    @Test
    void formatsNonStringArgumentsWithToString() {
        assertEquals("true/3.5", TextFormat.format("{0}/{1}", true, 3.5));
    }
}
