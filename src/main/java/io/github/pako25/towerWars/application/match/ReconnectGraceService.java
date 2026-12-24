package io.github.pako25.towerWars.application.match;

import io.github.pako25.towerWars.domain.match.TeamOfflineRules;
import io.github.pako25.towerWars.domain.match.ReconnectRules;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.LongSupplier;

/**
 * Instance-owned coordinator for mid-match reconnect grace windows.
 *
 * <p>Uses a single monotonic server-tick clock and a single scheduler handle
 * per lane/team. Every member of a lane shares the earliest disconnect's
 * deadline (see {@link TeamOfflineRules}), so staggered disconnects cannot
 * extend the lane's grace nearly twice as long as configured.</p>
 *
 * <p>Bukkit-free by design: the clock and scheduler are injected as ports, so
 * the entire grace lifecycle can be tested on the plain JVM runner.</p>
 */
public final class ReconnectGraceService {

    /** Cancellable scheduled task handle. */
    public interface Handle {
        void cancel();
    }

    /** One-shot scheduler port using server ticks. */
    @FunctionalInterface
    public interface Scheduler {
        Handle schedule(long delayTicks, Runnable task);
    }

    /** Identity of a shared reconnect lane/team inside one match. */
    public record LaneKey(UUID matchId, UUID laneId) {
        public LaneKey {
            if (matchId == null || laneId == null) {
                throw new IllegalArgumentException("matchId and laneId must not be null");
            }
        }
    }

    private record GraceEntry(UUID playerId, LaneKey lane, long expiresAtTick, Handle laneHandle) {
    }

    private final LongSupplier tickClock;
    private final Scheduler scheduler;
    private final Map<UUID, GraceEntry> entries = new HashMap<>();
    private final Map<UUID, Runnable> expiryCallbacks = new HashMap<>();
    private final Map<LaneKey, Long> laneExpiry = new HashMap<>();
    private final Map<LaneKey, Handle> laneTasks = new HashMap<>();

    public ReconnectGraceService(LongSupplier tickClock, Scheduler scheduler) {
        this.tickClock = tickClock;
        this.scheduler = scheduler;
    }

    /**
     * Starts (or keeps) a grace window for {@code playerId} on {@code lane}.
     *
     * @param configuredSeconds grace length from settings; <= 0 disables grace
     * @param onExpired         idempotent per-player teardown invoked once when
     *                          the shared lane deadline is reached
     * @return false when grace is disabled or scheduling failed
     */
    public boolean begin(UUID playerId, LaneKey lane, int configuredSeconds, Runnable onExpired) {
        if (playerId == null || lane == null || !ReconnectRules.isEnabled(configuredSeconds)) {
            return false;
        }
        if (entries.containsKey(playerId)) return true;
        if (expiryCallbacks.containsKey(playerId)) return true;

        long now = tickClock.getAsLong();
        long graceTicks = ReconnectRules.graceTicks(configuredSeconds);
        Long existing = laneExpiry.get(lane);
        long expiry = existing != null && existing > now
                ? existing
                : TeamOfflineRules.sharedExpiryTick(now, graceTicks);
        laneExpiry.put(lane, expiry);

        Handle handle = laneTasks.get(lane);
        if (handle == null) {
            try {
                handle = scheduler.schedule(Math.max(0L, expiry - now), () -> expireLane(lane));
            } catch (RuntimeException ex) {
                laneExpiry.remove(lane);
                return false;
            }
            laneTasks.put(lane, handle);
        }
        entries.put(playerId, new GraceEntry(playerId, lane, expiry, handle));
        if (onExpired != null) expiryCallbacks.put(playerId, onExpired);
        return true;
    }

    /** Removes one participant's grace record; cancels lane task when nobody remains. */
    public boolean restore(UUID playerId) {
        GraceEntry removed = entries.remove(playerId);
        expiryCallbacks.remove(playerId);
        if (removed == null) return false;
        cancelLaneIfEmpty(removed.lane());
        return true;
    }

    /** Expires every offline member of {@code lane} at the shared deadline, once. */
    public void expireLane(LaneKey lane) {
        if (lane == null) return;
        Long expiry = laneExpiry.remove(lane);
        Handle handle = laneTasks.remove(lane);
        if (handle != null) {
            try {
                handle.cancel();
            } catch (RuntimeException ignored) {
                // Scheduler may already be disabled during shutdown.
            }
        }
        if (expiry == null) return;
        List<Runnable> callbacks = new ArrayList<>();
        entries.entrySet().removeIf(entry -> {
            if (!lane.equals(entry.getValue().lane())) return false;
            Runnable callback = expiryCallbacks.remove(entry.getKey());
            if (callback != null) callbacks.add(callback);
            return true;
        });
        expiryCallbacks.keySet().removeIf(id -> !entries.containsKey(id));
        for (Runnable callback : callbacks) {
            try {
                callback.run();
            } catch (RuntimeException ignored) {
                // One player's teardown failure must not skip the rest of the lane.
            }
        }
    }

    /** Server-tick fallback: expires any lane whose shared deadline has passed. */
    public void expireDue() {
        long now = tickClock.getAsLong();
        for (LaneKey lane : new ArrayList<>(laneExpiry.keySet())) {
            if (TeamOfflineRules.shouldExpireLane(now, laneExpiry.get(lane))) {
                expireLane(lane);
            }
        }
    }

    public boolean isReconnecting(UUID playerId) {
        return playerId != null && entries.containsKey(playerId);
    }

    public long expiresAtTick(UUID playerId) {
        GraceEntry entry = playerId == null ? null : entries.get(playerId);
        return entry == null ? 0L : entry.expiresAtTick();
    }

    public LaneKey laneOf(UUID playerId) {
        GraceEntry entry = playerId == null ? null : entries.get(playerId);
        return entry == null ? null : entry.lane();
    }

    /** Whole seconds left for this player's shared lane window. */
    public int remainingSeconds(UUID playerId) {
        GraceEntry entry = playerId == null ? null : entries.get(playerId);
        return entry == null ? 0 : ReconnectRules.remainingSeconds(tickClock.getAsLong(), entry.expiresAtTick());
    }

    public int activePlayerCount(LaneKey lane) {
        if (lane == null) return 0;
        int count = 0;
        for (GraceEntry entry : entries.values()) {
            if (lane.equals(entry.lane())) count++;
        }
        return count;
    }

    public int activePlayerCount() {
        return entries.size();
    }

    public int activeLaneCount() {
        return laneExpiry.size();
    }

    /** Cancels every lane task and drops all state on plugin disable. */
    public void clear() {
        for (Handle handle : laneTasks.values()) {
            try {
                handle.cancel();
            } catch (RuntimeException ignored) {
                // Best-effort during shutdown.
            }
        }
        laneTasks.clear();
        laneExpiry.clear();
        entries.clear();
        expiryCallbacks.clear();
    }

    private void cancelLaneIfEmpty(LaneKey lane) {
        for (GraceEntry entry : entries.values()) {
            if (lane.equals(entry.lane())) return;
        }
        Handle handle = laneTasks.remove(lane);
        if (handle != null) {
            try {
                handle.cancel();
            } catch (RuntimeException ignored) {
                // Scheduler may be stopped.
            }
        }
        laneExpiry.remove(lane);
    }
}
