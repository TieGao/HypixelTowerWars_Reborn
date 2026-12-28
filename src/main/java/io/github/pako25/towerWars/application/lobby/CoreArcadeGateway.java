package io.github.pako25.towerWars.application.lobby;

import io.github.arcadecore.api.ArcadeApi;
import io.github.arcadecore.api.LeaseAcquireResult;
import io.github.arcadecore.api.LeaseState;
import io.github.arcadecore.api.PartySnapshot;
import io.github.arcadecore.api.PlayerLease;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * {@link ArcadeGateway} backed by the live ArcadeCore services obtained from
 * Bukkit's {@code ServicesManager}. All methods run on the server thread and
 * delegate synchronously; the gateway keeps no state of its own.
 */
public final class CoreArcadeGateway implements ArcadeGateway {

    private final ArcadeApi api;

    public CoreArcadeGateway(ArcadeApi api) {
        this.api = Objects.requireNonNull(api, "api");
    }

    @Override
    public PartySnapshot partyOf(UUID playerId) {
        PartySnapshot snapshot = api.parties().partyOf(playerId);
        return snapshot == null ? PartySnapshot.solo(playerId) : snapshot;
    }

    @Override
    public List<UUID> partyMembers(UUID playerId) {
        if (playerId == null) return List.of();
        return api.parties().getMembers(playerId);
    }

    @Override
    public String partyIdOf(UUID playerId) {
        UUID id = api.parties().partyIdOf(playerId);
        return id == null ? null : id.toString();
    }

    @Override
    public LeaseAcquireResult tryAcquireQueued(PartySnapshot party, UUID ticketId) {
        return api.leases().tryAcquireAll(party, GAME_ID, ticketId, LeaseState.QUEUED);
    }

    @Override
    public LeaseAcquireResult tryAcquireEditor(UUID playerId, UUID ticketId) {
        return api.leases().tryAcquireAll(PartySnapshot.solo(playerId), GAME_ID, ticketId, LeaseState.EDITING);
    }

    @Override
    public boolean advance(UUID playerId, UUID ticketId, UUID matchId, LeaseState newState) {
        if (playerId == null || ticketId == null || newState == null) return false;
        if (matchId != null) {
            return api.leases().advanceTicket(GAME_ID, ticketId, matchId, newState).success();
        }
        return api.leases().advancePlayer(playerId, GAME_ID, ticketId, newState).success();
    }

    @Override
    public boolean advancePlayer(UUID playerId, UUID ticketId, LeaseState newState) {
        if (playerId == null || ticketId == null || newState == null) return false;
        return api.leases().advancePlayer(playerId, GAME_ID, ticketId, newState).success();
    }

    @Override
    public List<PlayerLease> releasePlayer(UUID playerId, UUID ticketId) {
        if (playerId == null || ticketId == null) return List.of();
        return api.leases().releasePlayer(playerId, GAME_ID, ticketId);
    }

    @Override
    public List<PlayerLease> releaseMatch(UUID matchId) {
        if (matchId == null) return List.of();
        return api.leases().releaseMatch(GAME_ID, matchId);
    }

    @Override
    public Optional<PlayerLease> leaseOf(UUID playerId) {
        return api.leases().leaseOf(playerId);
    }
}
