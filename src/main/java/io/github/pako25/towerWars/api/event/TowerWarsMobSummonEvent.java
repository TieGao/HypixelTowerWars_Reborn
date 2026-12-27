package io.github.pako25.towerWars.api.event;

import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.NotNull;

import java.util.Objects;
import java.util.UUID;

/**
 * Fired before a player pays for and summons monsters.
 *
 * <p>Fired once per summon transaction (manual menu click, auto-summon or any
 * other caller of the summon transaction) before stock or gold is deducted and
 * before monsters are queued on the other lanes. Cancelling leaves stock, gold,
 * income and the lanes untouched.</p>
 */
public final class TowerWarsMobSummonEvent extends Event implements Cancellable {

    private static final HandlerList HANDLERS = new HandlerList();

    private final UUID playerId;
    private final UUID matchId;
    private final String arenaName;
    private final UUID laneId;
    private final String mobType;
    private final int cost;
    private final int income;
    private boolean cancelled;

    /**
     * @param playerId  player summoning the monster
     * @param matchId   match the player is playing
     * @param arenaName arena of the match
     * @param laneId    summoner's lane
     * @param mobType   monster type identifier
     * @param cost      gold that would be charged
     * @param income    income that would be gained
     */
    public TowerWarsMobSummonEvent(@NotNull UUID playerId, @NotNull UUID matchId, @NotNull String arenaName,
                                   @NotNull UUID laneId, @NotNull String mobType, int cost, int income) {
        this.playerId = Objects.requireNonNull(playerId, "playerId");
        this.matchId = Objects.requireNonNull(matchId, "matchId");
        this.arenaName = Objects.requireNonNull(arenaName, "arenaName");
        this.laneId = Objects.requireNonNull(laneId, "laneId");
        this.mobType = Objects.requireNonNull(mobType, "mobType");
        this.cost = cost;
        this.income = income;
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

    public @NotNull String getMobType() {
        return mobType;
    }

    public int getCost() {
        return cost;
    }

    public int getIncome() {
        return income;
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
