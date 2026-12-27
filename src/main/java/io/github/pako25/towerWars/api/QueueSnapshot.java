package io.github.pako25.towerWars.api;

import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Immutable snapshot of one lobby queue.
 *
 * @param arenaName        arena this queue is for
 * @param mode             solo or team mode
 * @param teamSize         effective players per lane/team
 * @param minPlayers       minimum players needed before the queue is startable
 * @param maxPlayers       queue capacity ({@code lanes * teamSize})
 * @param laneCount        number of lanes in the arena
 * @param players          UUIDs of queued players in join order
 * @param startable        true when the current player count satisfies the start rules
 * @param countingDown     true while the start countdown is running
 * @param countdownSeconds whole seconds left on the start countdown, 0 when not counting down
 */
public record QueueSnapshot(
        @NotNull String arenaName,
        @NotNull GameMode mode,
        int teamSize,
        int minPlayers,
        int maxPlayers,
        int laneCount,
        @NotNull List<UUID> players,
        boolean startable,
        boolean countingDown,
        int countdownSeconds) {

    public QueueSnapshot {
        Objects.requireNonNull(arenaName, "arenaName");
        Objects.requireNonNull(mode, "mode");
        players = List.copyOf(Objects.requireNonNull(players, "players"));
    }

    /** True when {@code playerId} is waiting in this queue. */
    public boolean containsPlayer(UUID playerId) {
        return playerId != null && players.contains(playerId);
    }

    /** Number of players currently waiting in this queue. */
    public int size() {
        return players.size();
    }
}
