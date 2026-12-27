package io.github.pako25.towerWars.api.event;

import io.github.pako25.towerWars.api.GameMode;
import io.github.pako25.towerWars.api.LaneSnapshot;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Fired once when a match actually starts.
 *
 * <p>When a preparation lobby is configured, the event is fired after the
 * preparation phase ends and lanes/players have entered the match; otherwise it
 * is fired as soon as the match has been registered. A match that fails to start
 * never fires this event. The event is fired after the match is visible through
 * {@code TowerWarsService#getMatch(UUID)}.</p>
 */
public final class TowerWarsGameStartEvent extends Event {

    private static final HandlerList HANDLERS = new HandlerList();

    private final UUID matchId;
    private final String arenaName;
    private final GameMode mode;
    private final int teamSize;
    private final List<LaneSnapshot> lanes;

    /**
     * @param matchId   id of the started match
     * @param arenaName arena the match runs in
     * @param mode      solo or team mode
     * @param teamSize  players per lane/team
     * @param lanes     lane snapshots in arena lane order
     */
    public TowerWarsGameStartEvent(@NotNull UUID matchId, @NotNull String arenaName, @NotNull GameMode mode,
                                   int teamSize, @NotNull List<LaneSnapshot> lanes) {
        this.matchId = Objects.requireNonNull(matchId, "matchId");
        this.arenaName = Objects.requireNonNull(arenaName, "arenaName");
        this.mode = Objects.requireNonNull(mode, "mode");
        this.teamSize = teamSize;
        this.lanes = List.copyOf(Objects.requireNonNull(lanes, "lanes"));
    }

    public @NotNull UUID getMatchId() {
        return matchId;
    }

    public @NotNull String getArenaName() {
        return arenaName;
    }

    public @NotNull GameMode getMode() {
        return mode;
    }

    public int getTeamSize() {
        return teamSize;
    }

    /** Unmodifiable lane snapshots in arena lane order. */
    public @NotNull List<LaneSnapshot> getLanes() {
        return lanes;
    }

    /** UUIDs of every player assigned to a lane, in lane order. */
    public @NotNull List<UUID> getPlayerIds() {
        List<UUID> ids = new ArrayList<>();
        for (LaneSnapshot lane : lanes) {
            ids.addAll(lane.players());
        }
        return List.copyOf(ids);
    }

    @Override
    public @NotNull HandlerList getHandlers() {
        return HANDLERS;
    }

    public static @NotNull HandlerList getHandlerList() {
        return HANDLERS;
    }
}
