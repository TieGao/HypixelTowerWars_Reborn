package io.github.pako25.towerWars.domain.arena;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Tests for the immutable arena model, per-lane geometry and YAML round-trip. */
class ArenaDefinitionTest {

    /** Battlehold-like mirrored arena: shared legacy sections plus authoritative per-lane sections. */
    private static final String MIRRORED_ARENA_YAML = """
            worldName: "Battlehold"
            enabled: true
            lobbyLocation: [-190, 160, 270]
            playerSpawn: [-190, 156, 265]
            towerPlaceMaterial: GRASS_BLOCK
            trackSpawns:
              - [-190, 155, 265]
              - [-150, 155, 265]
              - [-230, 155, 265]
              - [-248, 155, 150]
              - [-208, 155, 150]
              - [-168, 155, 150]
            trackBounds:
              - [-23, 2, -47]
              - [3, 2, -47]
              - [3, 2, 0]
              - [-23, 2, 0]
            trackBoundsPerLane:
              - - [-23, 2, -47]
                - [3, 2, -47]
                - [3, 2, 0]
                - [-23, 2, 0]
              - - [-23, 2, -47]
                - [3, 2, -47]
                - [3, 2, 0]
                - [-23, 2, 0]
              - - [-23, 2, -47]
                - [3, 2, -47]
                - [3, 2, 0]
                - [-23, 2, 0]
              - - [-25, 2, -47]
                - [1, 2, -47]
                - [1, 2, 0]
                - [-25, 2, 0]
              - - [-25, 2, -47]
                - [1, 2, -47]
                - [1, 2, 0]
                - [-25, 2, 0]
              - - [-25, 2, -47]
                - [1, 2, -47]
                - [1, 2, 0]
                - [-25, 2, 0]
            paths:
              - - [0, 1, 0]
                - [0, 1, -2]
                - [0, 1, -47]
            pathsPerLane:
              - - - [0, 1, 0]
                  - [0, 1, -2]
                  - [0, 1, -47]
                - - [0, 1, 1]
                  - [0, 1, 3]
                  - [0, 1, -47]
              - - - [0, 1, 0]
                  - [0, 1, -2]
                  - [0, 1, -47]
              - - - [0, 1, 0]
                  - [0, 1, -2]
                  - [0, 1, -47]
              - - - [0, 1, 0]
                  - [0, 1, -2]
                  - [0, 1, -47]
              - - - [0, 1, 0]
                  - [0, 1, -2]
                  - [0, 1, -47]
              - - - [0, 1, 0]
                  - [0, 1, -2]
                  - [0, 1, -47]
            """;

    @SuppressWarnings("unchecked")
    private static Map<String, Object> loadYaml(String text) {
        LoaderOptions options = new LoaderOptions();
        options.setAllowDuplicateKeys(false);
        return new Yaml(new SafeConstructor(options)).load(new StringReader(text));
    }

    private static ArenaDefinition mirroredDefinition() {
        return ArenaDefinition.fromYamlMap("arena_battlehold", loadYaml(MIRRORED_ARENA_YAML));
    }

    @Test
    void validRealWorldLikeArenaLoadsAllFields() {
        ArenaDefinition arena = mirroredDefinition();
        assertTrue(arena.validate().isValid(), arena.validate().toString());
        assertEquals("arena_battlehold", arena.name());
        assertEquals("Battlehold", arena.worldName());
        assertTrue(arena.enabled());
        assertEquals(new Vec3i(-190, 160, 270), arena.lobbyLocation());
        assertEquals(new Vec3i(-190, 156, 265), arena.playerSpawn());
        assertEquals("GRASS_BLOCK", arena.towerPlaceMaterial());
        assertEquals(6, arena.trackSpawns().size());
        assertEquals(new Vec3i(-190, 155, 265), arena.trackSpawns().get(0));
        assertTrue(arena.hasPerLaneBounds());
        assertTrue(arena.hasPerLanePaths());
        assertEquals(6, arena.trackBoundsPerLane().size());
        assertEquals(6, arena.pathsPerLane().size());
        assertEquals(2, arena.pathsPerLane().get(0).size());
    }

    @Test
    void perLaneGeometryIsMirroredAndPreemptsSharedGeometry() {
        ArenaDefinition arena = mirroredDefinition();
        List<Vec3i> upper = arena.boundsForLane(0);
        List<Vec3i> lower = arena.boundsForLane(3);
        assertNotEquals(upper, lower);
        assertEquals(-23, upper.get(0).x());
        assertEquals(-25, lower.get(0).x());

        // The lower-row pad at (-24, -40) is outside the shared rectangle but
        // inside lane 3's own rectangle -- the exact bug this model fixes.
        assertFalse(ArenaGeometryValidator.containsXz(arena.trackBounds(), -24, -40));
        assertTrue(ArenaGeometryValidator.containsXz(lower, -24, -40));
        assertEquals(lower, arena.boundsForLane(3));
        assertEquals(arena.pathsPerLane().get(3), arena.pathsForLane(3));
        assertEquals(2, arena.pathsForLane(0).size());
        // Out-of-range lane index falls back to shared geometry.
        assertEquals(arena.trackBounds(), arena.boundsForLane(99));
        assertEquals(arena.paths(), arena.pathsForLane(99));
    }

    @Test
    void yamlLinesAndYamlMapRoundTripLosslessly() {
        ArenaDefinition original = mirroredDefinition();
        for (Map<String, Object> parsed : List.of(
                loadYaml(original.toYaml()),
                original.toYamlMap())) {
            ArenaDefinition copy = ArenaDefinition.fromYamlMap(original.name(), parsed);
            assertEquals(original, copy);
            assertTrue(copy.validate().isValid(), copy.validate().toString());
        }
        assertFalse(original.toYamlLines().isEmpty());
        assertTrue(original.toYaml().endsWith("\n"));
        assertFalse(original.toYamlMap().containsKey("name"),
                "arena name is the file name, not a top-level YAML key");
    }

    @Test
    void sharedOnlyArenaRoundTripOmitsPerLaneSections() {
        Map<String, Object> raw = loadYaml("""
                worldName: "world"
                enabled: false
                lobbyLocation:
                towerPlaceMaterial: GRASS_BLOCK
                trackSpawns:
                  - [0, -60, 0]
                  - [14, -60, 0]
                trackBounds:
                  - [-6, 2, -2]
                  - [6, 2, -2]
                  - [6, 2, 38]
                  - [-6, 2, 38]
                paths:
                  - - [0, 1, 0]
                    - [0, 1, 2]
                    - [-5, 1, 2]
                """);
        ArenaDefinition arena = ArenaDefinition.fromYamlMap("arena_flat", raw);
        assertTrue(arena.validate().isValid(), arena.validate().toString());
        assertNull(arena.lobbyLocation());
        assertNull(arena.playerSpawn());
        assertNull(arena.trackBoundsPerLane());
        assertNull(arena.pathsPerLane());
        assertFalse(arena.hasPerLaneBounds());
        assertFalse(arena.hasPerLanePaths());

        ArenaDefinition reread = ArenaDefinition.fromYamlMap("arena_flat", loadYaml(arena.toYaml()));
        assertEquals(arena, reread);
        assertFalse(reread.toYamlMap().containsKey("trackBoundsPerLane"));
        assertFalse(reread.toYamlMap().containsKey("pathsPerLane"));
    }

    @Test
    void definitionIsDefensivelyImmutable() {
        List<Vec3i> spawns = new ArrayList<>(List.of(new Vec3i(0, 64, 0), new Vec3i(10, 64, 0)));
        List<Vec3i> bounds = new ArrayList<>(List.of(
                new Vec3i(-1, 2, -2), new Vec3i(5, 2, -2),
                new Vec3i(5, 2, 5), new Vec3i(-1, 2, 5)));
        List<List<Vec3i>> paths = new ArrayList<>(List.of(
                new ArrayList<>(List.of(new Vec3i(0, 1, 0), new Vec3i(0, 1, 5)))));
        ArenaDefinition definition = new ArenaDefinition(
                "test_arena", "world", false, null, null,
                spawns, bounds, null, paths, null, "GRASS_BLOCK");

        spawns.clear();
        bounds.set(0, new Vec3i(99, 99, 99));
        paths.get(0).add(new Vec3i(7, 7, 7));

        assertEquals(2, definition.trackSpawns().size());
        assertEquals(new Vec3i(-1, 2, -2), definition.trackBounds().get(0));
        assertEquals(2, definition.paths().get(0).size());

        List<Vec3i> exposed = definition.trackSpawns();
        boolean rejected = false;
        try {
            exposed.add(new Vec3i(1, 1, 1));
        } catch (UnsupportedOperationException expected) {
            rejected = true;
        }
        assertTrue(rejected, "returned lists must be unmodifiable");
    }

    @Test
    void fromYamlMapRejectsInvalidInputWithReadableErrors() {
        Map<String, Object> raw = loadYaml(MIRRORED_ARENA_YAML);
        raw.put("pathsPerLane", List.of(List.of(List.of(List.of(0, 1, 0))))); // 1 waypoint, wrong lane count
        try {
            ArenaDefinition.fromYamlMap("arena_battlehold", raw);
            throw new AssertionError("expected IllegalArgumentException");
        } catch (IllegalArgumentException ex) {
            assertTrue(ex.getMessage().contains("pathsPerLane"), ex.getMessage());
            assertTrue(ex.getMessage().contains("waypoints"), ex.getMessage());
        }
    }

    @Test
    void shippedRealArenaFilesValidateWithSharedValidator() throws IOException {
        String configured = System.getProperty("towerwars.resourcesDir");
        Path resources = configured != null ? Path.of(configured) : Path.of("src", "main", "resources");
        // Walk up to the archive root containing both repos (works for normal
        // checkouts and short subst drives such as T:\ where getParent() is null).
        Path arenaDir = null;
        for (Path cursor = resources.toAbsolutePath().normalize(); cursor != null; cursor = cursor.getParent()) {
            Path candidate = cursor.resolve("09_服务器重建与运行").resolve("配置产物");
            if (Files.isDirectory(candidate)) {
                arenaDir = candidate;
                break;
            }
        }
        Assumptions.assumeTrue(arenaDir != null, "shipped arena directory not present");

        for (String name : List.of("arena_battlehold.yml", "arena_imperial.yml",
                "arena_pretorium.yml", "arena_flat.yml")) {
            Path file = arenaDir.resolve(name);
            Assumptions.assumeTrue(Files.isRegularFile(file), "missing " + file);
            String yaml = Files.readString(file, StandardCharsets.UTF_8);
            Map<String, Object> raw = loadYaml(yaml);
            ValidationResult result = ArenaGeometryValidator.validateYamlMap(raw);
            assertTrue(result.isValid(), name + ": " + result.joinedErrors("; "));
            ArenaDefinition definition = ArenaDefinition.fromYamlMap(
                    name.substring(0, name.length() - 4), raw);
            assertEquals(definition, ArenaDefinition.fromYamlMap(definition.name(),
                    loadYaml(definition.toYaml())));
        }
    }
}
