package io.github.pako25.towerWars.infrastructure.persistence;

import java.util.List;
import java.util.UUID;

/**
 * Async, non-blocking stats persistence boundary for the main server thread.
 *
 * <p>Implementations own their JDBC connection on a dedicated worker and expose
 * only immutable snapshots / cached leaderboard lists to callers.</p>
 */
public interface StatsRepository extends AutoCloseable {

    /** Opens the database, runs ordered migrations and warms leaderboard caches. Idempotent. */
    void start();

    /** Submits an immutable delta; accumulates it in memory and schedules a batched flush. */
    void submit(StatsDelta delta);

    /** Asynchronously loads a player's persisted stats into the snapshot cache. */
    void preload(UUID uuid);

    /** Returns the cached immutable snapshot, or a zero snapshot when nothing is cached. */
    StatsSnapshot snapshot(UUID uuid);

    /** Returns an immutable cached top-{@code limit} list for the given leaderboard. */
    List<LeaderboardEntry> leaderboard(LeaderboardKind kind, int limit);

    /** Blocks until all deltas submitted before this call have been persisted. */
    void flush();

    /** Flushes pending deltas with a bounded wait, then shuts down the worker and closes the connection. */
    @Override
    void close();
}
