package io.github.pako25.towerWars.application.api;

import io.github.pako25.towerWars.Arena.Track;
import io.github.pako25.towerWars.GameManagment.Game;
import io.github.pako25.towerWars.GameManagment.GameEndReason;
import io.github.pako25.towerWars.GameManagment.GameManager;
import io.github.pako25.towerWars.GameManagment.GameQueue;
import io.github.pako25.towerWars.Player.TWPlayer;
import io.github.pako25.towerWars.Skill.SkillManager;
import io.github.pako25.towerWars.Tower.Tower;
import io.github.pako25.towerWars.api.ArenaSnapshot;
import io.github.pako25.towerWars.api.GameMode;
import io.github.pako25.towerWars.api.LaneSnapshot;
import io.github.pako25.towerWars.api.MatchEndReason;
import io.github.pako25.towerWars.api.MatchSnapshot;
import io.github.pako25.towerWars.api.PlayerSessionSnapshot;
import io.github.pako25.towerWars.api.PlayerStatus;
import io.github.pako25.towerWars.api.QueueSnapshot;
import io.github.pako25.towerWars.api.ReconnectSnapshot;
import io.github.pako25.towerWars.api.TowerSnapshot;
import io.github.pako25.towerWars.application.match.ReconnectGraceService;
import io.github.pako25.towerWars.domain.session.SessionScope;
import io.github.pako25.towerWars.domain.session.SessionState;
import io.github.pako25.towerWars.team.TeamMode;
import io.github.pako25.towerWars.team.TeamState;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * Maps internal runtime objects onto the immutable public API snapshots.
 *
 * <p>This is the only place that knows how internal state becomes public data;
 * events and {@link TowerWarsServiceAdapter} both go through it so a snapshot
 * returned by a query and the one carried by an event always agree.</p>
 */
public final class ApiSnapshots {

    private ApiSnapshots() {
    }

    public static GameMode mode(TeamMode mode) {
        return mode == TeamMode.TEAM ? GameMode.TEAM : GameMode.SOLO;
    }

    public static MatchEndReason endReason(GameEndReason reason) {
        if (reason == null) return MatchEndReason.INTERNAL_ERROR;
        return switch (reason) {
            case LAST_LANE_STANDING -> MatchEndReason.LAST_LANE_STANDING;
            case TIMEOUT -> MatchEndReason.TIMEOUT;
            case FORFEIT -> MatchEndReason.FORFEIT;
            case SERVER_SHUTDOWN -> MatchEndReason.SERVER_SHUTDOWN;
            case ADMIN_ABORT -> MatchEndReason.ADMIN_ABORT;
            case START_FAILED -> MatchEndReason.START_FAILED;
            case INTERNAL_ERROR -> MatchEndReason.INTERNAL_ERROR;
        };
    }

    public static PlayerStatus status(SessionState state) {
        if (state == null) return PlayerStatus.IDLE;
        return switch (state) {
            case IDLE -> PlayerStatus.IDLE;
            case QUEUED -> PlayerStatus.QUEUED;
            case PREPARING -> PlayerStatus.PREPARING;
            case PLAYING -> PlayerStatus.PLAYING;
            case SPECTATING -> PlayerStatus.SPECTATING;
            case RECONNECT_GRACE -> PlayerStatus.RECONNECT_GRACE;
            case EDITING -> PlayerStatus.EDITING;
        };
    }

    /** Stable lower-case identifier of a lane colour (for example {@code red}, {@code dark_aqua}). */
    public static String colorName(NamedTextColor color) {
        if (color == null) return "unknown";
        return NamedTextColor.NAMES.keyOr(color, "unknown");
    }

    /** Parses a UUID stored as text, returning {@code null} for null/blank/malformed input. */
    public static UUID uuidOrNull(String raw) {
        if (raw == null || raw.isBlank()) return null;
        try {
            return UUID.fromString(raw.trim());
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    public static TowerSnapshot tower(Tower tower) {
        Location location = tower.getLocation();
        String worldName = location.getWorld() == null ? "" : location.getWorld().getName();
        return new TowerSnapshot(
                tower.getTowerType().name(), tower.getLevel(), tower.getPrestige(), tower.getCost(),
                tower.getKills(), tower.getDamageDealt(), tower.getShots(),
                worldName, location.getBlockX(), location.getBlockY(), location.getBlockZ());
    }

    public static LaneSnapshot lane(Track track) {
        List<UUID> players = new ArrayList<>();
        for (TWPlayer member : track.getMembers()) {
            if (member != null && member.id() != null) players.add(member.id());
        }
        List<TowerSnapshot> towers = new ArrayList<>();
        for (Tower tower : track.getTowers().values()) {
            towers.add(tower(tower));
        }
        towers.sort(Comparator.comparingInt(TowerSnapshot::x)
                .thenComparingInt(TowerSnapshot::y)
                .thenComparingInt(TowerSnapshot::z));
        int[] bounds = track.getBlockBounds();
        TeamState state = track.getTeamState();
        return new LaneSnapshot(
                track.getUUID(), track.getTrackIndex(), colorName(track.getColor()), players,
                track.isTeam(), track.isAlive(), track.getLives(),
                state == null ? 0 : state.getCoin(),
                state == null ? 0 : state.getIncome(),
                track.getMaxTowers(), bounds[0], bounds[1], bounds[2], bounds[3], towers);
    }

    public static List<LaneSnapshot> lanes(Game game) {
        List<LaneSnapshot> lanes = new ArrayList<>();
        for (Track track : game.getTrackList()) {
            lanes.add(lane(track));
        }
        return List.copyOf(lanes);
    }

    public static MatchSnapshot match(Game game) {
        List<LaneSnapshot> lanes = lanes(game);
        int aliveLanes = 0;
        for (LaneSnapshot lane : lanes) {
            if (lane.alive()) aliveLanes++;
        }
        List<UUID> spectators = new ArrayList<>();
        for (TWPlayer spectator : game.getSpectators()) {
            if (spectator != null && spectator.id() != null) spectators.add(spectator.id());
        }
        spectators.sort(Comparator.comparing(UUID::toString));
        return new MatchSnapshot(
                game.getMatchId(), game.getArenaName(), mode(game.getMode()), game.getTeamSize(),
                game.isPreparing(), game.getGameTimer(), game.getIncomeTimer(),
                game.getEliminations(), aliveLanes, lanes, spectators);
    }

    public static QueueSnapshot queue(GameQueue queue) {
        List<UUID> players = new ArrayList<>();
        for (TWPlayer player : queue.getPlayers()) {
            if (player != null && player.id() != null) players.add(player.id());
        }
        return new QueueSnapshot(
                queue.getArenaName(), mode(queue.getMode()), queue.getTeamSize(),
                queue.getMinPlayers(), queue.getMaxPlayers(), queue.getLanes(), players,
                queue.isStartable(), queue.isCountingDown(), queue.getCountdownSeconds());
    }

    public static ArenaSnapshot arena(GameManager gameManager, String arenaName) {
        Game game = gameManager.getGame(arenaName);
        return new ArenaSnapshot(
                arenaName, gameManager.isArenaEnabled(arenaName), gameManager.isArenaFree(arenaName),
                gameManager.isArenaBeingEdited(arenaName), game != null,
                gameManager.getPeopleQueuedForArena(arenaName), gameManager.getMaxPlayersForArena(arenaName),
                game == null ? null : game.getMatchId());
    }

    public static PlayerSessionSnapshot session(TWPlayer player, SkillManager skillManager) {
        Player bukkitPlayer = player.getPlayer();
        SessionScope scope = player.scope();
        String skillId = player.getSkillType() == null ? null : player.getSkillType().configKey();
        int cooldownSeconds = skillManager == null ? 0 : skillManager.remainingCooldownSeconds(player);
        return new PlayerSessionSnapshot(
                player.id(),
                bukkitPlayer == null ? null : bukkitPlayer.getName(),
                player.isOnline(),
                status(player.state()),
                scope.arenaName(),
                scope.matchId(),
                uuidOrNull(scope.laneId()),
                player.getCoin(),
                player.getIncome(),
                player.getStock(),
                skillId,
                cooldownSeconds);
    }

    public static ReconnectSnapshot reconnect(UUID playerId, String playerName,
                                              ReconnectGraceService.LaneKey lane,
                                              ReconnectGraceService grace) {
        return new ReconnectSnapshot(
                playerId, playerName, lane.matchId(), lane.laneId(),
                grace.expiresAtTick(playerId), grace.remainingSeconds(playerId));
    }
}
