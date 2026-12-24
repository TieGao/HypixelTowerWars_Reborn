package io.github.pako25.towerWars.domain.session;

import java.util.UUID;

/**
 * Immutable identity of the match/session that owns a player.
 *
 * @param matchId   unique id of the match or editor session, null when idle
 * @param laneId    owning lane/team id inside the match, null when not assigned
 * @param arenaName arena name used for queue/editor sessions, null when unknown
 */
public record SessionScope(UUID matchId, String laneId, String arenaName) {

    public static final SessionScope EMPTY = new SessionScope(null, null, null);

    public SessionScope {
        if (matchId == null && laneId != null) {
            throw new IllegalArgumentException("A laneId requires a matchId");
        }
    }

    public static SessionScope forQueue(String arenaName) {
        return new SessionScope(null, null, arenaName);
    }

    public static SessionScope forEditor(String arenaName) {
        return new SessionScope(null, null, arenaName);
    }

    public static SessionScope forMatch(UUID matchId, String laneId, String arenaName) {
        if (matchId == null) throw new IllegalArgumentException("matchId must not be null");
        return new SessionScope(matchId, laneId, arenaName);
    }

    public boolean matches(SessionScope other) {
        if (other == null) return false;
        if (matchId != null || other.matchId != null) {
            return matchId != null && matchId.equals(other.matchId);
        }
        return arenaName != null && arenaName.equals(other.arenaName);
    }
}
