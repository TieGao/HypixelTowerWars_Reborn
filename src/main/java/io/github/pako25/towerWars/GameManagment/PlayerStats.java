package io.github.pako25.towerWars.GameManagment;

import io.github.pako25.towerWars.Player.TWPlayer;
import io.github.pako25.towerWars.config.CustomConfig;
import io.github.pako25.towerWars.infrastructure.persistence.LeaderboardEntry;
import io.github.pako25.towerWars.infrastructure.persistence.LeaderboardKind;
import io.github.pako25.towerWars.infrastructure.persistence.SqliteStatsRepository;
import io.github.pako25.towerWars.infrastructure.persistence.StatsRepository;
import io.github.pako25.towerWars.infrastructure.persistence.StatsSnapshot;
import org.apache.commons.lang3.tuple.Pair;
import org.bukkit.configuration.file.FileConfiguration;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Main-thread facade over the asynchronous {@link StatsRepository}.
 *
 * <p>All JDBC access, schema migration and leaderboard computation live on the
 * repository's dedicated worker thread. The main thread keeps an immutable
 * {@link StatsSnapshot} cache per active player and submits immutable
 * {@link io.github.pako25.towerWars.infrastructure.persistence.StatsDelta}
 * increments, which the worker batches and persists with an upsert.</p>
 */
public class PlayerStats {

    private static final Map<UUID, PlayerStats> playerStatsMap = new ConcurrentHashMap<>();
    private static StatsRepository repository;
    public static boolean trackingEnabled = false;

    private final UUID uuid;
    private final String name;
    private volatile StatsSnapshot snapshot;

    private PlayerStats(UUID uuid, String name) {
        this.uuid = uuid;
        this.name = name;
        this.snapshot = repository == null ? StatsSnapshot.empty(uuid) : repository.snapshot(uuid);
    }

    public static PlayerStats getStats(UUID uuid) {
        if (uuid == null) return null;
        return playerStatsMap.computeIfAbsent(uuid, id -> {
            TWPlayer twPlayer = TWPlayer.getTWPlayer(id);
            String playerName = twPlayer == null || twPlayer.getPlayer() == null
                    ? "" : twPlayer.getPlayer().getName();
            PlayerStats stats = new PlayerStats(id, playerName);
            if (repository != null) repository.preload(id);
            return stats;
        });
    }

    /** Initialises the async SQLite repository (historical spelling kept for compatibility). */
    public static void initialiseDatabseConnection() {
        FileConfiguration cfg = CustomConfig.getFileConfiguration("config");
        trackingEnabled = cfg != null && cfg.getBoolean("statTrackingEnabled");
        CustomConfig.getPlugin().getLogger().info(
                trackingEnabled ? "Stat tracking enabled." : "Stat tracking disabled.");
        if (!trackingEnabled) return;

        File dbFile = new File(CustomConfig.getPlugin().getDataFolder(), "stats.db");
        repository = new SqliteStatsRepository(dbFile);
        repository.start();
    }

    /** Bounded flush and shutdown; never depends on player-instance cleanup order. */
    public static void closeServer() {
        playerStatsMap.clear();
        if (repository != null) {
            try {
                repository.close();
                CustomConfig.getPlugin().getLogger().info("Database connection closed successfully.");
            } catch (RuntimeException e) {
                CustomConfig.getPlugin().getLogger().severe("Error closing database connection: " + e.getMessage());
            } finally {
                repository = null;
            }
        }
    }

    public static void closePlayerInstance(UUID uuid) {
        if (uuid != null) playerStatsMap.remove(uuid);
    }

    /** Flushes pending deltas (used after a ranked match result). */
    public void saveToDatabase() {
        if (trackingEnabled && repository != null) repository.flush();
    }

    private void increment(int won, int lost, int kills, int towers, int gold, int mobsSent) {
        if (!trackingEnabled || repository == null) return;
        String currentName = name == null || name.isBlank() ? "" : name;
        repository.submit(io.github.pako25.towerWars.infrastructure.persistence.StatsDelta.of(
                uuid, currentName, won, lost, kills, towers, gold, mobsSent));
    }

    /** Reads the repository's merged snapshot (preloaded DB values + pending deltas). */
    private StatsSnapshot currentSnapshot() {
        return trackingEnabled && repository != null ? repository.snapshot(uuid) : snapshot;
    }

    public int getGames_won() {
        return currentSnapshot().gamesWon();
    }

    public int getGames_lost() {
        return currentSnapshot().gamesLost();
    }

    public int getMob_kills() {
        return currentSnapshot().mobKills();
    }

    public int getTowers_placed() {
        return currentSnapshot().towersPlaced();
    }

    public int getGold_spent() {
        return currentSnapshot().goldSpent();
    }

    public int getMobs_sent() {
        return currentSnapshot().mobsSent();
    }

    public void increaseGames_won() {
        increment(1, 0, 0, 0, 0, 0);
    }

    public void increaseGames_lost() {
        increment(0, 1, 0, 0, 0, 0);
    }

    public void increaseMob_kills() {
        increment(0, 0, 1, 0, 0, 0);
    }

    public void increaseTowers_placed() {
        increment(0, 0, 0, 1, 0, 0);
    }

    public void increaseGold_spent(int amount) {
        increment(0, 0, 0, 0, amount, 0);
    }

    public void increaseMobs_sent() {
        increment(0, 0, 0, 0, 0, 1);
    }

    private static List<Pair<String, Integer>> leaderboard(LeaderboardKind kind) {
        if (!trackingEnabled || repository == null) return List.of();
        List<LeaderboardEntry> entries = repository.leaderboard(kind, 10);
        List<Pair<String, Integer>> out = new ArrayList<>(entries.size());
        for (LeaderboardEntry entry : entries) {
            out.add(Pair.of(entry.name(), entry.value()));
        }
        return List.copyOf(out);
    }

    public static List<Pair<String, Integer>> getGames_wonLeaderBoard() {
        return leaderboard(LeaderboardKind.GAMES_WON);
    }

    public static List<Pair<String, Integer>> getGames_lostLeaderBoard() {
        return leaderboard(LeaderboardKind.GAMES_LOST);
    }

    public static List<Pair<String, Integer>> getMob_killsLeaderBoard() {
        return leaderboard(LeaderboardKind.MOB_KILLS);
    }

    public static List<Pair<String, Integer>> getTowers_placedLeaderBoard() {
        return leaderboard(LeaderboardKind.TOWERS_PLACED);
    }

    public static List<Pair<String, Integer>> getGold_spentLeaderBoard() {
        return leaderboard(LeaderboardKind.GOLD_SPENT);
    }

    public static List<Pair<String, Integer>> getMobs_sentLeaderBoard() {
        return leaderboard(LeaderboardKind.MOBS_SENT);
    }
}
