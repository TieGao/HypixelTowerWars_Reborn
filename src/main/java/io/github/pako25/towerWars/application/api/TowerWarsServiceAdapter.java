package io.github.pako25.towerWars.application.api;

import io.github.pako25.towerWars.GameManagment.Game;
import io.github.pako25.towerWars.GameManagment.GameManager;
import io.github.pako25.towerWars.GameManagment.GameQueue;
import io.github.pako25.towerWars.Player.PlayerSnapshot;
import io.github.pako25.towerWars.Player.TWPlayer;
import io.github.pako25.towerWars.Skill.SkillManager;
import io.github.pako25.towerWars.api.ArenaSnapshot;
import io.github.pako25.towerWars.api.LaneSnapshot;
import io.github.pako25.towerWars.api.MatchSnapshot;
import io.github.pako25.towerWars.api.PlayerSessionSnapshot;
import io.github.pako25.towerWars.api.PlayerStatus;
import io.github.pako25.towerWars.api.QueueSnapshot;
import io.github.pako25.towerWars.api.ReconnectSnapshot;
import io.github.pako25.towerWars.api.TowerWarsService;
import io.github.pako25.towerWars.application.match.ReconnectGraceService;
import io.github.pako25.towerWars.application.session.PlayerSessionService;
import io.github.pako25.towerWars.domain.session.SessionState;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Read-only {@link TowerWarsService} implementation backed by the live managers.
 *
 * <p>Every call takes a fresh detached snapshot; nothing internal is handed
 * out. Constructed once by the composition root and registered with Bukkit's
 * {@code ServicesManager}.</p>
 */
public final class TowerWarsServiceAdapter implements TowerWarsService {

    private static final Comparator<MatchSnapshot> BY_ARENA = Comparator
            .comparing(MatchSnapshot::arenaName)
            .thenComparing(match -> match.matchId().toString());

    private final GameManager gameManager;
    private final PlayerSessionService<TWPlayer, PlayerSnapshot> sessions;
    private final ReconnectGraceService reconnectGrace;
    private final SkillManager skillManager;

    public TowerWarsServiceAdapter(GameManager gameManager,
                                   PlayerSessionService<TWPlayer, PlayerSnapshot> sessions,
                                   ReconnectGraceService reconnectGrace,
                                   SkillManager skillManager) {
        this.gameManager = Objects.requireNonNull(gameManager, "gameManager");
        this.sessions = Objects.requireNonNull(sessions, "sessions");
        this.reconnectGrace = Objects.requireNonNull(reconnectGrace, "reconnectGrace");
        this.skillManager = Objects.requireNonNull(skillManager, "skillManager");
    }

    // ------------------------------------------------------------------
    // Matches
    // ------------------------------------------------------------------

    @Override
    public List<MatchSnapshot> getMatches() {
        List<MatchSnapshot> snapshots = new ArrayList<>();
        for (Game game : gameManager.getGames()) {
            if (game != null) snapshots.add(ApiSnapshots.match(game));
        }
        snapshots.sort(BY_ARENA);
        return List.copyOf(snapshots);
    }

    @Override
    public Optional<MatchSnapshot> getMatch(UUID matchId) {
        if (matchId == null) return Optional.empty();
        for (Game game : gameManager.getGames()) {
            if (game != null && matchId.equals(game.getMatchId())) {
                return Optional.of(ApiSnapshots.match(game));
            }
        }
        return Optional.empty();
    }

    @Override
    public Optional<MatchSnapshot> getMatchAtArena(String arenaName) {
        if (arenaName == null) return Optional.empty();
        Game game = gameManager.getGame(arenaName);
        return game == null ? Optional.empty() : Optional.of(ApiSnapshots.match(game));
    }

    // ------------------------------------------------------------------
    // Queues
    // ------------------------------------------------------------------

    @Override
    public List<QueueSnapshot> getQueues() {
        List<QueueSnapshot> snapshots = new ArrayList<>();
        for (String arenaName : gameManager.getAllArenas()) {
            GameQueue queue = gameManager.getQueueForArena(arenaName);
            if (queue != null) snapshots.add(ApiSnapshots.queue(queue));
        }
        snapshots.sort(Comparator.comparing(QueueSnapshot::arenaName));
        return List.copyOf(snapshots);
    }

    @Override
    public Optional<QueueSnapshot> getQueueAtArena(String arenaName) {
        if (arenaName == null) return Optional.empty();
        GameQueue queue = gameManager.getQueueForArena(arenaName);
        return queue == null ? Optional.empty() : Optional.of(ApiSnapshots.queue(queue));
    }

    @Override
    public Optional<QueueSnapshot> getQueueOf(UUID playerId) {
        if (playerId == null) return Optional.empty();
        for (String arenaName : gameManager.getAllArenas()) {
            GameQueue queue = gameManager.getQueueForArena(arenaName);
            if (queue == null) continue;
            for (TWPlayer player : queue.getPlayers()) {
                if (player != null && playerId.equals(player.id())) {
                    return Optional.of(ApiSnapshots.queue(queue));
                }
            }
        }
        return Optional.empty();
    }

    // ------------------------------------------------------------------
    // Arenas
    // ------------------------------------------------------------------

    @Override
    public List<ArenaSnapshot> getArenas() {
        List<String> names = new ArrayList<>(gameManager.getAllArenas());
        names.sort(Comparator.naturalOrder());
        List<ArenaSnapshot> snapshots = new ArrayList<>(names.size());
        for (String name : names) {
            snapshots.add(ApiSnapshots.arena(gameManager, name));
        }
        return List.copyOf(snapshots);
    }

    @Override
    public Optional<ArenaSnapshot> getArena(String arenaName) {
        if (arenaName == null || !gameManager.arenaExists(arenaName)) return Optional.empty();
        return Optional.of(ApiSnapshots.arena(gameManager, arenaName));
    }

    // ------------------------------------------------------------------
    // Players and sessions
    // ------------------------------------------------------------------

    @Override
    public Collection<PlayerSessionSnapshot> getPlayerSessions() {
        List<PlayerSessionSnapshot> snapshots = new ArrayList<>();
        for (TWPlayer player : sessions.all()) {
            if (player == null || player.id() == null) continue;
            snapshots.add(ApiSnapshots.session(player, skillManager));
        }
        snapshots.sort(Comparator.comparing(snapshot -> snapshot.playerId().toString()));
        return List.copyOf(snapshots);
    }

    @Override
    public Optional<PlayerSessionSnapshot> getPlayerSession(UUID playerId) {
        if (playerId == null) return Optional.empty();
        TWPlayer player = sessions.get(playerId);
        return player == null ? Optional.empty() : Optional.of(ApiSnapshots.session(player, skillManager));
    }

    @Override
    public Optional<LaneSnapshot> getLaneOf(UUID playerId) {
        if (playerId == null) return Optional.empty();
        for (Game game : gameManager.getGames()) {
            if (game == null) continue;
            Optional<LaneSnapshot> lane = ApiSnapshots.match(game).getLaneOf(playerId);
            if (lane.isPresent()) return lane;
        }
        return Optional.empty();
    }

    @Override
    public boolean isOnline(UUID playerId) {
        if (playerId == null) return false;
        Player player = Bukkit.getPlayer(playerId);
        return player != null && player.isOnline();
    }

    @Override
    public boolean isQueued(UUID playerId) {
        return stateOf(playerId) == SessionState.QUEUED;
    }

    @Override
    public boolean isPlaying(UUID playerId) {
        return stateOf(playerId) == SessionState.PLAYING;
    }

    private SessionState stateOf(UUID playerId) {
        if (playerId == null) return null;
        TWPlayer player = sessions.get(playerId);
        return player == null ? null : player.state();
    }

    // ------------------------------------------------------------------
    // Reconnect grace
    // ------------------------------------------------------------------

    @Override
    public List<ReconnectSnapshot> getReconnects() {
        List<ReconnectSnapshot> snapshots = new ArrayList<>();
        for (TWPlayer player : sessions.all()) {
            if (player == null || player.id() == null) continue;
            ReconnectSnapshot snapshot = reconnectOf(player);
            if (snapshot != null) snapshots.add(snapshot);
        }
        snapshots.sort(Comparator.comparing(snapshot -> snapshot.playerId().toString()));
        return List.copyOf(snapshots);
    }

    @Override
    public Optional<ReconnectSnapshot> getReconnect(UUID playerId) {
        if (playerId == null) return Optional.empty();
        TWPlayer player = sessions.get(playerId);
        return player == null ? Optional.empty() : Optional.ofNullable(reconnectOf(player));
    }

    private ReconnectSnapshot reconnectOf(TWPlayer player) {
        UUID playerId = player.id();
        if (!reconnectGrace.isReconnecting(playerId)) return null;
        ReconnectGraceService.LaneKey lane = reconnectGrace.laneOf(playerId);
        if (lane == null) return null;
        Player bukkitPlayer = player.getPlayer();
        String name = bukkitPlayer == null ? null : bukkitPlayer.getName();
        return ApiSnapshots.reconnect(playerId, name, lane, reconnectGrace);
    }

    // ------------------------------------------------------------------
    // Read-only pre-checks
    // ------------------------------------------------------------------

    @Override
    public boolean canPlaceTower(UUID playerId, int x, int y, int z) {
        Optional<LaneSnapshot> laneOptional = getLaneOf(playerId);
        if (laneOptional.isEmpty()) return false;
        LaneSnapshot lane = laneOptional.get();
        if (!lane.alive()) return false;
        if (!lane.isWithinBounds(x, z)) return false;
        if (lane.hasTowerAt(x, y, z)) return false;
        return lane.towerCount() < lane.maxTowers();
    }

    @Override
    public boolean canCastSkill(UUID playerId) {
        if (playerId == null) return false;
        TWPlayer player = sessions.get(playerId);
        if (player == null || player.state() != SessionState.PLAYING) return false;
        if (player.getTrack() == null || !player.getTrack().isAlive()) return false;
        return skillManager.remainingCooldownSeconds(player) == 0;
    }
}
