package io.github.pako25.towerWars.application.match;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Bidirectional, instance-owned spectator registry.
 *
 * <p>Tracks which match a spectator belongs to and which spectators belong to
 * a match, so entering, leaving, quitting and game teardown all maintain the
 * same invariant: a spectator is registered in at most one match at a time, and
 * {@link #releaseAll(UUID)} returns every remaining spectator exactly once.
 * Participants must use identity equality (as {@code TWPlayer} does).</p>
 *
 * @param <T> spectator participant type
 */
public final class SpectatorService<T> {

    private final Map<UUID, LinkedHashSet<T>> byMatch = new LinkedHashMap<>();
    private final Map<T, UUID> matchBySpectator = new HashMap<>();

    /** Registers {@code spectator} for {@code matchId}; false if already in another match. */
    public boolean enter(UUID matchId, T spectator) {
        if (matchId == null || spectator == null) return false;
        UUID current = matchBySpectator.get(spectator);
        if (current != null) return current.equals(matchId);
        byMatch.computeIfAbsent(matchId, ignored -> new LinkedHashSet<>()).add(spectator);
        matchBySpectator.put(spectator, matchId);
        return true;
    }

    /** Removes a spectator on voluntary leave or disconnect; returns their match id. */
    public UUID leave(T spectator) {
        if (spectator == null) return null;
        UUID matchId = matchBySpectator.remove(spectator);
        if (matchId == null) return null;
        LinkedHashSet<T> spectators = byMatch.get(matchId);
        if (spectators != null) {
            spectators.remove(spectator);
            if (spectators.isEmpty()) byMatch.remove(matchId);
        }
        return matchId;
    }

    /** Releases every spectator of a finished match in registration order. */
    public List<T> releaseAll(UUID matchId) {
        if (matchId == null) return List.of();
        LinkedHashSet<T> spectators = byMatch.remove(matchId);
        if (spectators == null || spectators.isEmpty()) return List.of();
        List<T> released = new ArrayList<>(spectators);
        for (T spectator : released) {
            matchBySpectator.remove(spectator, matchId);
        }
        return released;
    }

    public List<T> spectatorsOf(UUID matchId) {
        LinkedHashSet<T> spectators = matchId == null ? null : byMatch.get(matchId);
        return spectators == null ? List.of() : Collections.unmodifiableList(new ArrayList<>(spectators));
    }

    public UUID matchOf(T spectator) {
        return spectator == null ? null : matchBySpectator.get(spectator);
    }

    public int size() {
        return matchBySpectator.size();
    }

    public int matchCount() {
        return byMatch.size();
    }

    public void clear() {
        byMatch.clear();
        matchBySpectator.clear();
    }
}
