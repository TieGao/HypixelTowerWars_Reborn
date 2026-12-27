package io.github.pako25.towerWars.api.event;

import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.NotNull;

import java.util.Objects;
import java.util.UUID;

/**
 * Fired before a tower is placed and paid for.
 *
 * <p>Fired after the placement has been validated (lane alive, spot free and
 * inside the lane bounds, tower limit not reached) and before gold is deducted
 * or any tower entity is created. Cancelling leaves the player's gold and the
 * lane unchanged.</p>
 */
public final class TowerWarsTowerPlaceEvent extends Event implements Cancellable {

    private static final HandlerList HANDLERS = new HandlerList();

    private final UUID playerId;
    private final UUID matchId;
    private final String arenaName;
    private final UUID laneId;
    private final String towerType;
    private final int level;
    private final int prestige;
    private final int cost;
    private final String worldName;
    private final int x;
    private final int y;
    private final int z;
    private final int towersPlacedBefore;
    private final int maxTowers;
    private boolean cancelled;

    /**
     * @param playerId           player placing the tower
     * @param matchId            match the player is playing
     * @param arenaName          arena of the match
     * @param laneId             lane the tower would be placed on
     * @param towerType          tower type identifier
     * @param level              tower level being placed
     * @param prestige           tower prestige/specialisation tier being placed
     * @param cost               gold that would be charged
     * @param worldName          arena world name
     * @param x                  target block X
     * @param y                  target block Y
     * @param z                  target block Z
     * @param towersPlacedBefore towers already placed on the lane before this one
     * @param maxTowers          maximum towers allowed on the lane
     */
    public TowerWarsTowerPlaceEvent(@NotNull UUID playerId, @NotNull UUID matchId, @NotNull String arenaName,
                                    @NotNull UUID laneId, @NotNull String towerType, int level, int prestige,
                                    int cost, @NotNull String worldName, int x, int y, int z,
                                    int towersPlacedBefore, int maxTowers) {
        this.playerId = Objects.requireNonNull(playerId, "playerId");
        this.matchId = Objects.requireNonNull(matchId, "matchId");
        this.arenaName = Objects.requireNonNull(arenaName, "arenaName");
        this.laneId = Objects.requireNonNull(laneId, "laneId");
        this.towerType = Objects.requireNonNull(towerType, "towerType");
        this.level = level;
        this.prestige = prestige;
        this.cost = cost;
        this.worldName = Objects.requireNonNull(worldName, "worldName");
        this.x = x;
        this.y = y;
        this.z = z;
        this.towersPlacedBefore = towersPlacedBefore;
        this.maxTowers = maxTowers;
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

    public int getCost() {
        return cost;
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

    public int getTowersPlacedBefore() {
        return towersPlacedBefore;
    }

    public int getMaxTowers() {
        return maxTowers;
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
