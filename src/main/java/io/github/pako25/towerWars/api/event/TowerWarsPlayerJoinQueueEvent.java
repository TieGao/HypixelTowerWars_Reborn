package io.github.pako25.towerWars.api.event;

import io.github.pako25.towerWars.api.GameMode;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.NotNull;

import java.util.Objects;
import java.util.UUID;

/**
 * Fired before a player is added to a lobby queue.
 *
 * <p>Cancelling prevents the queue join completely: no queue entry, snapshot,
 * teleport, lobby item or countdown change happens. For a party join the event
 * is fired once per member before any member is queued, so cancelling one
 * member's event rejects the whole batch atomically.</p>
 */
public final class TowerWarsPlayerJoinQueueEvent extends Event implements Cancellable {

    private static final HandlerList HANDLERS = new HandlerList();

    private final UUID playerId;
    private final String arenaName;
    private final GameMode mode;
    private final int teamSize;
    private final int playersInQueueBefore;
    private final int maxPlayers;
    private boolean cancelled;

    /**
     * @param playerId            player trying to join
     * @param arenaName           arena whose queue is joined
     * @param mode                solo or team queue
     * @param teamSize            effective players per lane/team
     * @param playersInQueueBefore number of players already waiting in this arena's queue
     * @param maxPlayers          queue capacity
     */
    public TowerWarsPlayerJoinQueueEvent(@NotNull UUID playerId, @NotNull String arenaName,
                                         @NotNull GameMode mode, int teamSize,
                                         int playersInQueueBefore, int maxPlayers) {
        this.playerId = Objects.requireNonNull(playerId, "playerId");
        this.arenaName = Objects.requireNonNull(arenaName, "arenaName");
        this.mode = Objects.requireNonNull(mode, "mode");
        this.teamSize = teamSize;
        this.playersInQueueBefore = playersInQueueBefore;
        this.maxPlayers = maxPlayers;
    }

    public @NotNull UUID getPlayerId() {
        return playerId;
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

    public int getPlayersInQueueBefore() {
        return playersInQueueBefore;
    }

    public int getMaxPlayers() {
        return maxPlayers;
    }

    @Override
    public boolean isCancelled() {
        return cancelled;
    }

    @Override
    public void setCancelled(boolean cancel) {
        this.cancelled = cancel;
    }

    @Override
    public @NotNull HandlerList getHandlers() {
        return HANDLERS;
    }

    public static @NotNull HandlerList getHandlerList() {
        return HANDLERS;
    }
}
