package io.github.pako25.towerWars.api;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class ApiSnapshotTest {

    private static final UUID MATCH = UUID.randomUUID();
    private static final UUID LANE = UUID.randomUUID();
    private static final UUID ALICE = UUID.randomUUID();
    private static final UUID BOB = UUID.randomUUID();

    private static TowerSnapshot tower(int x, int y, int z) {
        return new TowerSnapshot("ARCHER", 2, 0, 120, 3, 450, 9, "arena_world", x, y, z);
    }

    private static LaneSnapshot lane() {
        return new LaneSnapshot(LANE, 2, "red", List.of(ALICE, BOB), true, true, 10,
                300, 15, 60, 10, 20, 30, 40, List.of(tower(11, 64, 31)));
    }

    @Test
    void laneSnapshotDefensivelyCopiesCollectionsAndAnswersPlacementQueries() {
        List<UUID> mutablePlayers = new ArrayList<>(List.of(ALICE, BOB));
        List<TowerSnapshot> mutableTowers = new ArrayList<>(List.of(tower(11, 64, 31)));
        LaneSnapshot lane = new LaneSnapshot(LANE, 2, "red", mutablePlayers, true, true, 10,
                300, 15, 60, 10, 20, 30, 40, mutableTowers);

        mutablePlayers.clear();
        mutableTowers.add(tower(12, 64, 31));

        assertEquals(List.of(ALICE, BOB), lane.players());
        assertEquals(1, lane.towerCount());
        assertThrows(UnsupportedOperationException.class, () -> lane.players().add(UUID.randomUUID()));
        assertThrows(UnsupportedOperationException.class, () -> lane.towers().add(tower(13, 64, 31)));

        assertTrue(lane.containsPlayer(ALICE));
        assertFalse(lane.containsPlayer(null));
        assertTrue(lane.isWithinBounds(10, 30));
        assertTrue(lane.isWithinBounds(20, 40));
        assertFalse(lane.isWithinBounds(9, 30));
        assertFalse(lane.isWithinBounds(10, 41));
        assertTrue(lane.hasTowerAt(11, 64, 31));
        assertFalse(lane.hasTowerAt(11, 65, 31));
    }

    @Test
    void matchSnapshotDefensivelyCopiesAndFindsLanesAndPlayers() {
        List<LaneSnapshot> mutableLanes = new ArrayList<>(List.of(lane()));
        List<UUID> mutableSpectators = new ArrayList<>(List.of(BOB));
        MatchSnapshot match = new MatchSnapshot(MATCH, "arena1", GameMode.TEAM, 2, false,
                120, 7, 1, 1, mutableLanes, mutableSpectators);

        mutableLanes.clear();
        mutableSpectators.clear();

        assertEquals(1, match.lanes().size());
        assertEquals(List.of(BOB), match.spectatorIds());
        assertEquals(Optional.of(LANE), match.getLane(LANE).map(LaneSnapshot::laneId));
        assertTrue(match.getLane(UUID.randomUUID()).isEmpty());
        assertTrue(match.getLane(null).isEmpty());
        assertEquals(Optional.of(LANE), match.getLaneOf(ALICE).map(LaneSnapshot::laneId));
        assertTrue(match.getLaneOf(null).isEmpty());
        assertEquals(List.of(ALICE, BOB), match.getPlayerIds());
        assertThrows(UnsupportedOperationException.class, () -> match.lanes().clear());
        assertThrows(UnsupportedOperationException.class, () -> match.spectatorIds().clear());
    }

    @Test
    void queueSnapshotDefensivelyCopiesPlayers() {
        List<UUID> mutable = new ArrayList<>(List.of(ALICE));
        QueueSnapshot queue = new QueueSnapshot("arena1", GameMode.SOLO, 1, 2, 6, 6,
                mutable, false, true, 9);
        mutable.add(BOB);

        assertEquals(List.of(ALICE), queue.players());
        assertEquals(1, queue.size());
        assertTrue(queue.containsPlayer(ALICE));
        assertFalse(queue.containsPlayer(BOB));
        assertFalse(queue.containsPlayer(null));
        assertTrue(queue.countingDown());
        assertEquals(9, queue.countdownSeconds());
        assertThrows(UnsupportedOperationException.class, () -> queue.players().add(BOB));
    }

    @Test
    void playerSessionSnapshotReportsActivityFromStatus() {
        PlayerSessionSnapshot playing = new PlayerSessionSnapshot(ALICE, "Alice", true, PlayerStatus.PLAYING,
                "arena1", MATCH, LANE, 75, 5, 30, "fireball", 0);
        assertTrue(playing.isActive());
        assertEquals("fireball", playing.skillId());

        PlayerSessionSnapshot idle = new PlayerSessionSnapshot(ALICE, "Alice", true, PlayerStatus.IDLE,
                null, null, null, 0, 0, 30, null, 0);
        assertFalse(idle.isActive());
        assertNull(idle.matchId());
        assertNull(idle.laneId());
        assertNull(idle.skillId());
    }

    @Test
    void reconnectSnapshotCarriesLaneAndTiming() {
        ReconnectSnapshot reconnect = new ReconnectSnapshot(ALICE, "Alice", MATCH, LANE, 6000L, 299);
        assertEquals(MATCH, reconnect.matchId());
        assertEquals(LANE, reconnect.laneId());
        assertEquals(6000L, reconnect.expiresAtTick());
        assertEquals(299, reconnect.remainingSeconds());
    }

    @Test
    void recordsRejectNullRequiredFieldsAndEnumsExposeStableKeys() {
        assertThrows(NullPointerException.class, () -> new TowerSnapshot(null, 1, 0, 0, 0, 0, 0, "w", 0, 0, 0));
        assertThrows(NullPointerException.class, () -> new TowerSnapshot("ARCHER", 1, 0, 0, 0, 0, 0, null, 0, 0, 0));
        assertThrows(NullPointerException.class, () -> new LaneSnapshot(null, 0, "red", List.of(), false, true,
                1, 0, 0, 1, 0, 0, 0, 0, List.of()));
        assertThrows(NullPointerException.class, () -> new MatchSnapshot(MATCH, "arena", null, 1, false,
                0, 0, 0, 0, List.of(), List.of()));
        assertThrows(NullPointerException.class, () -> new QueueSnapshot("arena", null, 1, 2, 6, 6,
                List.of(), false, false, 0));
        assertThrows(NullPointerException.class, () -> new ArenaSnapshot(null, true, true, false, false, 0, 0, null));
        assertThrows(NullPointerException.class, () -> new PlayerSessionSnapshot(ALICE, null, false, null,
                null, null, null, 0, 0, 0, null, 0));
        assertThrows(NullPointerException.class, () -> new ReconnectSnapshot(ALICE, null, null, LANE, 0, 0));

        assertEquals("solo", GameMode.SOLO.key());
        assertEquals("team", GameMode.TEAM.key());
        assertEquals(7, PlayerStatus.values().length);
        assertEquals(7, MatchEndReason.values().length);
        assertEquals(2, TowerUpgradeKind.values().length);
        assertEquals(3, PartyDisbandCause.values().length);
    }

    @Test
    void arenaSnapshotAllowsMissingMatchAndRejectsMissingName() {
        ArenaSnapshot free = new ArenaSnapshot("arena1", true, true, false, false, 0, 6, null);
        assertNull(free.matchId());
        assertTrue(free.free());
        ArenaSnapshot busy = new ArenaSnapshot("arena1", true, false, false, true, 2, 6, MATCH);
        assertEquals(MATCH, busy.matchId());
        assertThrows(NullPointerException.class, () -> new ArenaSnapshot(null, true, true, false, false, 0, 0, null));
    }
}
