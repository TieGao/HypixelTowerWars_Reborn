package io.github.pako25.towerWars.infrastructure.persistence;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class StatsValueTypesTest {

    @Test
    void snapshotPlusDeltaIsImmutableAndUpdatesAllCounters() {
        UUID uuid = UUID.randomUUID();
        StatsSnapshot base = new StatsSnapshot(uuid, "Alice", 1, 2, 3, 4, 5, 6);
        StatsDelta delta = new StatsDelta(uuid, "Alice", 10, 20, 30, 40, 50, 60);

        StatsSnapshot result = base.plus(delta);

        assertEquals(new StatsSnapshot(uuid, "Alice", 11, 22, 33, 44, 55, 66), result);
        assertEquals(new StatsSnapshot(uuid, "Alice", 1, 2, 3, 4, 5, 6), base);
        assertFalse(base.isZero());
        assertTrue(StatsSnapshot.empty(uuid).isZero());
        assertEquals("", StatsSnapshot.empty(uuid).name());
    }

    @Test
    void blankDeltaNameKeepsCurrentSnapshotName() {
        UUID uuid = UUID.randomUUID();
        StatsSnapshot snapshot = new StatsSnapshot(uuid, "StoredName", 1, 0, 0, 0, 0, 0);
        StatsSnapshot updated = snapshot.plus(StatsDelta.of(uuid, "", 1, 0, 0, 0, 0, 0));
        assertEquals("StoredName", updated.name());
        assertEquals(2, updated.gamesWon());
    }

    @Test
    void snapshotAndDeltaRejectMismatchedUuids() {
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        assertThrows(IllegalArgumentException.class,
                () -> StatsSnapshot.empty(first).plus(StatsDelta.of(second, "Bob", 1, 0, 0, 0, 0, 0)));
        assertThrows(IllegalArgumentException.class,
                () -> StatsDelta.of(first, "A", 1, 0, 0, 0, 0, 0)
                        .plus(StatsDelta.of(second, "B", 1, 0, 0, 0, 0, 0)));
        assertThrows(NullPointerException.class, () -> StatsSnapshot.empty(null));
        assertThrows(NullPointerException.class, () -> StatsDelta.of(null, "A", 0, 0, 0, 0, 0, 0));
    }

    @Test
    void deltaPlusCombinesCountersAndPrefersLaterNonEmptyName() {
        UUID uuid = UUID.randomUUID();
        StatsDelta first = StatsDelta.of(uuid, "OldName", 1, 2, 3, 4, 5, 6);
        StatsDelta second = StatsDelta.of(uuid, "", 7, 8, 9, 10, 11, 12);
        StatsDelta combined = first.plus(second);
        assertEquals(new StatsDelta(uuid, "OldName", 8, 10, 12, 14, 16, 18), combined);
        assertTrue(StatsDelta.of(uuid, "", 0, 0, 0, 0, 0, 0).isZero());
    }

    @Test
    void leaderboardKindsCoverAllSixExistingColumns() {
        assertEquals(6, LeaderboardKind.values().length);
        assertEquals("games_won", LeaderboardKind.GAMES_WON.column());
        assertEquals("games_lost", LeaderboardKind.GAMES_LOST.column());
        assertEquals("mob_kills", LeaderboardKind.MOB_KILLS.column());
        assertEquals("towers_placed", LeaderboardKind.TOWERS_PLACED.column());
        assertEquals("gold_spent", LeaderboardKind.GOLD_SPENT.column());
        assertEquals("mobs_sent", LeaderboardKind.MOBS_SENT.column());
        assertEquals(LeaderboardKind.MOB_KILLS, LeaderboardKind.fromColumn("MOB_KILLS"));
        assertNull(LeaderboardKind.fromColumn("unknown"));
        assertEquals(new LeaderboardEntry("Alice", 7), new LeaderboardEntry("Alice", 7));
    }
}
