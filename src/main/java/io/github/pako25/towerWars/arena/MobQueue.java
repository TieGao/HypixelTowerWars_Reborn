package io.github.pako25.towerWars.arena;

import io.github.pako25.towerWars.domain.ownership.PendingSpawn;
import io.github.pako25.towerWars.domain.ownership.PendingSpawnQueue;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Two-tick activation queue backed by {@link PendingSpawnQueue}.
 *
 * <p>Every queued monster is described by an immutable {@link PendingSpawn}
 * bound to its match/lane and due tick. The entity is already created (legacy
 * behaviour, preserving the exact activation timing verified on the live
 * server); the queue is now structured for a future spawn-on-due migration.</p>
 */
public class MobQueue {

    private final PendingSpawnQueue requests = new PendingSpawnQueue();
    private final Map<String, TWMob> waiting = new LinkedHashMap<>();
    private int tick = 0;

    public void add(TWMob mob) {
        if (mob == null) return;
        Track track = mob.getTrack();
        UUID matchId = track != null && track.getGame() != null
                ? track.getGame().getMatchId() : UUID.randomUUID();
        UUID laneId = track != null ? track.getUUID() : UUID.randomUUID();
        String requestId = UUID.randomUUID().toString();
        requests.add(new PendingSpawn(tick + 2, matchId, laneId, requestId, "mob"));
        waiting.put(requestId, mob);
    }

    public ArrayList<TWMob> tick() {
        tick++;
        ArrayList<TWMob> out = new ArrayList<>();
        for (PendingSpawn request : requests.drainDue(tick)) {
            TWMob mob = waiting.remove(request.requestId());
            if (mob != null) out.add(mob);
        }
        return out;
    }

    public int size() {
        return waiting.size();
    }

    /** Removes and returns every mob still waiting to be released. */
    public ArrayList<TWMob> clear() {
        ArrayList<TWMob> out = new ArrayList<>(waiting.values());
        waiting.clear();
        requests.clear();
        return out;
    }
}
