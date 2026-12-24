package io.github.pako25.towerWars.infrastructure.persistence;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class SqliteStatsRepositoryTest {

    @TempDir
    Path tempDir;

    private Path dbFile() {
        return tempDir.resolve("stats.db");
    }

    @Test
    void startCreatesFullSchemaAndMigratesOlderSingleColumnTable() throws Exception {
        Path db = dbFile();
        UUID legacyUuid = UUID.randomUUID();
        executeSql(db, "CREATE TABLE player_stats (uuid TEXT PRIMARY KEY)");
        executeSql(db, "INSERT INTO player_stats (uuid) VALUES ('" + legacyUuid + "')");

        SqliteStatsRepository repository = new SqliteStatsRepository(db);
        try {
            repository.start();
            repository.start(); // idempotent

            Set<String> columns = readColumns(db);
            assertEquals(Set.of("uuid", "name", "games_won", "games_lost", "mob_kills",
                    "towers_placed", "gold_spent", "mobs_sent"), columns);
            assertEquals(List.of(1, 2), readSchemaVersions(db));

            repository.submit(StatsDelta.of(legacyUuid, "Legacy", 3, 1, 2, 4, 50, 6));
            repository.flush();

            assertEquals(new StatsSnapshot(legacyUuid, "Legacy", 3, 1, 2, 4, 50, 6), readRow(db, legacyUuid));
            assertEquals(1, rowCount(db));
        } finally {
            repository.close();
        }
    }

    @Test
    void migrationFromOlderSingleStatColumnPreservesExistingRows() throws Exception {
        Path db = dbFile();
        UUID uuid = UUID.randomUUID();
        executeSql(db, "CREATE TABLE player_stats (uuid TEXT PRIMARY KEY, games_won INTEGER NOT NULL DEFAULT 0)");
        executeSql(db, "INSERT INTO player_stats (uuid, games_won) VALUES ('" + uuid + "', 7)");

        SqliteStatsRepository repository = new SqliteStatsRepository(db);
        repository.start();
        repository.submit(StatsDelta.of(uuid, "", 0, 0, 2, 0, 0, 0));
        repository.flush();
        repository.close();

        assertEquals(new StatsSnapshot(uuid, "", 7, 0, 2, 0, 0, 0), readRow(db, uuid));

        // Restarting over the migrated database must be idempotent and keep all counters.
        SqliteStatsRepository restarted = new SqliteStatsRepository(db);
        restarted.start();
        restarted.submit(StatsDelta.of(uuid, "ReturningPlayer", 1, 0, 0, 0, 0, 0));
        restarted.close();

        assertEquals(new StatsSnapshot(uuid, "ReturningPlayer", 8, 0, 2, 0, 0, 0), readRow(db, uuid));
        assertEquals(List.of(1, 2), readSchemaVersions(db));
        assertEquals(1, rowCount(db));
    }

    @Test
    void asyncPreloadLoadsPersistedStatsAndMergesUnflushedDeltas() throws Exception {
        Path db = dbFile();
        UUID uuid = UUID.randomUUID();
        UUID unknown = UUID.randomUUID();
        SqliteStatsRepository repository = new SqliteStatsRepository(db, Duration.ofMillis(200), 10,
                Duration.ofSeconds(5));
        try {
            repository.start();
            executeSql(db, "INSERT INTO player_stats (uuid, name, games_won, games_lost, mob_kills, "
                    + "towers_placed, gold_spent, mobs_sent) VALUES ('" + uuid
                    + "', 'Seeded', 5, 4, 3, 2, 1, 0)");

            assertTrue(repository.snapshot(uuid).isZero());
            repository.preload(uuid);
            repository.flush(); // single-worker FIFO barrier: preload has completed
            assertEquals(new StatsSnapshot(uuid, "Seeded", 5, 4, 3, 2, 1, 0), repository.snapshot(uuid));

            repository.preload(unknown);
            repository.flush();
            assertTrue(repository.snapshot(unknown).isZero());

            // A pending delta submitted before preload must not be lost or double-counted.
            repository.submit(StatsDelta.of(uuid, "Seeded", 2, 0, 0, 0, 0, 0));
            repository.preload(uuid);
            repository.flush();
            assertEquals(new StatsSnapshot(uuid, "Seeded", 7, 4, 3, 2, 1, 0), repository.snapshot(uuid));
            assertEquals(new StatsSnapshot(uuid, "Seeded", 7, 4, 3, 2, 1, 0), readRow(db, uuid));
        } finally {
            repository.close();
        }
    }

    @Test
    void onConflictUpsertPreservesNameAndIncrementsCountersInsteadOfReplacing() throws Exception {
        Path db = dbFile();
        UUID uuid = UUID.randomUUID();
        SqliteStatsRepository repository = new SqliteStatsRepository(db);
        try {
            repository.start();
            repository.submit(StatsDelta.of(uuid, "Alice", 2, 1, 4, 3, 100, 5));
            repository.flush();

            // Blank name from an offline player must keep the stored display name.
            repository.submit(StatsDelta.of(uuid, "", 1, 0, 1, 0, 20, 0));
            repository.flush();
            assertEquals(new StatsSnapshot(uuid, "Alice", 3, 1, 5, 3, 120, 5), readRow(db, uuid));

            // A new non-empty name updates the name without wiping existing counters.
            repository.submit(StatsDelta.of(uuid, "AliceRenamed", 1, 0, 0, 0, 0, 1));
            repository.flush();
            assertEquals(new StatsSnapshot(uuid, "AliceRenamed", 4, 1, 5, 3, 120, 6), readRow(db, uuid));
            assertEquals(1, rowCount(db));
        } finally {
            repository.close();
        }
    }

    @Test
    void leaderboardsAreOrderedDescendingRespectLimitAndAreImmutable() throws Exception {
        Path db = dbFile();
        SqliteStatsRepository repository = new SqliteStatsRepository(db, Duration.ofMillis(50), 10,
                Duration.ofSeconds(5));
        try {
            repository.start();
            UUID a = UUID.randomUUID();
            UUID b = UUID.randomUUID();
            UUID c = UUID.randomUUID();
            UUID d = UUID.randomUUID();
            repository.submit(StatsDelta.of(a, "A", 1, 9, 2, 8, 30, 4));
            repository.submit(StatsDelta.of(b, "B", 7, 3, 9, 1, 10, 9));
            repository.submit(StatsDelta.of(c, "C", 4, 6, 5, 5, 40, 2));
            repository.submit(StatsDelta.of(d, "D", 9, 1, 1, 9, 20, 6));
            repository.flush();

            assertEquals(List.of(new LeaderboardEntry("D", 9), new LeaderboardEntry("B", 7)),
                    repository.leaderboard(LeaderboardKind.GAMES_WON, 2));
            assertTrue(repository.leaderboard(LeaderboardKind.GAMES_WON, 0).isEmpty());
            assertEquals(4, repository.leaderboard(LeaderboardKind.GAMES_WON, 10).size());
            assertEquals(4, repository.leaderboard(LeaderboardKind.GAMES_WON, 100).size());

            for (LeaderboardKind kind : LeaderboardKind.values()) {
                List<LeaderboardEntry> entries = repository.leaderboard(kind, 10);
                assertEquals(4, entries.size(), kind.name());
                for (int i = 1; i < entries.size(); i++) {
                    assertTrue(entries.get(i - 1).value() >= entries.get(i).value(), kind.name());
                }
                assertThrows(UnsupportedOperationException.class, () -> entries.add(new LeaderboardEntry("X", 1)));
            }
            assertEquals(List.of(new LeaderboardEntry("A", 9), new LeaderboardEntry("C", 6)),
                    repository.leaderboard(LeaderboardKind.GAMES_LOST, 2));
            assertEquals(List.of(new LeaderboardEntry("B", 9), new LeaderboardEntry("C", 5)),
                    repository.leaderboard(LeaderboardKind.MOB_KILLS, 2));
            assertEquals(List.of(new LeaderboardEntry("D", 9), new LeaderboardEntry("A", 8)),
                    repository.leaderboard(LeaderboardKind.TOWERS_PLACED, 2));
            assertEquals(List.of(new LeaderboardEntry("C", 40), new LeaderboardEntry("A", 30)),
                    repository.leaderboard(LeaderboardKind.GOLD_SPENT, 2));
            assertEquals(List.of(new LeaderboardEntry("B", 9), new LeaderboardEntry("D", 6)),
                    repository.leaderboard(LeaderboardKind.MOBS_SENT, 2));
        } finally {
            repository.close();
        }
    }

    @Test
    void concurrentDeltaAccumulationHasNoLostUpdates() throws Exception {
        Path db = dbFile();
        UUID shared = UUID.randomUUID();
        UUID other = UUID.randomUUID();
        SqliteStatsRepository repository = new SqliteStatsRepository(db);
        repository.start();

        int threads = 8;
        int perThread = 125;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch gate = new CountDownLatch(1);
        List<Future<?>> futures = new ArrayList<>();
        try {
            for (int t = 0; t < threads; t++) {
                final int index = t;
                futures.add(pool.submit(() -> {
                    gate.await();
                    for (int i = 0; i < perThread; i++) {
                        repository.submit(StatsDelta.of(shared, "Shared", 1, 1, 1, 1, 2, 1));
                        if (index == 0 && i % 25 == 0) {
                            repository.submit(StatsDelta.of(other, "Other", 0, 0, 1, 0, 0, 0));
                        }
                    }
                    return null;
                }));
            }
            gate.countDown();
            for (Future<?> future : futures) future.get(30, TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
            assertTrue(pool.awaitTermination(10, TimeUnit.SECONDS));
        }
        // Close flushes any remaining debounced batch.
        repository.close();

        int total = threads * perThread;
        StatsSnapshot expected = new StatsSnapshot(shared, "Shared", total, total, total, total, total * 2, total);
        assertEquals(expected, readRow(db, shared));
        assertEquals(expected, repository.snapshot(shared));
        assertEquals(perThread / 25, readRow(db, other).mobKills());
        assertEquals(2, rowCount(db));
    }

    @Test
    void closeFlushesPendingDeltasWithBoundedWaitAndIsIdempotent() throws Exception {
        Path db = dbFile();
        UUID uuid = UUID.randomUUID();
        // Long debounce ensures the delta is still pending when close() is called.
        SqliteStatsRepository repository = new SqliteStatsRepository(db, Duration.ofSeconds(30), 10,
                Duration.ofSeconds(3));
        repository.start();
        repository.submit(StatsDelta.of(uuid, "Closer", 9, 2, 3, 4, 50, 6));

        long startedNanos = System.nanoTime();
        repository.close();
        long elapsedMillis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedNanos);
        assertTrue(elapsedMillis < 3_000, "close() waited too long: " + elapsedMillis + "ms");

        assertEquals(new StatsSnapshot(uuid, "Closer", 9, 2, 3, 4, 50, 6), readRow(db, uuid));
        assertEquals(new StatsSnapshot(uuid, "Closer", 9, 2, 3, 4, 50, 6), repository.snapshot(uuid));

        repository.close(); // idempotent
        repository.flush(); // must not throw or hang after close
        assertThrows(IllegalStateException.class,
                () -> repository.submit(StatsDelta.of(uuid, "Closer", 1, 0, 0, 0, 0, 0)));
    }

    @Test
    void repeatedFlushesAndCloseNeverDuplicateUpdates() throws Exception {
        Path db = dbFile();
        UUID uuid = UUID.randomUUID();
        SqliteStatsRepository repository = new SqliteStatsRepository(db, Duration.ofMillis(100), 10,
                Duration.ofSeconds(5));
        repository.start();
        repository.submit(StatsDelta.of(uuid, "Exact", 1, 2, 3, 4, 5, 6));
        repository.flush();
        repository.flush();
        repository.close();
        repository.flush();

        assertEquals(new StatsSnapshot(uuid, "Exact", 1, 2, 3, 4, 5, 6), readRow(db, uuid));
        assertEquals(1, rowCount(db));
    }

    @Test
    void submitAutoStartsAndUnknownUuidReturnsZeroSnapshot() throws Exception {
        Path db = dbFile();
        UUID uuid = UUID.randomUUID();
        SqliteStatsRepository repository = new SqliteStatsRepository(db);
        try {
            assertTrue(repository.snapshot(UUID.randomUUID()).isZero());
            assertTrue(repository.leaderboard(LeaderboardKind.GAMES_WON, 5).isEmpty());

            repository.submit(StatsDelta.of(uuid, "Auto", 1, 0, 0, 0, 0, 0));
            assertEquals(1, repository.snapshot(uuid).gamesWon());
            repository.flush();
            assertEquals(new StatsSnapshot(uuid, "Auto", 1, 0, 0, 0, 0, 0), readRow(db, uuid));
        } finally {
            repository.close();
        }
    }

    // ------------------------------------------------------------------
    // Test-side JDBC helpers (independent connections for assertions only)
    // ------------------------------------------------------------------

    private static Connection openConnection(Path db) throws SQLException {
        Connection connection = DriverManager.getConnection("jdbc:sqlite:" + db.toAbsolutePath().normalize());
        try (Statement st = connection.createStatement()) {
            st.execute("PRAGMA busy_timeout = 5000");
        }
        return connection;
    }

    private static void executeSql(Path db, String sql) throws SQLException {
        try (Connection connection = openConnection(db);
             Statement st = connection.createStatement()) {
            st.execute(sql);
        }
    }

    private static StatsSnapshot readRow(Path db, UUID uuid) throws SQLException {
        try (Connection connection = openConnection(db);
             PreparedStatement ps = connection.prepareStatement(
                     "SELECT uuid, name, games_won, games_lost, mob_kills, towers_placed, gold_spent, mobs_sent "
                             + "FROM player_stats WHERE uuid = ?")) {
            ps.setString(1, uuid.toString());
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return null;
                return new StatsSnapshot(uuid, rs.getString("name"),
                        rs.getInt("games_won"), rs.getInt("games_lost"), rs.getInt("mob_kills"),
                        rs.getInt("towers_placed"), rs.getInt("gold_spent"), rs.getInt("mobs_sent"));
            }
        }
    }

    private static Set<String> readColumns(Path db) throws SQLException {
        Set<String> columns = new HashSet<>();
        try (Connection connection = openConnection(db);
             PreparedStatement ps = connection.prepareStatement("PRAGMA table_info(player_stats)");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) columns.add(rs.getString("name").toLowerCase(Locale.ROOT));
        }
        return columns;
    }

    private static List<Integer> readSchemaVersions(Path db) throws SQLException {
        List<Integer> versions = new ArrayList<>();
        try (Connection connection = openConnection(db);
             Statement st = connection.createStatement();
             ResultSet rs = st.executeQuery("SELECT version FROM schema_version ORDER BY version ASC")) {
            while (rs.next()) versions.add(rs.getInt(1));
        }
        return versions;
    }

    private static int rowCount(Path db) throws SQLException {
        try (Connection connection = openConnection(db);
             Statement st = connection.createStatement();
             ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM player_stats")) {
            return rs.next() ? rs.getInt(1) : 0;
        }
    }
}
