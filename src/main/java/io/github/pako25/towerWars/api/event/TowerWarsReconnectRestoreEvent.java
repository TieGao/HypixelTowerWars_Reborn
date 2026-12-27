package io.github.pako25.towerWars.api.event;

import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.NotNull;

import java.util.Objects;
import java.util.UUID;

/**
 * Fired after a player rejoined within their reconnect grace window and was
 * restored into their match. Notification only.
 */
public final class TowerWarsReconnectRestoreEvent extends Event {

    private static final HandlerList HANDLERS = new HandlerList();

    private final UUID playerId;
    private final UUID matchId;
    private final UUID laneId;
    private final int secondsLeft;

    /**
     * @param playerId    player who reconnected
     * @param matchId     match the player returned to
     * @param laneId      lane/team the player returned to
     * @param secondsLeft whole seconds of grace that were still left at reconnect time
     */
    public TowerWarsReconnectRestoreEvent(@NotNull UUID playerId, @NotNull UUID matchId, @NotNull UUID laneId,
                                          int secondsLeft) {
        this.playerId = Objects.requireNonNull(playerId, "playerId");
        this.matchId = Objects.requireNonNull(matchId, "matchId");
        this.laneId = Objects.requireNonNull(laneId, "laneId");
        this.secondsLeft = secondsLeft;
    }

    public @NotNull UUID getPlayerId() {
        return playerId;
    }

    public @NotNull UUID getMatchId() {
        return matchId;
    }

    public @NotNull UUID getLaneId() {
        return laneId;
    }

    public int getSecondsLeft() {
        return secondsLeft;
    }

    @Override
    public @NotNull HandlerList getHandlers() {
        return HANDLERS;
    }

    public static @NotNull HandlerList getHandlerList() {
        return HANDLERS;
    }
}
