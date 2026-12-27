package io.github.pako25.towerWars.api.event;

import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.NotNull;

import java.util.Objects;
import java.util.UUID;

/**
 * Fired before a player sells a tower from the tower menu.
 *
 * <p>Only deliberate player sales fire this event; towers torn down when a lane
 * dies or a match ends are cleanup and never fire it. Cancelling keeps the
 * tower and prevents the refund.</p>
 */
public final class TowerWarsTowerSellEvent extends Event implements Cancellable {

    private static final HandlerList HANDLERS = new HandlerList();

    private final UUID playerId;
    private final UUID matchId;
    private final String arenaName;
    private final UUID laneId;
    private final String towerType;
    private final int level;
    private final int prestige;
    private final int originalCost;
    private final int refund;
    private final String worldName;
    private final int x;
    private final int y;
    private final int z;
    private boolean cancelled;

    /**
     * @param playerId     player selling the tower
     * @param matchId      match the tower belongs to
     * @param arenaName    arena of the match
     * @param laneId       lane holding the tower
     * @param towerType    tower type identifier
     * @param level        tower level at sale time
     * @param prestige     tower prestige tier at sale time
     * @param originalCost gold the tower originally cost
     * @param refund       gold the player would receive right now if not cancelled
     * @param worldName    arena world name
     * @param x            tower block X
     * @param y            tower block Y
     * @param z            tower block Z
     */
    public TowerWarsTowerSellEvent(@NotNull UUID playerId, @NotNull UUID matchId, @NotNull String arenaName,
                                   @NotNull UUID laneId, @NotNull String towerType, int level, int prestige,
                                   int originalCost, int refund, @NotNull String worldName, int x, int y, int z) {
        this.playerId = Objects.requireNonNull(playerId, "playerId");
        this.matchId = Objects.requireNonNull(matchId, "matchId");
        this.arenaName = Objects.requireNonNull(arenaName, "arenaName");
        this.laneId = Objects.requireNonNull(laneId, "laneId");
        this.towerType = Objects.requireNonNull(towerType, "towerType");
        this.level = level;
        this.prestige = prestige;
        this.originalCost = originalCost;
        this.refund = refund;
        this.worldName = Objects.requireNonNull(worldName, "worldName");
        this.x = x;
        this.y = y;
        this.z = z;
    }

    public @NotNull UUID getPlayerId() {
        return playerId;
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

    public @NotNull String getTowerType() {
        return towerType;
    }

    public int getLevel() {
        return level;
    }

    public int getPrestige() {
        return prestige;
    }

    public int getOriginalCost() {
        return originalCost;
    }

    public int getRefund() {
        return refund;
    }

    public @NotNull String getWorldName() {
        return worldName;
    }

    public int getX() {
        return x;
    }

    public int getY() {
        return y;
    }

    public int getZ() {
        return z;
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
