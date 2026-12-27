package io.github.pako25.towerWars.api.event;

import io.github.pako25.towerWars.api.TowerUpgradeKind;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.NotNull;

import java.util.Objects;
import java.util.UUID;

/**
 * Fired before a tower is upgraded to the next level or specialised into a
 * prestige branch.
 *
 * <p>Fired before gold is deducted and before the tower's stats/entities are
 * replaced. Cancelling leaves the tower, its stats and the player's gold
 * untouched.</p>
 */
public final class TowerWarsTowerUpgradeEvent extends Event implements Cancellable {

    private static final HandlerList HANDLERS = new HandlerList();

    private final UUID playerId;
    private final UUID matchId;
    private final String arenaName;
    private final UUID laneId;
    private final String towerType;
    private final TowerUpgradeKind kind;
    private final int currentLevel;
    private final int currentPrestige;
    private final int newLevel;
    private final int newPrestige;
    private final int cost;
    private final String worldName;
    private final int x;
    private final int y;
    private final int z;
    private boolean cancelled;

    /**
     * @param playerId        player paying for the upgrade
     * @param matchId         match the tower belongs to
     * @param arenaName       arena of the match
     * @param laneId          lane holding the tower
     * @param towerType       tower type identifier
     * @param kind            level upgrade or prestige specialisation
     * @param currentLevel    tower level before the upgrade
     * @param currentPrestige tower prestige tier before the upgrade
     * @param newLevel        tower level after the upgrade
     * @param newPrestige     tower prestige tier after the upgrade
     * @param cost            gold that would be charged
     * @param worldName       arena world name
     * @param x               tower block X
     * @param y               tower block Y
     * @param z               tower block Z
     */
    public TowerWarsTowerUpgradeEvent(@NotNull UUID playerId, @NotNull UUID matchId, @NotNull String arenaName,
                                      @NotNull UUID laneId, @NotNull String towerType, @NotNull TowerUpgradeKind kind,
                                      int currentLevel, int currentPrestige, int newLevel, int newPrestige,
                                      int cost, @NotNull String worldName, int x, int y, int z) {
        this.playerId = Objects.requireNonNull(playerId, "playerId");
        this.matchId = Objects.requireNonNull(matchId, "matchId");
        this.arenaName = Objects.requireNonNull(arenaName, "arenaName");
        this.laneId = Objects.requireNonNull(laneId, "laneId");
        this.towerType = Objects.requireNonNull(towerType, "towerType");
        this.kind = Objects.requireNonNull(kind, "kind");
        this.currentLevel = currentLevel;
        this.currentPrestige = currentPrestige;
        this.newLevel = newLevel;
        this.newPrestige = newPrestige;
        this.cost = cost;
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

    public @NotNull TowerUpgradeKind getKind() {
        return kind;
    }

    public int getCurrentLevel() {
        return currentLevel;
    }

    public int getCurrentPrestige() {
        return currentPrestige;
    }

    public int getNewLevel() {
        return newLevel;
    }

    public int getNewPrestige() {
        return newPrestige;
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
