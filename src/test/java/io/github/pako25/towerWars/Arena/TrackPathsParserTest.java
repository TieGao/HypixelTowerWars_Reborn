package io.github.pako25.towerWars.Arena;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Tests the per-lane path parser. Like TrackBoundsParserTest this touches no
 * Bukkit type, so it runs with plain JUnit outside paperweight's remapped
 * runtime.
 */
class TrackPathsParserTest {

    @Test
    void parsesAValidLaneWithMultiplePaths() {
        List<?> raw = List.of(
                List.of(List.of(0, 1, 0), List.of(0, 1, -13), List.of(2, 1, -13)),
                List.of(List.of(0, 1, 0), List.of(0, 1, -13)));

        List<List<int[]>> parsed = TrackPathsParser.parsePaths(raw);

        assertNotNull(parsed);
        assertEquals(2, parsed.size());
        assertEquals(3, parsed.get(0).size());
        assertArrayEquals(new int[]{0, 1, -13}, parsed.get(0).get(1));
        assertEquals(2, parsed.get(1).size());
    }

    @Test
    void rejectsPathsWithFewerThanTwoWaypoints() {
        List<?> raw = List.of(List.of(List.of(0, 1, 0)));
        assertNull(TrackPathsParser.parsePaths(raw));
    }

    @Test
    void rejectsMalformedCoordinates() {
        // only two numbers
        assertNull(TrackPathsParser.parsePaths(List.of(List.of(
                List.of(0, 1), List.of(0, 1, 2)))));
        // a string instead of [x, y, z]
        assertNull(TrackPathsParser.parsePaths(List.of(List.of(
                "nope", List.of(0, 1, 2)))));
        // a non-numeric value
        assertNull(TrackPathsParser.parsePaths(List.of(List.of(
                List.of("x", 1, 2), List.of(0, 1, 2)))));
        // a fractional coordinate must not be silently truncated
        assertNull(TrackPathsParser.parsePaths(List.of(List.of(
                List.of(0.5, 1, 0), List.of(0, 1, 2)))));
    }

    @Test
    void rejectsNonListPathEntriesAndEmptyInput() {
        assertNull(TrackPathsParser.parsePaths(List.of("not-a-path")));
        assertNull(TrackPathsParser.parsePaths(List.of()));
        assertNull(TrackPathsParser.parsePaths(null));
    }

    @Test
    void acceptsNumbersLoadedFromYaml() {
        // SnakeYAML may hand back Integer or Long; both must be accepted.
        List<?> raw = List.of(List.of(
                List.of(0L, 1L, 0L),
                List.of(0L, 1L, -13L)));
        List<List<int[]>> parsed = TrackPathsParser.parsePaths(raw);
        assertNotNull(parsed);
        assertEquals(2, parsed.get(0).size());
    }

    @Test
    void nodeCountsKeepsOneCountPerPath() {
        List<?> raw = List.of(
                List.of(List.of(0, 1, 0), List.of(0, 1, -13), List.of(2, 1, -13)),
                List.of(List.of(0, 1, 0), List.of(0, 1, -13)));
        List<List<int[]>> parsed = TrackPathsParser.parsePaths(raw);
        assertNotNull(parsed);
        assertArrayEquals(new int[]{3, 2}, TrackPathsParser.nodeCounts(parsed));
        assertNull(TrackPathsParser.nodeCounts(null));
    }
}
