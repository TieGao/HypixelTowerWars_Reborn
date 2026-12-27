package io.github.pako25.towerWars.api.event;

import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.NotNull;

import java.util.Objects;
import java.util.UUID;

/**
 * Fired after a reconnect grace window expired without the player returning and
 * the offline forfeit handling has been applied. Notification only.
 */
public final class TowerWarsReconnectExpireEvent extends Event {

    private static final HandlerList HANDLERS = new HandlerList();

    private final UUID playerId;
    private final UUID matchId;
    private final UUID laneId;

    /**
     * @param playerId player whose grace expired
     * @param matchId  match they forfeited
     * @param laneId   lane/team they forfeited
     */
    public TowerWarsReconnectExpireEvent(@NotNull UUID playerId, @NotNull UUID matchId, @NotNull UUID laneId) {
        this.playerId = Objects.requireNonNull(playerId, "playerId");
        this.matchId = Objects.requireNonNull(matchId, "matchId");
        this.laneId = Objects.requireNonNull(laneId, "laneId");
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

    @Override
    public @NotNull HandlerList getHandlers() {
        return HANDLERS;
    }

    public static @NotNull HandlerList getHandlerList() {
        return HANDLERS;
    }
}
