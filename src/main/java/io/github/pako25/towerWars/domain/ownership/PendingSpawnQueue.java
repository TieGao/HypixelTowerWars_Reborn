package io.github.pako25.towerWars.domain.ownership;

import java.util.ArrayList;
import java.util.List;

/** Pure due-tick queue for deferred spawn requests. */
public final class PendingSpawnQueue {

    private final List<PendingSpawn> pending = new ArrayList<>();

    public void add(PendingSpawn request) {
        if (request != null) pending.add(request);
    }

    /** Removes and returns every request whose due tick has been reached. */
    public List<PendingSpawn> drainDue(int nowTick) {
        List<PendingSpawn> due = new ArrayList<>();
        pending.removeIf(request -> {
            if (request.isDue(nowTick)) {
                due.add(request);
                return true;
            }
            return false;
        });
        return due;
    }

    /** Removes all pending requests, returning them for cleanup. */
    public List<PendingSpawn> clear() {
        List<PendingSpawn> snapshot = new ArrayList<>(pending);
        pending.clear();
        return snapshot;
    }

    public int size() {
        return pending.size();
    }
}
