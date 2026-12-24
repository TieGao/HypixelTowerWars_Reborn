package io.github.pako25.towerWars.domain.ownership;

import java.util.UUID;

/**
 * Deferred entity spawn request bound to a match/lane and a due game tick.
 *
 * <p>Requests are only materialised when their due tick arrives, so a lane
 * closing before then never spawns orphan entities.</p>
 *
 * @param dueTick     game tick at which the request becomes due
 * @param matchId     owning match
 * @param laneId      owning lane
 * @param requestId   stable id of this request (e.g. monster/tower id)
 * @param requestKind request category, e.g. {@code mob}
 */
public record PendingSpawn(int dueTick, UUID matchId, UUID laneId,
                           String requestId, String requestKind) {

    public PendingSpawn {
        if (matchId == null || laneId == null || requestId == null || requestKind == null) {
            throw new IllegalArgumentException("PendingSpawn requires matchId, laneId, requestId, requestKind");
        }
    }

    public boolean isDue(int nowTick) {
        return nowTick >= dueTick;
    }
}
