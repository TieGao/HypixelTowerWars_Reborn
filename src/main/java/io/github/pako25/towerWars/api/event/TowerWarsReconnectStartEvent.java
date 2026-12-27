package io.github.pako25.towerWars.api.event;

import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.NotNull;

import java.util.Objects;
import java.util.UUID;

/**
 * Fired after an active match participant disconnected and their lane/team slot
 * was placed into the reconnect grace window. Notification only.
 */
public final class TowerWarsReconnectStartEvent extends Event {

    private static final HandlerList HANDLERS = new HandlerList();

    private final UUID playerId;
    private final UUID matchId;
    private final UUID laneId;
    private final int graceSeconds;
    private final long expiresAtTick;

    /**
     * @param playerId      disconnected player
     * @param matchId       match holding the player's slot
     * @param laneId        lane/team holding the player's slot
     * @param graceSeconds  configured grace length in seconds
     * @param expiresAtTick server tick at which the shared lane grace expires
     */
    public TowerWarsReconnectStartEvent(@NotNull UUID playerId, @NotNull UUID matchId, @NotNull UUID laneId,
                                        int graceSeconds, long expiresAtTick) {
        this.playerId = Objects.requireNonNull(playerId, "playerId");
        this.matchId = Objects.requireNonNull(matchId, "matchId");
        this.laneId = Objects.requireNonNull(laneId, "laneId");
        this.graceSeconds = graceSeconds;
        this.expiresAtTick = expiresAtTick;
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

    public int getGraceSeconds() {
        return graceSeconds;
    }

    public long getExpiresAtTick() {
        return expiresAtTick;
    }

    @Override
    public @NotNull HandlerList getHandlers() {
        return HANDLERS;
    }

    public static @NotNull HandlerList getHandlerList() {
        return HANDLERS;
    }
}
