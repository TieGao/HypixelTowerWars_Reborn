package io.github.pako25.towerWars.api;

import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Immutable snapshot of one running (or preparing) match.
 *
 * @param matchId               stable id of the match
 * @param arenaName             arena the match runs in
 * @param mode                  solo or team mode
 * @param teamSize              players per lane/team (1 in solo mode)
 * @param preparing             true while the pre-match preparation lobby is open
 * @param gameSecondsRemaining  whole seconds left on the match clock
 * @param incomeSecondsRemaining whole seconds until the next passive income payment
 * @param eliminations          number of lanes eliminated so far
 * @param aliveLanes            number of lanes still alive
 * @param lanes                 lane snapshots in arena lane order
 * @param spectatorIds          UUIDs of players watching this match after elimination
 */
public record MatchSnapshot(
        @NotNull UUID matchId,
        @NotNull String arenaName,
        @NotNull GameMode mode,
        int teamSize,
        boolean preparing,
        int gameSecondsRemaining,
        int incomeSecondsRemaining,
        int eliminations,
        int aliveLanes,
        @NotNull List<LaneSnapshot> lanes,
        @NotNull List<UUID> spectatorIds) {

    public MatchSnapshot {
        Objects.requireNonNull(matchId, "matchId");
        Objects.requireNonNull(arenaName, "arenaName");
        Objects.requireNonNull(mode, "mode");
        lanes = List.copyOf(Objects.requireNonNull(lanes, "lanes"));
        spectatorIds = List.copyOf(Objects.requireNonNull(spectatorIds, "spectatorIds"));
    }

    /** The lane with this id, if it belongs to this match. */
    public Optional<LaneSnapshot> getLane(UUID laneId) {
        if (laneId == null) return Optional.empty();
        for (LaneSnapshot lane : lanes) {
            if (lane.laneId().equals(laneId)) return Optional.of(lane);
        }
        return Optional.empty();
    }

    /** The lane currently owned by this player, if any. */
    public Optional<LaneSnapshot> getLaneOf(UUID playerId) {
        if (playerId == null) return Optional.empty();
        for (LaneSnapshot lane : lanes) {
            if (lane.containsPlayer(playerId)) return Optional.of(lane);
        }
        return Optional.empty();
    }

    /** UUIDs of every player currently assigned to a lane, in lane order. */
    public List<UUID> getPlayerIds() {
        List<UUID> ids = new ArrayList<>();
        for (LaneSnapshot lane : lanes) {
            ids.addAll(lane.players());
        }
        return List.copyOf(ids);
    }
}
