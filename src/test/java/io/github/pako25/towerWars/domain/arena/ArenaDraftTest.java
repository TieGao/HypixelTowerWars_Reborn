package io.github.pako25.towerWars.domain.arena;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Tests for the mutable edit session: isolation, validation and deep-copy freeze. */
class ArenaDraftTest {

    private static Vec3i p(int x, int y, int z) {
        return new Vec3i(x, y, z);
    }

    private static List<Vec3i> rect(int x1, int x2, int z1, int z2) {
        return List.of(p(x1, 2, z1), p(x2, 2, z1), p(x2, 2, z2), p(x1, 2, z2));
    }

    private static ArenaDefinition validDefinition() {
        return new ArenaDefinition(
                "arena_test", "world", true, p(0, 70, 0), p(1, 66, 1),
                List.of(p(0, 64, 0), p(20, 64, 0)),
                rect(-1, 25, -47, 0),
                List.of(rect(-1, 25, -47, 0), rect(-3, 23, 0, 47)),
                List.of(List.of(p(0, 1, 0), p(0, 1, -13))),
                List.of(
                        List.of(List.of(p(0, 1, 0), p(0, 1, -13))),
                        List.of(List.of(p(0, 1, 0), p(0, 1, 47)))),
                "GRASS_BLOCK");
    }

    @Test
    void draftNeverMutatesSourceDefinition() {
        ArenaDefinition source = validDefinition();
        ArenaDefinition snapshot = new ArenaDefinition(
                source.name(), source.worldName(), source.enabled(), source.lobbyLocation(),
                source.playerSpawn(), source.trackSpawns(), source.trackBounds(),
                source.trackBoundsPerLane(), source.paths(), source.pathsPerLane(),
                source.towerPlaceMaterial());

        ArenaDraft draft = new ArenaDraft(source);
        draft.setEnabled(false);
        draft.setWorldName("other_world");
        draft.setTowerPlaceMaterial("STONE");
        draft.setLobbyLocation(p(9, 9, 9));
        draft.addTrackSpawn(p(40, 64, 0));
        draft.setTrackBounds(rect(0, 10, 0, 10));
        draft.setLaneBounds(0, rect(0, 10, 0, 10));
        draft.addWaypoint(0, p(0, 1, -20));
        draft.setLanePaths(1, List.of(List.of(p(1, 1, 0), p(1, 1, 40))));

        assertEquals(snapshot, source, "source definition must remain untouched");
        assertTrue(source.enabled());
        assertEquals("world", source.worldName());
        assertEquals(2, source.trackSpawns().size());
        assertEquals(2, source.paths().get(0).size());

        ArenaDefinition frozen = draft.freeze();
        assertNotEquals(source, frozen);
        assertFalse(frozen.enabled());
        assertEquals("other_world", frozen.worldName());
        assertEquals("STONE", frozen.towerPlaceMaterial());
        assertEquals(3, frozen.trackSpawns().size());
        assertEquals(3, frozen.paths().get(0).size());
    }

    @Test
    void draftGettersAndFreezeAreDeepCopies() {
        ArenaDraft draft = new ArenaDraft(validDefinition());

        assertThrows(UnsupportedOperationException.class, () -> draft.getTrackSpawns().add(p(99, 99, 99)));
        assertThrows(UnsupportedOperationException.class, () -> draft.getTrackBounds().set(0, p(99, 99, 99)));
        assertThrows(UnsupportedOperationException.class, () -> draft.getPaths().get(0).add(p(99, 99, 99)));
        assertThrows(UnsupportedOperationException.class, () -> draft.getTrackBoundsPerLane().get(0).set(0, p(99, 99, 99)));

        ArenaDefinition frozen = draft.freeze();
        assertEquals(validDefinition(), frozen);

        ArenaDefinition snapshot = draft.freeze();
        draft.setTrackBound(0, p(1, 1, 1));
        draft.addWaypoint(0, p(5, 5, 5));
        assertEquals(validDefinition(), snapshot, "an earlier frozen snapshot must stay unchanged");
        assertNotEquals(snapshot, draft.freeze());
    }

    @Test
    void emptyDraftReportsStructuredErrorsAndCanBeRepaired() {
        ArenaDraft draft = ArenaDraft.forNewArena("../evil");
        assertFalse(draft.validate().isValid());
        String errors = draft.validate().joinedErrors("; ");
        assertTrue(errors.contains("arena name"), errors);
        assertTrue(errors.contains("worldName"), errors);
        assertTrue(errors.contains("towerPlaceMaterial"), errors);
        assertTrue(errors.contains("trackSpawns"), errors);
        assertTrue(errors.contains("missing geometry"), errors);

        draft.setName("arena_new");
        draft.setWorldName("world");
        draft.setTowerPlaceMaterial("GRASS_BLOCK");
        draft.addTrackSpawn(p(0, 64, 0));
        draft.addTrackSpawn(p(15, 64, 0));
        draft.setTrackBounds(rect(-1, 1, -1, 1));
        draft.addPath(List.of(p(0, 1, 0), p(0, 1, 10)));

        assertTrue(draft.validate().isValid(), draft.validate().toString());
        assertEquals("arena_new", draft.freeze().name());
        assertEquals(2, draft.freeze().trackSpawns().size());
    }

    @Test
    void draftValidationEnforcesSharedGeometryRules() {
        ArenaDraft draft = new ArenaDraft(validDefinition());

        draft.addTrackBound(p(9, 2, 9)); // 5 corners -> out of range
        assertFalse(draft.validate().isValid());
        assertTrue(draft.validate().joinedErrors("; ").contains("trackBounds: expected exactly 4"));
        draft.removeLastTrackBound();

        draft.setPath(0, List.of(p(0, 1, 0))); // 1 waypoint
        assertFalse(draft.validate().isValid());
        assertTrue(draft.validate().joinedErrors("; ").contains("at least 2 waypoints"));
        draft.setPath(0, List.of(p(0, 1, 0), p(0, 1, -13)));
        assertTrue(draft.validate().isValid(), draft.validate().toString());
    }

    @Test
    void editingPerLaneArenaRequiresEditingOrClearingPerLaneSections() {
        ArenaDraft draft = new ArenaDraft(validDefinition());
        assertTrue(draft.hasPerLaneBounds());
        assertTrue(draft.hasPerLanePaths());

        // The old editor changed shared trackBounds/paths and reported success,
        // while Track kept reading trackBoundsPerLane/pathsPerLane. The draft now
        // exposes both sections explicitly so callers can edit the authoritative one.
        List<Vec3i> newSharedRect = rect(-5, 30, -50, 5);
        draft.setTrackBounds(newSharedRect);
        assertEquals(newSharedRect, draft.getTrackBounds());
        assertEquals(rect(-1, 25, -47, 0), draft.boundsForLane(0),
                "per-lane bounds still win until explicitly edited or cleared");

        draft.setLaneBounds(0, newSharedRect);
        assertEquals(newSharedRect, draft.boundsForLane(0));
        assertEquals(rect(-3, 23, 0, 47), draft.boundsForLane(1));
        assertTrue(draft.validate().isValid(), draft.validate().toString());

        List<List<Vec3i>> newLanePaths = List.of(List.of(p(0, 1, 0), p(0, 1, -20)));
        draft.setLanePaths(1, newLanePaths);
        assertEquals(newLanePaths, draft.pathsForLane(1));
        assertEquals(newLanePaths, draft.freeze().pathsForLane(1));

        draft.clearPerLaneBounds();
        draft.clearPerLanePaths();
        assertFalse(draft.hasPerLaneBounds());
        assertFalse(draft.hasPerLanePaths());
        assertEquals(newSharedRect, draft.boundsForLane(0));
        assertEquals(newSharedRect, draft.freeze().boundsForLane(1));
        assertTrue(draft.validate().isValid(), draft.validate().toString());
    }

    @Test
    void perLaneCountMismatchIsCaughtByDraftValidate() {
        ArenaDraft draft = new ArenaDraft(validDefinition());
        draft.addTrackSpawn(p(40, 64, 0)); // 3 lanes, but only 2 per-lane sections
        ValidationResult result = draft.validate();
        assertFalse(result.isValid());
        assertTrue(result.joinedErrors("; ").contains("trackBoundsPerLane: expected 3"), result.toString());
        assertTrue(result.joinedErrors("; ").contains("pathsPerLane: expected 3"), result.toString());
    }

    @Test
    void setterGuardsRejectOutOfRangeOperations() {
        ArenaDraft draft = new ArenaDraft(validDefinition());
        assertThrows(IndexOutOfBoundsException.class, () -> draft.addWaypoint(9, p(0, 1, 0)));
        assertThrows(IllegalStateException.class, () -> new ArenaDraft().removeLastTrackSpawn());
        assertNull(new ArenaDraft().getTrackSpawns());
        assertTrue(new ArenaDraft().validate().errors().size() >= 5);
    }
}
