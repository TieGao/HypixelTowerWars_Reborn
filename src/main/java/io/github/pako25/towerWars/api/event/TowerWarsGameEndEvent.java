package io.github.pako25.towerWars.api.event;

import io.github.pako25.towerWars.api.GameMode;
import io.github.pako25.towerWars.api.MatchEndReason;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Fired once when a started match has finished its teardown.
 *
 * <p>The event is fired after every lane has been closed, players have been
 * released and the arena has been freed. A match that never started does not
 * fire this event. This is a notification event and cannot be cancelled.</p>
 */
public final class TowerWarsGameEndEvent extends Event {

    private static final HandlerList HANDLERS = new HandlerList();

    private final UUID matchId;
    private final String arenaName;
    private final GameMode mode;
    private final MatchEndReason reason;
    private final boolean ranked;
    private final UUID winnerLaneId;
    private final List<UUID> winnerPlayerIds;
    private final int eliminations;

    /**
     * @param matchId          id of the ended match
     * @param arenaName        arena the match ran in
     * @param mode             solo or team mode
     * @param reason           why the match ended
     * @param ranked           true when the result counts for win/loss statistics
     * @param winnerLaneId     winning lane id, or {@code null} when no lane won (timeout, abort, ...)
     * @param winnerPlayerIds  UUIDs of the winning lane's players, empty when no lane won
     * @param eliminations     number of lanes eliminated during the match
     */
    public TowerWarsGameEndEvent(@NotNull UUID matchId, @NotNull String arenaName, @NotNull GameMode mode,
                                 @NotNull MatchEndReason reason, boolean ranked, @Nullable UUID winnerLaneId,
                                 @NotNull List<UUID> winnerPlayerIds, int eliminations) {
        this.matchId = Objects.requireNonNull(matchId, "matchId");
        this.arenaName = Objects.requireNonNull(arenaName, "arenaName");
        this.mode = Objects.requireNonNull(mode, "mode");
        this.reason = Objects.requireNonNull(reason, "reason");
        this.ranked = ranked;
        this.winnerLaneId = winnerLaneId;
        this.winnerPlayerIds = List.copyOf(Objects.requireNonNull(winnerPlayerIds, "winnerPlayerIds"));
        this.eliminations = eliminations;
    }

    public @NotNull UUID getMatchId() {
        return matchId;
    }

    public @NotNull String getArenaName() {
        return arenaName;
    }

    public @NotNull GameMode getMode() {
        return mode;
    }

    public @NotNull MatchEndReason getReason() {
        return reason;
    }

    public boolean isRanked() {
        return ranked;
    }

    public @Nullable UUID getWinnerLaneId() {
        return winnerLaneId;
    }

    /** Unmodifiable UUIDs of the winning lane's players. */
    public @NotNull List<UUID> getWinnerPlayerIds() {
        return winnerPlayerIds;
    }

    public int getEliminations() {
        return eliminations;
    }

    @Override
    public @NotNull HandlerList getHandlers() {
        return HANDLERS;
    }

    public static @NotNull HandlerList getHandlerList() {
        return HANDLERS;
    }
}
