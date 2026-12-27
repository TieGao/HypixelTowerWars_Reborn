package io.github.pako25.towerWars.api.event;

import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;
import java.util.UUID;

/**
 * Fired before a player selects a skill (lobby, preparation lobby or command).
 *
 * <p>Cancelling keeps the previous skill selection and does not persist or
 * announce the new one.</p>
 */
public final class TowerWarsSkillSelectEvent extends Event implements Cancellable {

    private static final HandlerList HANDLERS = new HandlerList();

    private final UUID playerId;
    private final UUID matchId;
    private final String arenaName;
    private final UUID laneId;
    private final String previousSkillId;
    private final String newSkillId;
    private boolean cancelled;

    /**
     * @param playerId        player selecting a skill
     * @param matchId         current match id (preparation lobby), or {@code null} outside a match
     * @param arenaName       current arena (queue/preparation lobby), or {@code null} when idle
     * @param laneId          current lane, or {@code null} when not assigned to a lane yet
     * @param previousSkillId skill id active before the selection
     * @param newSkillId      skill id being selected
     */
    public TowerWarsSkillSelectEvent(@NotNull UUID playerId, @Nullable UUID matchId, @Nullable String arenaName,
                                     @Nullable UUID laneId, @NotNull String previousSkillId,
                                     @NotNull String newSkillId) {
        this.playerId = Objects.requireNonNull(playerId, "playerId");
        this.matchId = matchId;
        this.arenaName = arenaName;
        this.laneId = laneId;
        this.previousSkillId = Objects.requireNonNull(previousSkillId, "previousSkillId");
        this.newSkillId = Objects.requireNonNull(newSkillId, "newSkillId");
    }

    public @NotNull UUID getPlayerId() {
        return playerId;
    }

    public @Nullable UUID getMatchId() {
        return matchId;
    }

    public @Nullable String getArenaName() {
        return arenaName;
    }

    public @Nullable UUID getLaneId() {
        return laneId;
    }

    public @NotNull String getPreviousSkillId() {
        return previousSkillId;
    }

    public @NotNull String getNewSkillId() {
        return newSkillId;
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
