package io.github.pako25.towerWars.domain.arena;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Pure tests for the shared arena geometry validator. No Bukkit types involved. */
class ArenaGeometryValidatorTest {

    private static Vec3i p(int x, int y, int z) {
        return new Vec3i(x, y, z);
    }

    private static List<Vec3i> upperRect() {
        return List.of(p(-1, 2, -47), p(25, 2, -47), p(25, 2, 0), p(-1, 2, 0));
    }

    /** One lane's YAML path list: a single path with two [x, y, z] waypoints. */
    private static List<?> twoPointLanePaths() {
        return List.of(List.of(List.of(0, 1, 0), List.of(0, 1, -13)));
    }

    /** A minimal valid shared-geometry arena YAML map. */
    private static Map<String, Object> sharedArenaMap() {
        Map<String, Object> raw = new LinkedHashMap<>();
        raw.put("worldName", "world");
        raw.put("enabled", false);
        raw.put("lobbyLocation", List.of(0, 70, 0));
        raw.put("playerSpawn", List.of(1, 65, 2));
        raw.put("towerPlaceMaterial", "GRASS_BLOCK");
        raw.put("trackSpawns", List.of(List.of(0, 64, 0), List.of(20, 64, 0)));
        raw.put("trackBounds", List.of(
                List.of(-1, 2, -47), List.of(25, 2, -47),
                List.of(25, 2, 0), List.of(-1, 2, 0)));
        raw.put("paths", List.of(
                List.of(List.of(0, 1, 0), List.of(0, 1, -13)),
                List.of(List.of(0, 1, 2), List.of(0, 1, -13))));
        return raw;
    }

    @Test
    void toIntAcceptsOnlyFiniteIntegralNumbers() {
        for (Object valid : List.of(3, 3L, (short) 3, (byte) 3, 3.0, 3.0f,
                new BigDecimal("3.0"), new BigInteger("3"))) {
            assertEquals(3, ArenaGeometryValidator.toInt(valid), "expected 3 for " + valid);
        }
        assertEquals(Integer.MIN_VALUE, ArenaGeometryValidator.toInt(new BigDecimal("-2147483648")));
        assertEquals(Integer.MAX_VALUE, ArenaGeometryValidator.toInt(2147483647L));

        for (Object invalid : java.util.Arrays.asList(null, 3.5, 3.5f, Double.NaN,
                Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, "3", Boolean.TRUE,
                Long.MAX_VALUE, new BigDecimal("2147483648"),
                new BigDecimal("1.0000000000000000001"),
                new BigInteger("99999999999999999999"), List.of(3))) {
            assertNull(ArenaGeometryValidator.toInt(invalid), "expected null for " + invalid);
        }
    }

    @Test
    void arenaNameWhitelistIsEnforced() {
        assertTrue(ArenaGeometryValidator.validateArenaName("arena_flat").isValid());
        assertTrue(ArenaGeometryValidator.validateArenaName("Battlehold-2").isValid());
        assertTrue(ArenaGeometryValidator.validateArenaName("A".repeat(64)).isValid());

        for (String bad : new String[]{null, "", "../evil", "arena with space", "arena.b",
                "A".repeat(65), "竞技场", "a:b"}) {
            ValidationResult result = ArenaGeometryValidator.validateArenaName(bad);
            assertFalse(result.isValid(), "name should be rejected: " + bad);
            assertTrue(result.firstError().contains("arena name"), result.toString());
        }
    }

    @Test
    void validSharedArenaPasses() {
        ValidationResult result = ArenaGeometryValidator.validateYamlMap(sharedArenaMap());
        assertTrue(result.isValid(), result.toString());
        assertTrue(result.errors().isEmpty());
    }

    @Test
    void malformedNumberTypesAreReportedWithKeyPath() {
        Map<String, Object> raw = sharedArenaMap();
        List<?> paths = (List<?>) raw.get("paths");
        List<?> firstPath = (List<?>) paths.get(0);
        List<Object> badPoint = new ArrayList<>((List<?>) firstPath.get(0));
        badPoint.set(2, 1.5); // fractional double must not be truncated
        List<Object> badPath = new ArrayList<>(firstPath);
        badPath.set(0, badPoint);
        List<Object> badPaths = new ArrayList<>(paths);
        badPaths.set(0, badPath);
        raw.put("paths", badPaths);
        raw.put("lobbyLocation", List.of("0", 70, 0));

        ValidationResult result = ArenaGeometryValidator.validateYamlMap(raw);
        assertFalse(result.isValid());
        assertTrue(result.joinedErrors("; ").contains("paths[0][0][2]"), result.toString());
        assertTrue(result.joinedErrors("; ").contains("finite integral number"), result.toString());
        assertTrue(result.joinedErrors("; ").contains("lobbyLocation[0]"), result.toString());
    }

    @Test
    void pathsNeedAtLeastTwoWaypointsEverywhere() {
        Map<String, Object> raw = sharedArenaMap();
        raw.put("paths", List.of(List.of(List.of(0, 1, 0))));
        ValidationResult shared = ArenaGeometryValidator.validateYamlMap(raw);
        assertFalse(shared.isValid());
        assertTrue(shared.joinedErrors("; ").contains("at least 2 waypoints"), shared.toString());

        Map<String, Object> perLane = sharedArenaMap();
        perLane.remove("paths");
        perLane.put("pathsPerLane", List.of(
                List.of(List.of(List.of(0, 1, 0))),
                twoPointLanePaths()));
        ValidationResult result = ArenaGeometryValidator.validateYamlMap(perLane);
        assertFalse(result.isValid());
        assertTrue(result.joinedErrors("; ").contains("pathsPerLane[0][0]: path needs at least 2"),
                result.toString());
    }

    @Test
    void rectanglesRequireExactlyFourCornersAndValidShape() {
        assertFalse(ArenaGeometryValidator.isValidRectangle(List.of(p(0, 2, 0), p(1, 2, 0))));
        assertFalse(ArenaGeometryValidator.isValidRectangle(List.of(
                p(0, 2, 0), p(1, 2, 0), p(1, 2, 1), p(0, 2, 1), p(9, 2, 9))));
        assertFalse(ArenaGeometryValidator.isValidRectangle(List.of(
                p(0, 2, 0), p(1, 2, 0), p(1, 2, 0), p(0, 2, 0)))); // degenerate duplicates
        assertTrue(ArenaGeometryValidator.isValidRectangle(upperRect()));

        Map<String, Object> raw = sharedArenaMap();
        raw.put("trackBounds", List.of(List.of(0, 2, 0), List.of(1, 2, 0), List.of(1, 2, 1)));
        ValidationResult result = ArenaGeometryValidator.validateYamlMap(raw);
        assertFalse(result.isValid());
        assertTrue(result.joinedErrors("; ").contains("trackBounds: expected exactly 4"),
                result.toString());
    }

    @Test
    void outOfRangeTrackBoundsAreRejected() {
        // Too many corners (the old editor's Vector[4] array overflow)
        Map<String, Object> fiveCorners = sharedArenaMap();
        List<Object> bounds = new ArrayList<>((List<?>) fiveCorners.get("trackBounds"));
        bounds.add(List.of(9, 2, 9));
        fiveCorners.put("trackBounds", bounds);
        ValidationResult tooMany = ArenaGeometryValidator.validateYamlMap(fiveCorners);
        assertFalse(tooMany.isValid());
        assertTrue(tooMany.joinedErrors("; ").contains("trackBounds: expected exactly 4"));

        // Coordinate outside Minecraft block limits
        Map<String, Object> huge = sharedArenaMap();
        huge.put("trackBounds", List.of(
                List.of(-1, 2, -47), List.of(40_000_000, 2, -47),
                List.of(40_000_000, 2, 0), List.of(-1, 2, 0)));
        ValidationResult outOfRange = ArenaGeometryValidator.validateYamlMap(huge);
        assertFalse(outOfRange.isValid());
        assertTrue(outOfRange.joinedErrors("; ").contains("trackBounds[1]: coordinate")
                        && outOfRange.joinedErrors("; ").contains("out of range"),
                outOfRange.toString());

        // Y outside build height
        Map<String, Object> highY = sharedArenaMap();
        highY.put("trackBounds", List.of(
                List.of(-1, 500, -47), List.of(25, 500, -47),
                List.of(25, 500, 0), List.of(-1, 500, 0)));
        assertFalse(ArenaGeometryValidator.validateYamlMap(highY).isValid());
    }

    @Test
    void spawnCountSanityIsEnforced() {
        Map<String, Object> oneLane = sharedArenaMap();
        oneLane.put("trackSpawns", List.of(List.of(0, 64, 0)));
        assertFalse(ArenaGeometryValidator.validateYamlMap(oneLane).isValid());

        Map<String, Object> sevenLanes = sharedArenaMap();
        List<Object> spawns = new ArrayList<>((List<?>) sevenLanes.get("trackSpawns"));
        for (int i = 2; i < 7; i++) spawns.add(List.of(i * 20, 64, 0));
        sevenLanes.put("trackSpawns", spawns);
        ValidationResult result = ArenaGeometryValidator.validateYamlMap(sevenLanes);
        assertFalse(result.isValid());
        assertTrue(result.joinedErrors("; ").contains("trackSpawns: expected 2..6"), result.toString());
    }

    @Test
    void perLaneBoundsAndPathsCountMustMatchLaneCount() {
        Map<String, Object> raw = sharedArenaMap();
        raw.put("trackSpawns", List.of(
                List.of(0, 64, 0), List.of(20, 64, 0),
                List.of(40, 64, 0), List.of(60, 64, 0),
                List.of(80, 64, 0), List.of(100, 64, 0)));
        List<Object> sixRects = new ArrayList<>();
        List<Object> sixLanePaths = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            sixRects.add(List.of(List.of(-1, 2, -47), List.of(25, 2, -47),
                    List.of(25, 2, 0), List.of(-1, 2, 0)));
            sixLanePaths.add(twoPointLanePaths());
        }
        raw.put("trackBoundsPerLane", sixRects);
        raw.put("pathsPerLane", sixLanePaths);
        assertTrue(ArenaGeometryValidator.validateYamlMap(raw).isValid(),
                ArenaGeometryValidator.validateYamlMap(raw).toString());

        sixRects.removeLast();
        sixLanePaths.removeLast();
        ValidationResult mismatch = ArenaGeometryValidator.validateYamlMap(raw);
        assertFalse(mismatch.isValid());
        String joined = mismatch.joinedErrors("; ");
        assertTrue(joined.contains("trackBoundsPerLane: expected 6 rectangles"), joined);
        assertTrue(joined.contains("pathsPerLane: expected 6 lane path lists"), joined);
    }

    @Test
    void unknownAndInvalidKeysAreReportedClearly() {
        Map<String, Object> raw = sharedArenaMap();
        raw.put("typoKey", 42);
        raw.put("enabled", "true");
        raw.put("worldName", 123);
        raw.put("towerPlaceMaterial", "not a material!");

        ValidationResult result = ArenaGeometryValidator.validateYamlMap(raw);
        assertFalse(result.isValid());
        String joined = result.joinedErrors("; ");
        assertTrue(joined.contains("unknown key 'typoKey'"), joined);
        assertTrue(joined.contains("enabled: expected boolean"), joined);
        assertTrue(joined.contains("worldName: expected string"), joined);
        assertTrue(joined.contains("towerPlaceMaterial:"), joined);
    }

    @Test
    void containmentIgnoresYLikeTrackBoundsParser() {
        assertTrue(ArenaGeometryValidator.containsXz(upperRect(), 0, -20));
        List<Vec3i> highRect = List.of(p(-1, 99, -47), p(25, 99, -47),
                p(25, 99, 0), p(-1, 99, 0));
        assertTrue(ArenaGeometryValidator.containsXz(highRect, 0, -20),
                "a pad on any Y layer counts, matching TrackBoundsParser");
        assertFalse(ArenaGeometryValidator.containsXz(upperRect(), 26, -20));
        assertFalse(ArenaGeometryValidator.containsXz(upperRect(), 0, -48));
    }
}
