package io.github.pako25.towerWars.api;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;
import java.util.UUID;

/**
 * Immutable snapshot of one player's current TowerWars session.
 *
 * <p>{@code gold}, {@code income} and {@code stock} mirror the live player
 * values; they are only meaningful while {@link #status()} is
 * {@link PlayerStatus#PLAYING} (outside a match they are the player's stored
 * defaults). {@code skillId} is the resolved skill while playing and may be
 * {@code null} before the first selection.</p>
 *
 * @param playerId             player UUID
 * @param playerName           player name, or {@code null} when no Bukkit player is attached
 * @param online               whether the attached Bukkit player is online
 * @param status               current session state
 * @param arenaName            arena of the current queue/preparation/match/editor session, or {@code null}
 * @param matchId              match id of the current preparation/match/spectator/grace session, or {@code null}
 * @param laneId               lane id inside the current match, or {@code null} when not assigned
 * @param gold                 current gold (shared team pool while playing)
 * @param income               current income (shared team pool while playing)
 * @param stock                personal monster stock
 * @param skillId              active skill id, or {@code null} when unknown
 * @param skillCooldownSeconds whole seconds until the active skill is ready again, 0 when ready or not in a match
 */
public record PlayerSessionSnapshot(
        @NotNull UUID playerId,
        @Nullable String playerName,
        boolean online,
        @NotNull PlayerStatus status,
        @Nullable String arenaName,
        @Nullable UUID matchId,
        @Nullable UUID laneId,
        int gold,
        int income,
        int stock,
        @Nullable String skillId,
        int skillCooldownSeconds) {

    public PlayerSessionSnapshot {
        Objects.requireNonNull(playerId, "playerId");
        Objects.requireNonNull(status, "status");
    }

    /** True when the player is in any non-idle session. */
    public boolean isActive() {
        return status.isActive();
    }
}
