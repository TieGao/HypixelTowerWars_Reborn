package io.github.pako25.towerWars.infrastructure.persistence;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * SQLite-backed {@link StatsRepository} whose single-thread executor exclusively
 * owns the JDBC {@link Connection}.
 *
 * <p>Caller threads only touch in-memory accumulators and immutable caches; every
 * JDBC call (migrations, upserts, preloads, leaderboard queries, connection close)
 * runs on the worker thread. Deltas are accumulated with dirty marks and flushed
 * in debounced batches via {@code INSERT ... ON CONFLICT(uuid) DO UPDATE SET},
 * never {@code REPLACE}.</p>
 */
public final class SqliteStatsRepository implements StatsRepository {

    private static final Logger LOGGER = Logger.getLogger(SqliteStatsRepository.class.getName());
    private static final int DEFAULT_LEADERBOARD_LIMIT = 10;
    private static final Duration DEFAULT_DEBOUNCE = Duration.ofMillis(150);
    private static final Duration DEFAULT_CLOSE_TIMEOUT = Duration.ofSeconds(5);
    private static final Duration INIT_TIMEOUT = Duration.ofSeconds(10);

    /** Ordered column list used by the idempotent schema migration. */
    private static final List<String> COLUMNS_IN_ORDER = List.of(
            "name", "games_won", "games_lost", "mob_kills", "towers_placed", "gold_spent", "mobs_sent");

    private static final String CREATE_PLAYER_STATS = """
            CREATE TABLE IF NOT EXISTS player_stats (
                uuid TEXT PRIMARY KEY,
                name TEXT NOT NULL DEFAULT '',
                games_won INTEGER NOT NULL DEFAULT 0,
                games_lost INTEGER NOT NULL DEFAULT 0,
                mob_kills INTEGER NOT NULL DEFAULT 0,
                towers_placed INTEGER NOT NULL DEFAULT 0,
                gold_spent INTEGER NOT NULL DEFAULT 0,
                mobs_sent INTEGER NOT NULL DEFAULT 0
            )
            """;

    private static final String UPSERT_SQL = """
            INSERT INTO player_stats
                (uuid, name, games_won, games_lost, mob_kills, towers_placed, gold_spent, mobs_sent)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?)
            ON CONFLICT(uuid) DO UPDATE SET
                name = CASE WHEN excluded.name <> '' THEN excluded.name ELSE player_stats.name END,
                games_won = player_stats.games_won + excluded.games_won,
                games_lost = player_stats.games_lost + excluded.games_lost,
                mob_kills = player_stats.mob_kills + excluded.mob_kills,
                towers_placed = player_stats.towers_placed + excluded.towers_placed,
                gold_spent = player_stats.gold_spent + excluded.gold_spent,
                mobs_sent = player_stats.mobs_sent + excluded.mobs_sent
            """;

    private static final String SELECT_PLAYER_SQL = """
            SELECT uuid, name, games_won, games_lost, mob_kills, towers_placed, gold_spent, mobs_sent
              FROM player_stats
             WHERE uuid = ?
            """;

    private final Path dbPath;
    private final Duration debounce;
    private final Duration closeTimeout;
    private final int leaderboardCacheSize;

    /** Guards {@link #pending}, {@link #flushScheduled}, lifecycle flags and worker submission. */
    private final Object lock = new Object();
    private final Map<UUID, Pending> pending = new HashMap<>();
    /** Deltas submitted but not yet committed to SQLite (pending + queued + in-flight batches). */
    private final Map<UUID, Pending> unpersisted = new HashMap<>();
    private boolean flushScheduled;
    private boolean started;
    private boolean closed;
    private ScheduledThreadPoolExecutor executor;
    private Connection connection; // accessed ONLY on the executor thread
    private Future<?> closeFuture;

    private final Map<UUID, StatsSnapshot> snapshotCache = new ConcurrentHashMap<>();
    private volatile Map<LeaderboardKind, List<LeaderboardEntry>> leaderboardCache = emptyLeaderboards();
    private volatile boolean leaderboardDirty = true;

    public SqliteStatsRepository(Path dbPath) {
        this(dbPath, DEFAULT_DEBOUNCE, DEFAULT_LEADERBOARD_LIMIT, DEFAULT_CLOSE_TIMEOUT);
    }

    public SqliteStatsRepository(File dbFile) {
        this(Objects.requireNonNull(dbFile, "dbFile").toPath(),
                DEFAULT_DEBOUNCE, DEFAULT_LEADERBOARD_LIMIT, DEFAULT_CLOSE_TIMEOUT);
    }

    public SqliteStatsRepository(Path dbPath, Duration debounce, int leaderboardCacheSize, Duration closeTimeout) {
        this.dbPath = Objects.requireNonNull(dbPath, "dbPath");
        this.debounce = debounce == null ? DEFAULT_DEBOUNCE : debounce;
        this.leaderboardCacheSize = Math.max(1, leaderboardCacheSize);
        this.closeTimeout = closeTimeout == null ? DEFAULT_CLOSE_TIMEOUT : closeTimeout;
    }

    @Override
    public void start() {
        Future<?> init;
        synchronized (lock) {
            if (closed) throw new IllegalStateException("StatsRepository is closed");
            if (started) return;
            Path parent = dbPath.toAbsolutePath().normalize().getParent();
            if (parent != null) {
                try {
                    Files.createDirectories(parent);
                } catch (IOException e) {
                    throw new IllegalStateException("Cannot create stats database directory: " + parent, e);
                }
            }
            executor = createExecutor();
            started = true;
            init = executor.submit(this::initialiseOnExecutor);
        }
        try {
            await(init, INIT_TIMEOUT, "start");
        } catch (RuntimeException e) {
            synchronized (lock) {
                started = false;
                if (executor != null) executor.shutdownNow();
                executor = null;
            }
            throw e;
        }
    }

    @Override
    public void submit(StatsDelta delta) {
        Objects.requireNonNull(delta, "delta");
        ensureStarted();
        synchronized (lock) {
            requireReadyLocked();
            pending.computeIfAbsent(delta.uuid(), ignored -> new Pending()).add(delta);
            unpersisted.computeIfAbsent(delta.uuid(), ignored -> new Pending()).add(delta);

            // Main-thread cache reflects the delta immediately, without waiting for SQLite.
            StatsSnapshot current = snapshotCache.get(delta.uuid());
            StatsSnapshot base = current == null ? StatsSnapshot.empty(delta.uuid()) : current;
            snapshotCache.put(delta.uuid(), base.plus(delta));
            leaderboardDirty = true;

            if (!flushScheduled) {
                flushScheduled = true;
                executor.schedule(this::drainPending,
                        Math.max(0L, debounce.toNanos()), TimeUnit.NANOSECONDS);
            }
        }
    }

    @Override
    public void preload(UUID uuid) {
        Objects.requireNonNull(uuid, "uuid");
        ensureStarted();
        synchronized (lock) {
            requireReadyLocked();
            executor.execute(() -> preloadOnExecutor(uuid));
        }
    }

    @Override
    public StatsSnapshot snapshot(UUID uuid) {
        Objects.requireNonNull(uuid, "uuid");
        return snapshotCache.getOrDefault(uuid, StatsSnapshot.empty(uuid));
    }

    @Override
    public List<LeaderboardEntry> leaderboard(LeaderboardKind kind, int limit) {
        Objects.requireNonNull(kind, "kind");
        if (limit <= 0) return List.of();
        List<LeaderboardEntry> cached = leaderboardCache.getOrDefault(kind, List.of());
        return limit >= cached.size() ? cached : List.copyOf(cached.subList(0, limit));
    }

    @Override
    public void flush() {
        Map<UUID, Pending> batch;
        Future<?> barrier;
        synchronized (lock) {
            if (!started) return;
            if (closed) {
                await(closeFuture, closeTimeout, "close");
                return;
            }
            batch = new HashMap<>(pending);
            pending.clear();
            // A delayed drain already queued will find nothing; this barrier runs
            // after it on the single worker thread and guarantees our batch is written.
            flushScheduled = false;
            barrier = executor.submit(() -> {
                if (!batch.isEmpty()) writeBatchOnExecutor(batch, true);
                else if (leaderboardDirty) recomputeLeaderboardsOnExecutor();
            });
        }
        await(barrier, closeTimeout, "flush");
    }

    @Override
    public void close() {
        ScheduledThreadPoolExecutor toShutdown = null;
        Future<?> closeTask = null;
        synchronized (lock) {
            if (closed) {
                closeTask = closeFuture;
            } else {
                closed = true;
                toShutdown = executor;
                Map<UUID, Pending> finalBatch = started ? new HashMap<>(pending) : Map.of();
                pending.clear();
                flushScheduled = false;
                if (started) {
                    // Last task on the worker: write remaining deltas, then close the
                    // connection from the same thread that owns it.
                    closeTask = executor.submit(() -> {
                        try {
                            if (!finalBatch.isEmpty()) writeBatchOnExecutor(finalBatch, false);
                        } finally {
                            try {
                                if (connection != null && !connection.isClosed()) {
                                    connection.close();
                                }
                            } catch (SQLException e) {
                                LOGGER.log(Level.SEVERE, "Failed to close SQLite stats connection", e);
                            }
                        }
                    });
                }
                closeFuture = closeTask;
                if (toShutdown != null) {
                    // Cancel delayed, not-yet-started flush tasks; closeTask captures
                    // their deltas in finalBatch so nothing is lost.
                    toShutdown.shutdown();
                }
            }
        }
        if (toShutdown != null) {
            try {
                if (!toShutdown.awaitTermination(closeTimeout.toMillis(), TimeUnit.MILLISECONDS)) {
                    LOGGER.warning("Timed out waiting for SQLite stats repository to flush on close");
                    toShutdown.shutdownNow();
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                toShutdown.shutdownNow();
            }
        } else {
            await(closeTask, closeTimeout, "close");
        }
    }

    // ------------------------------------------------------------------
    // Worker-thread operations (all JDBC calls live below this line)
    // ------------------------------------------------------------------

    private static ScheduledThreadPoolExecutor createExecutor() {
        ScheduledThreadPoolExecutor executor = new ScheduledThreadPoolExecutor(1, runnable -> {
            Thread thread = new Thread(runnable, "tw-stats-sqlite");
            thread.setDaemon(true);
            return thread;
        });
        executor.setRemoveOnCancelPolicy(true);
        executor.setExecuteExistingDelayedTasksAfterShutdownPolicy(false);
        executor.setContinueExistingPeriodicTasksAfterShutdownPolicy(false);
        return executor;
    }

    private void ensureStarted() {
        boolean needStart;
        synchronized (lock) {
            if (closed) throw new IllegalStateException("StatsRepository is closed");
            needStart = !started;
        }
        if (needStart) start();
    }

    private void requireReadyLocked() {
        if (closed) throw new IllegalStateException("StatsRepository is closed");
        if (!started || executor == null) {
            throw new IllegalStateException("StatsRepository is not initialised");
        }
    }

    private void initialiseOnExecutor() {
        try {
            connection = DriverManager.getConnection("jdbc:sqlite:" + dbPath.toAbsolutePath().normalize());
            try (Statement st = connection.createStatement()) {
                st.execute("PRAGMA busy_timeout = 5000");
            }
            runMigrations(connection);
            recomputeLeaderboardsOnExecutor();
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to initialise SQLite stats database at " + dbPath, e);
        }
    }

    /** Ordered, idempotent migrations keyed by {@code schema_version}. */
    private static void runMigrations(Connection conn) throws SQLException {
        try (Statement st = conn.createStatement()) {
            st.execute("""
                    CREATE TABLE IF NOT EXISTS schema_version (
                        version INTEGER PRIMARY KEY,
                        applied_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP
                    )
                    """);
        }
        int currentVersion = 0;
        try (PreparedStatement ps = conn.prepareStatement("SELECT COALESCE(MAX(version), 0) FROM schema_version");
             ResultSet rs = ps.executeQuery()) {
            if (rs.next()) currentVersion = rs.getInt(1);
        }
        if (currentVersion < 1) {
            try (Statement st = conn.createStatement()) {
                st.execute(CREATE_PLAYER_STATS);
            }
            recordVersion(conn, 1);
        }
        if (currentVersion < 2) {
            ensureColumns(conn);
            recordVersion(conn, 2);
        }
        // Always verify columns: repairs databases whose schema_version is ahead
        // of their actual schema (e.g. a partially applied legacy migration).
        ensureColumns(conn);
    }

    private static void recordVersion(Connection conn, int version) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("INSERT OR IGNORE INTO schema_version (version) VALUES (?)")) {
            ps.setInt(1, version);
            ps.executeUpdate();
        }
    }

    private static void ensureColumns(Connection conn) throws SQLException {
        Set<String> columns = tableColumns(conn, "player_stats");
        if (columns.isEmpty()) {
            try (Statement st = conn.createStatement()) {
                st.execute(CREATE_PLAYER_STATS);
            }
            return;
        }
        if (!columns.contains("uuid")) {
            rebuildLegacyTableWithoutUuid(conn, columns);
            columns = tableColumns(conn, "player_stats");
        }
        for (String column : COLUMNS_IN_ORDER) {
            if (!columns.contains(column)) {
                String ddl = "name".equals(column)
                        ? "ALTER TABLE player_stats ADD COLUMN name TEXT NOT NULL DEFAULT ''"
                        : "ALTER TABLE player_stats ADD COLUMN " + column + " INTEGER NOT NULL DEFAULT 0";
                try (Statement st = conn.createStatement()) {
                    st.execute(ddl);
                }
            }
        }
    }

    private static void rebuildLegacyTableWithoutUuid(Connection conn, Set<String> oldColumns) throws SQLException {
        List<String> copyColumns = new ArrayList<>();
        for (String column : COLUMNS_IN_ORDER) {
            if (oldColumns.contains(column)) copyColumns.add(column);
        }
        String columns = "uuid" + (copyColumns.isEmpty() ? "" : ", " + String.join(", ", copyColumns));
        String selects = "CAST(rowid AS TEXT)"
                + (copyColumns.isEmpty() ? "" : ", " + String.join(", ", copyColumns));
        try (Statement st = conn.createStatement()) {
            st.execute("ALTER TABLE player_stats RENAME TO player_stats_legacy");
            st.execute(CREATE_PLAYER_STATS);
            st.execute("INSERT INTO player_stats (" + columns + ") SELECT " + selects
                    + " FROM player_stats_legacy");
            st.execute("DROP TABLE player_stats_legacy");
        }
    }

    private static Set<String> tableColumns(Connection conn, String table) throws SQLException {
        Set<String> names = new HashSet<>();
        // Table name is a compile-time constant; PRAGMA table_info has no bind parameter.
        try (PreparedStatement ps = conn.prepareStatement("PRAGMA table_info(" + table + ")");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                names.add(rs.getString("name").toLowerCase(Locale.ROOT));
            }
        }
        return names;
    }

    private void drainPending() {
        Map<UUID, Pending> batch;
        synchronized (lock) {
            flushScheduled = false;
            if (pending.isEmpty()) return;
            batch = new HashMap<>(pending);
            pending.clear();
        }
        writeBatchOnExecutor(batch, true);
    }

    private void writeBatchOnExecutor(Map<UUID, Pending> batch, boolean retryOnFailure) {
        if (connection == null) return;
        boolean previousAutoCommit = true;
        try {
            previousAutoCommit = connection.getAutoCommit();
            connection.setAutoCommit(false);
            try (PreparedStatement ps = connection.prepareStatement(UPSERT_SQL)) {
                for (Map.Entry<UUID, Pending> entry : batch.entrySet()) {
                    Pending p = entry.getValue();
                    if (p.isZero()) continue;
                    StatsDelta delta = p.toDelta(entry.getKey());
                    ps.setString(1, delta.uuid().toString());
                    ps.setString(2, delta.name());
                    ps.setInt(3, delta.gamesWonDelta());
                    ps.setInt(4, delta.gamesLostDelta());
                    ps.setInt(5, delta.mobKillsDelta());
                    ps.setInt(6, delta.towersPlacedDelta());
                    ps.setInt(7, delta.goldSpentDelta());
                    ps.setInt(8, delta.mobsSentDelta());
                    ps.addBatch();
                }
                ps.executeBatch();
            }
            connection.commit();
            // Subtract only after commit: any delta submitted while the batch was
            // being written remains tracked for preload().
            synchronized (lock) {
                for (Map.Entry<UUID, Pending> entry : batch.entrySet()) {
                    Pending tracked = unpersisted.get(entry.getKey());
                    if (tracked != null) {
                        tracked.subtract(entry.getValue().toDelta(entry.getKey()));
                        if (tracked.isZero()) unpersisted.remove(entry.getKey());
                    }
                }
            }
            if (leaderboardDirty) recomputeLeaderboardsOnExecutor();
        } catch (SQLException e) {
            try {
                connection.rollback();
            } catch (SQLException ignored) {
                // Keep the original failure as the cause.
            }
            LOGGER.log(Level.SEVERE, "Failed to persist SQLite stats batch", e);
            if (retryOnFailure) {
                synchronized (lock) {
                    if (!closed) {
                        for (Map.Entry<UUID, Pending> entry : batch.entrySet()) {
                            pending.computeIfAbsent(entry.getKey(), ignored -> new Pending())
                                    .add(entry.getValue().toDelta(entry.getKey()));
                        }
                        if (!flushScheduled) {
                            flushScheduled = true;
                            executor.schedule(this::drainPending,
                                    Math.max(100L, debounce.toMillis()), TimeUnit.MILLISECONDS);
                        }
                    }
                }
            }
        } finally {
            try {
                connection.setAutoCommit(previousAutoCommit);
            } catch (SQLException ignored) {
                // Connection may already be closed during shutdown.
            }
        }
    }

    private void preloadOnExecutor(UUID uuid) {
        try {
            StatsSnapshot fromDatabase = readSnapshotOnExecutor(uuid);
            StatsSnapshot merged;
            synchronized (lock) {
                // Serialized with all writes on this worker: the DB holds every
                // committed batch, so only unpersisted deltas still need merging.
                Pending p = unpersisted.get(uuid);
                merged = p == null ? fromDatabase : fromDatabase.plus(p.toDelta(uuid));
                snapshotCache.put(uuid, merged);
            }
        } catch (SQLException e) {
            LOGGER.log(Level.WARNING, "Failed to preload SQLite stats for " + uuid, e);
        }
    }

    private StatsSnapshot readSnapshotOnExecutor(UUID uuid) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(SELECT_PLAYER_SQL)) {
            ps.setString(1, uuid.toString());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return new StatsSnapshot(uuid, rs.getString("name"),
                            rs.getInt("games_won"),
                            rs.getInt("games_lost"),
                            rs.getInt("mob_kills"),
                            rs.getInt("towers_placed"),
                            rs.getInt("gold_spent"),
                            rs.getInt("mobs_sent"));
                }
            }
        }
        return StatsSnapshot.empty(uuid);
    }

    private void recomputeLeaderboardsOnExecutor() {
        Map<LeaderboardKind, List<LeaderboardEntry>> next = new EnumMap<>(LeaderboardKind.class);
        try {
            for (LeaderboardKind kind : LeaderboardKind.values()) {
                String column = kind.column(); // enum-owned identifier, never user input
                String sql = "SELECT name, " + column + " AS value FROM player_stats "
                        + "ORDER BY " + column + " DESC, name ASC LIMIT " + leaderboardCacheSize;
                List<LeaderboardEntry> entries = new ArrayList<>();
                try (PreparedStatement ps = connection.prepareStatement(sql);
                     ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        entries.add(new LeaderboardEntry(rs.getString("name"), rs.getInt("value")));
                    }
                }
                next.put(kind, List.copyOf(entries));
            }
            leaderboardCache = Collections.unmodifiableMap(next);
            leaderboardDirty = false;
        } catch (SQLException e) {
            LOGGER.log(Level.SEVERE, "Failed to recompute SQLite stats leaderboards", e);
        }
    }

    private static Map<LeaderboardKind, List<LeaderboardEntry>> emptyLeaderboards() {
        Map<LeaderboardKind, List<LeaderboardEntry>> empty = new EnumMap<>(LeaderboardKind.class);
        for (LeaderboardKind kind : LeaderboardKind.values()) {
            empty.put(kind, List.of());
        }
        return Collections.unmodifiableMap(empty);
    }

    private static void await(Future<?> future, Duration timeout, String operation) {
        if (future == null) return;
        try {
            future.get(timeout.toMillis(), TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            throw new IllegalStateException("Timed out during stats repository " + operation, e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted during stats repository " + operation, e);
        } catch (ExecutionException e) {
            Throwable cause = e.getCause();
            if (cause instanceof RuntimeException runtimeException) throw runtimeException;
            throw new IllegalStateException("Failed during stats repository " + operation, cause);
        }
    }

    /** Mutable, lock-guarded accumulator that never escapes the caller-side critical section. */
    private static final class Pending {
        private String name = "";
        private int gamesWon;
        private int gamesLost;
        private int mobKills;
        private int towersPlaced;
        private int goldSpent;
        private int mobsSent;

        void add(StatsDelta delta) {
            gamesWon = StatsSnapshot.saturatedAdd(gamesWon, delta.gamesWonDelta());
            gamesLost = StatsSnapshot.saturatedAdd(gamesLost, delta.gamesLostDelta());
            mobKills = StatsSnapshot.saturatedAdd(mobKills, delta.mobKillsDelta());
            towersPlaced = StatsSnapshot.saturatedAdd(towersPlaced, delta.towersPlacedDelta());
            goldSpent = StatsSnapshot.saturatedAdd(goldSpent, delta.goldSpentDelta());
            mobsSent = StatsSnapshot.saturatedAdd(mobsSent, delta.mobsSentDelta());
            if (!delta.name().isEmpty()) name = delta.name();
        }

        void subtract(StatsDelta delta) {
            gamesWon = StatsSnapshot.saturatedAdd(gamesWon, -delta.gamesWonDelta());
            gamesLost = StatsSnapshot.saturatedAdd(gamesLost, -delta.gamesLostDelta());
            mobKills = StatsSnapshot.saturatedAdd(mobKills, -delta.mobKillsDelta());
            towersPlaced = StatsSnapshot.saturatedAdd(towersPlaced, -delta.towersPlacedDelta());
            goldSpent = StatsSnapshot.saturatedAdd(goldSpent, -delta.goldSpentDelta());
            mobsSent = StatsSnapshot.saturatedAdd(mobsSent, -delta.mobsSentDelta());
        }

        boolean isZero() {
            return gamesWon == 0 && gamesLost == 0 && mobKills == 0
                    && towersPlaced == 0 && goldSpent == 0 && mobsSent == 0;
        }

        StatsDelta toDelta(UUID uuid) {
            return new StatsDelta(uuid, name, gamesWon, gamesLost, mobKills,
                    towersPlaced, goldSpent, mobsSent);
        }
    }
}
