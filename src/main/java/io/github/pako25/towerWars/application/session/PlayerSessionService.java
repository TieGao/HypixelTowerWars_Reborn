package io.github.pako25.towerWars.application.session;

import io.github.pako25.towerWars.domain.session.SessionState;

import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Instance-owned registry of active player sessions and pending lobby snapshots.
 *
 * <p>Replaces the static {@code TWPlayerMap} / {@code PENDING_LOBBY_SNAPSHOTS}
 * fields. All entries are keyed by player UUID; duplicate registrations for the
 * same UUID are rejected so a stale object can never displace a live session.
 * The class is deliberately generic and Bukkit-free so its invariants can be
 * tested on the plain JVM test runner.</p>
 *
 * @param <P> participant type
 * @param <S> pending snapshot type
 */
public final class PlayerSessionService<P extends SessionParticipant, S> {

    private final Map<UUID, P> sessions = new HashMap<>();
    private final Map<UUID, S> pendingSnapshots = new HashMap<>();

    /** Registers a new participant; returns false when the UUID is already present. */
    public boolean register(P participant) {
        Objects.requireNonNull(participant, "participant");
        UUID id = Objects.requireNonNull(participant.id(), "participant.id");
        return sessions.putIfAbsent(id, participant) == null;
    }

    public P get(UUID id) {
        return id == null ? null : sessions.get(id);
    }

    public P remove(UUID id) {
        return id == null ? null : sessions.remove(id);
    }

    /** Removes only when the current entry is the exact same instance as {@code expected}. */
    public boolean remove(UUID id, P expected) {
        if (id == null || expected == null) return false;
        P current = sessions.get(id);
        if (current != expected) return false;
        sessions.remove(id);
        return true;
    }

    /** Read-only view of current participants. */
    public Collection<P> all() {
        return Collections.unmodifiableCollection(sessions.values());
    }

    /** Read-only map view, for diagnostic callers that iterate values. */
    public Map<UUID, P> asMap() {
        return Collections.unmodifiableMap(sessions);
    }

    /** Snapshot copy for iteration that may remove entries. */
    public Collection<P> snapshot() {
        return new java.util.ArrayList<>(sessions.values());
    }

    public int size() {
        return sessions.size();
    }

    public void putPendingSnapshot(UUID id, S snapshot) {
        if (id != null && snapshot != null) pendingSnapshots.put(id, snapshot);
    }

    public S takePendingSnapshot(UUID id) {
        return id == null ? null : pendingSnapshots.remove(id);
    }

    public void clearPendingSnapshots() {
        pendingSnapshots.clear();
    }

    public int pendingSnapshotCount() {
        return pendingSnapshots.size();
    }

    /** Clears every session and pending snapshot on plugin disable. */
    public void clear() {
        sessions.clear();
        pendingSnapshots.clear();
    }

    /** Diagnostic helper: participants currently in a non-idle state. */
    public int countActive(java.util.function.Function<P, SessionState> stateOf) {
        int count = 0;
        for (P participant : sessions.values()) {
            if (stateOf.apply(participant).isActive()) count++;
        }
        return count;
    }
}
