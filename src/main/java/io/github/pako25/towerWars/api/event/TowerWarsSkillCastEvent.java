package io.github.pako25.towerWars.api.event;

import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.NotNull;

import java.util.Objects;
import java.util.UUID;

/**
 * Fired before a player casts their active skill.
 *
 * <p>Fired after the state, permission, liveness and cooldown checks passed and
 * before the skill behaviour runs. Cancelling prevents the cast, its effects and
 * its cooldown.</p>
 */
public final class TowerWarsSkillCastEvent extends Event implements Cancellable {

    private static final HandlerList HANDLERS = new HandlerList();

    private final UUID playerId;
    private final UUID matchId;
    private final String arenaName;
    private final UUID laneId;
    private final String skillId;
    private final int cooldownSeconds;
    private boolean cancelled;

    /**
     * @param playerId        player casting the skill
     * @param matchId         match the player is playing
     * @param arenaName       arena of the match
     * @param laneId          caster's lane
     * @param skillId         skill id being cast
     * @param cooldownSeconds cooldown that would be applied after a successful cast
     */
    public TowerWarsSkillCastEvent(@NotNull UUID playerId, @NotNull UUID matchId, @NotNull String arenaName,
                                   @NotNull UUID laneId, @NotNull String skillId, int cooldownSeconds) {
        this.playerId = Objects.requireNonNull(playerId, "playerId");
        this.matchId = Objects.requireNonNull(matchId, "matchId");
        this.arenaName = Objects.requireNonNull(arenaName, "arenaName");
        this.laneId = Objects.requireNonNull(laneId, "laneId");
        this.skillId = Objects.requireNonNull(skillId, "skillId");
        this.cooldownSeconds = cooldownSeconds;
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

    public @NotNull String getSkillId() {
        return skillId;
    }

    public int getCooldownSeconds() {
        return cooldownSeconds;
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
