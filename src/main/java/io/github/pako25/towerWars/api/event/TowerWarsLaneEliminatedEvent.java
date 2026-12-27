package io.github.pako25.towerWars.api.event;

import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Fired after a lane loses its last life during a running match.
 *
 * <p>Fired after the lane is marked dead, and before a resulting
 * {@code TowerWarsGameEndEvent} when this was the last lane standing. In a
 * single-round match the lane is removed from the match; in a multi-round match
 * the lane is only out of the current round and its players stay in the match
 * to be revived for the next round (until the whole match ends). Lanes torn
 * down only because the whole match is ending (timeout, server shutdown, admin
 * abort, internal error, failed start) do not fire this event. This is a
 * notification event and cannot be cancelled.</p>
 */
public final class TowerWarsLaneEliminatedEvent extends Event {

    private static final HandlerList HANDLERS = new HandlerList();

    private final UUID matchId;
    private final String arenaName;
    private final UUID laneId;
    private final int laneIndex;
    private final String color;
    private final List<UUID> eliminatedPlayerIds;
    private final int remainingLanes;

    /**
     * @param matchId             match the lane belonged to
     * @param arenaName           arena of the match
     * @param laneId              id of the eliminated lane
     * @param laneIndex           zero-based lane index in the arena
     * @param color               lane colour identifier (for example {@code red}, {@code dark_aqua})
     * @param eliminatedPlayerIds UUIDs of the lane's players at elimination time
     * @param remainingLanes      number of lanes still alive after this elimination
     */
    public TowerWarsLaneEliminatedEvent(@NotNull UUID matchId, @NotNull String arenaName, @NotNull UUID laneId,
                                        int laneIndex, @NotNull String color,
                                        @NotNull List<UUID> eliminatedPlayerIds, int remainingLanes) {
        this.matchId = Objects.requireNonNull(matchId, "matchId");
        this.arenaName = Objects.requireNonNull(arenaName, "arenaName");
        this.laneId = Objects.requireNonNull(laneId, "laneId");
        this.laneIndex = laneIndex;
        this.color = Objects.requireNonNull(color, "color");
        this.eliminatedPlayerIds = List.copyOf(Objects.requireNonNull(eliminatedPlayerIds, "eliminatedPlayerIds"));
        this.remainingLanes = remainingLanes;
    }

    public @NotNull UUID getMatchId() {
        return matchId;
    }

    public @NotNull String getArenaName() {
        return arenaName;
    }

    public @NotNull UUID getLaneId() {
        return laneId;
    }

    public int getLaneIndex() {
        return laneIndex;
    }

    public @NotNull String getColor() {
        return color;
    }

    /** Unmodifiable UUIDs of the eliminated lane's players. */
    public @NotNull List<UUID> getEliminatedPlayerIds() {
        return eliminatedPlayerIds;
    }

    public int getRemainingLanes() {
        return remainingLanes;
    }

    @Override
    public @NotNull HandlerList getHandlers() {
        return HANDLERS;
    }

    public static @NotNull HandlerList getHandlerList() {
        return HANDLERS;
    }
}
