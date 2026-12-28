package io.github.pako25.towerWars.application.lobby;

import io.github.arcadecore.api.LeaseAcquireResult;
import io.github.arcadecore.api.LeaseState;
import io.github.arcadecore.api.PartySnapshot;
import io.github.arcadecore.api.PlayerLease;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * TowerWars' narrow view of the shared ArcadeCore services.
 *
 * <p>TowerWars keeps its own matchmaking, queues, preparation area, arenas and
 * reconnect-grace timer. Everything about the shared lobby, the shared party,
 * the per-player lobby baseline snapshot and the session lease is delegated to
 * ArcadeCore through this gateway. Keeping this interface small makes the
 * integration boundaries explicit and keeps TowerWars' domain code plugin-free.</p>
 */
public interface ArcadeGateway {

    /** ArcadeCore game identifier for TowerWars. */
    String GAME_ID = "towerwars";

    /** @return immutable shared-party snapshot of the player (solo snapshot when ungrouped) */
    PartySnapshot partyOf(UUID playerId);

    /** @return ordered party members including the leader (singleton list when solo) */
    List<UUID> partyMembers(UUID playerId);

    /** @return stable shared-party id of the player, or {@code null} when solo */
    String partyIdOf(UUID playerId);

    /**
     * Atomically acquires a {@code QUEUED} lease for every member of the supplied
     * party snapshot (or the solo snapshot). Nothing is written on failure.
     */
    LeaseAcquireResult tryAcquireQueued(PartySnapshot party, UUID ticketId);

    /** Acquires an {@code EDITING} lease for the arena editor. */
    LeaseAcquireResult tryAcquireEditor(UUID playerId, UUID ticketId);

    /**
     * Advances the ticket owned by {@code playerId}. When {@code matchId} is
     * non-null the ticket advance also binds that match id (required before
     * entering {@code PLAYING}). Same-state advances are idempotent.
     *
     * @return {@code true} when the advance succeeded
     */
    boolean advance(UUID playerId, UUID ticketId, UUID matchId, LeaseState newState);

    /** Advances exactly this player's lease within the expected ticket. */
    boolean advancePlayer(UUID playerId, UUID ticketId, LeaseState newState);

    /** Releases exactly this player's lease when game and ticket still match (expected-value). */
    List<PlayerLease> releasePlayer(UUID playerId, UUID ticketId);

    /** Releases every lease bound to the match. */
    List<PlayerLease> releaseMatch(UUID matchId);

    /** @return current lease of the player, if any */
    Optional<PlayerLease> leaseOf(UUID playerId);
}
