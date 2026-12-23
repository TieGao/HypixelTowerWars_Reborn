package io.github.pako25.towerWars.Arena;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests the rectangle parsing behind per-lane tower bounds.
 *
 * These exercise TrackBoundsParser only, which touches no Bukkit type, so the
 * test runs without a server and without paperweight's remapped runtime.
 */
class TrackBoundsParserTest {

    /** The rectangle Battlehold's upper row uses (lane 0, shipped config). */
    private static final List<?> UPPER = List.of(
            List.of(-1, 2, -47),
            List.of(25, 2, -47),
            List.of(25, 2, 0),
            List.of(-1, 2, 0));

    /** The mirrored rectangle Battlehold's lower row needs. */
    private static final List<?> LOWER = List.of(
            List.of(-25, 2, -47),
            List.of(1, 2, -47),
            List.of(1, 2, 0),
            List.of(-25, 2, 0));

    @Test
    void parsesAFourPointRectangle() {
        int[][] rect = TrackBoundsParser.parseRect(UPPER);
        assertEquals(4, rect.length);
        assertEquals(-1, rect[0][0]);
        assertEquals(2, rect[0][1]);
        assertEquals(-47, rect[0][2]);
        assertEquals(25, rect[2][0]);
        assertEquals(0, rect[2][2]);
    }

    @Test
    void upperAndLowerRectanglesAreMirrored() {
        int[][] upper = TrackBoundsParser.parseRect(UPPER);
        int[][] lower = TrackBoundsParser.parseRect(LOWER);
        // the whole point of per-lane bounds: the two rows are NOT the same rect
        assertEquals(-1, upper[0][0]);
        assertEquals(-25, lower[0][0]);
        assertEquals(25, upper[1][0]);
        assertEquals(1, lower[1][0]);
    }

    @Test
    void rejectsWrongPointCount() {
        assertNull(TrackBoundsParser.parseRect(List.of(List.of(0, 0, 0), List.of(1, 0, 0))));
        assertNull(TrackBoundsParser.parseRect(List.of(
                List.of(0, 0, 0), List.of(1, 0, 0), List.of(1, 0, 1),
                List.of(0, 0, 1), List.of(9, 9, 9))));
        assertNull(TrackBoundsParser.parseRect(List.of()));
        assertNull(TrackBoundsParser.parseRect(null));
    }

    @Test
    void rejectsMalformedPoints() {
        // coordinate list too short
        assertNull(TrackBoundsParser.parseRect(List.of(
                List.of(0, 0), List.of(1, 0, 0), List.of(1, 0, 1), List.of(0, 0, 1))));
        // entry is not a list at all
        assertNull(TrackBoundsParser.parseRect(List.of(
                "nope", List.of(1, 0, 0), List.of(1, 0, 1), List.of(0, 0, 1))));
        // non-integer coordinate
        assertNull(TrackBoundsParser.parseRect(List.of(
                List.of(0.5, 0, 0), List.of(1, 0, 0), List.of(1, 0, 1), List.of(0, 0, 1))));
    }

    /**
     * Reproduces the bug this feature exists for: with one shared rectangle the
     * lower row's grass pads fall outside it, so players cannot place towers.
     */
    @Test
    void sharedRectMissesLowerRowButPerLaneRectDoesNot() {
        int[][] shared = TrackBoundsParser.parseRect(UPPER);
        int[][] lower = TrackBoundsParser.parseRect(LOWER);

        // A lower-row pad measured from the real Battlehold map, relative to its
        // lane spawn. It sits at x=-24, outside the shared rect's x >= -1.
        int padX = -24;
        int padZ = -40;

        assertFalse(TrackBoundsParser.containsXz(shared, padX, padZ),
                "shared rect must NOT cover the mirrored lane's pad (this is the bug)");
        assertTrue(TrackBoundsParser.containsXz(lower, padX, padZ),
                "per-lane rect must cover the mirrored lane's pad (this is the fix)");
    }

    @Test
    void containmentIgnoresY() {
        int[][] rect = TrackBoundsParser.parseRect(UPPER);
        // the plugin only compares X and Z, so a pad two layers up still counts
        assertTrue(TrackBoundsParser.containsXz(rect, 0, -20));
        assertFalse(TrackBoundsParser.containsXz(rect, 26, -20));
        assertFalse(TrackBoundsParser.containsXz(rect, 0, -48));
    }
}
