package io.github.pako25.towerWars.api;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;
import java.util.UUID;

/**
 * Immutable snapshot of one configured arena and its current occupancy.
 *
 * @param arenaName        arena name
 * @param enabled          whether the arena is enabled in its configuration
 * @param free             true when no match is running and nobody is editing it
 * @param editing          true while an editor session owns the arena
 * @param occupiedByMatch  true while a match (including preparation) is running
 * @param queuedPlayers    number of players currently queued for this arena
 * @param maxPlayers       capacity shown for the arena (waiting queue capacity or solo lane count)
 * @param matchId          id of the running match, or {@code null} when none is running
 */
public record ArenaSnapshot(
        @NotNull String arenaName,
        boolean enabled,
        boolean free,
        boolean editing,
        boolean occupiedByMatch,
        int queuedPlayers,
        int maxPlayers,
        @Nullable UUID matchId) {

    public ArenaSnapshot {
        Objects.requireNonNull(arenaName, "arenaName");
    }
}
