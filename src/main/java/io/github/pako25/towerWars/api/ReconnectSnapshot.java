package io.github.pako25.towerWars.api;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;
import java.util.UUID;

/**
 * Immutable snapshot of one player's active mid-match reconnect grace window.
 *
 * @param playerId         disconnected player's UUID
 * @param playerName       player name, or {@code null} when no session is registered
 * @param matchId          match the player is holding a slot in
 * @param laneId           lane/team the player is holding a slot in
 * @param expiresAtTick    server tick at which the shared lane grace expires
 * @param remainingSeconds whole seconds left before the grace expires
 */
public record ReconnectSnapshot(
        @NotNull UUID playerId,
        @Nullable String playerName,
        @NotNull UUID matchId,
        @NotNull UUID laneId,
        long expiresAtTick,
        int remainingSeconds) {

    public ReconnectSnapshot {
        Objects.requireNonNull(playerId, "playerId");
        Objects.requireNonNull(matchId, "matchId");
        Objects.requireNonNull(laneId, "laneId");
    }
}
