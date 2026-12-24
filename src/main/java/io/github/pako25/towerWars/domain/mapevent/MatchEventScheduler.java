package io.github.pako25.towerWars.domain.mapevent;

import io.github.pako25.towerWars.GameManagment.MapEventRules;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.function.Function;

/**
 * Per-match scheduler of pending map events.
 *
 * <p>One instance belongs to one {@code Game} and is driven by that game's tick
 * counter (4 counter increments = 1 second). Multiple event types can be
 * pending at the same time (e.g. {@code fall} and {@code bless}); each type has
 * at most one pending occurrence. {@link #close()} drops every pending event and
 * automatic timer, and is called when the match ends.</p>
 *
 * <p>Pure Java: warning/impact side effects are supplied by the registered
 * {@link MapEventType} hooks, so the full scheduling lifecycle is testable
 * without Bukkit.</p>
 */
public final class MatchEventScheduler {

    /** Creates one occurrence of a type, or returns null when no target exists. */
    @FunctionalInterface
    public interface EventFactory {
        ScheduledEvent create(MapEventType type, Map<String, Object> config, int currentTick);
    }

    private final MapEventRegistry registry;
    private final Map<String, Pending> pending = new LinkedHashMap<>();
    private final Map<String, Integer> nextAutoTick = new HashMap<>();

    public MatchEventScheduler(MapEventRegistry registry) {
        this.registry = Objects.requireNonNull(registry, "registry must not be null");
    }

    public MapEventRegistry registry() {
        return registry;
    }

    /** Queues an event; returns false when an event of the same type is already pending. */
    public boolean schedule(ScheduledEvent event) {
        return schedule(event, 90);
    }

    /**
     * Queues an event with the automatic interval used to space the next
     * occurrence after this one impacts; returns false when an event of the
     * same type is already pending.
     */
    public boolean schedule(ScheduledEvent event, int intervalSeconds) {
        Objects.requireNonNull(event, "event must not be null");
        if (pending.containsKey(event.typeId())) return false;
        pending.put(event.typeId(), new Pending(event, Math.max(0, intervalSeconds)));
        return true;
    }

    public boolean isPending(String typeId) {
        return typeId != null && pending.containsKey(typeId.trim().toLowerCase(java.util.Locale.ROOT));
    }

    /** Snapshot of all currently pending events in scheduling order. */
    public List<ScheduledEvent> pendingEvents() {
        List<ScheduledEvent> snapshot = new ArrayList<>(pending.size());
        for (Pending entry : pending.values()) snapshot.add(entry.event);
        return List.copyOf(snapshot);
    }

    public int pendingCount() {
        return pending.size();
    }

    /**
     * Dispatches every due phase in a single tick: all warnings first, then all
     * impacts, each group in scheduling order. Impacted events are removed.
     */
    public List<EventSignal> dispatchDue(int currentTick) {
        List<EventSignal> signals = new ArrayList<>();
        for (Pending entry : pending.values()) {
            if (!entry.warned && entry.event.isWarningDue(currentTick)) {
                entry.warned = true;
                signals.add(new EventSignal(entry.event, EventSignal.Phase.WARNING));
            }
        }
        List<String> impacted = new ArrayList<>();
        for (Map.Entry<String, Pending> entry : pending.entrySet()) {
            if (entry.getValue().event.isImpactDue(currentTick)) {
                signals.add(new EventSignal(entry.getValue().event, EventSignal.Phase.IMPACT));
                nextAutoTick.put(entry.getKey(),
                        MapEventRules.nextEventTick(currentTick, entry.getValue().intervalSeconds));
                impacted.add(entry.getKey());
            }
        }
        for (String typeId : impacted) pending.remove(typeId);
        return List.copyOf(signals);
    }

    /** Runs the registered hook for one emitted signal (warnings and impacts). */
    public void dispatch(EventSignal signal, MapEventContext context) {
        MapEventType type = registry.get(signal.event().typeId());
        if (type == null) return;
        switch (signal.phase()) {
            case WARNING -> type.onWarning().warn(context, signal.event());
            case IMPACT -> type.onImpact().impact(context, signal.event());
        }
    }

    /** Dispatch-only tick driven by the game's tick counter. */
    public List<EventSignal> tick(int currentTick) {
        return dispatchDue(currentTick);
    }

    /**
     * Full tick: schedules due automatic events (when enabled), then dispatches
     * due warnings and impacts so a newly scheduled event warns on this tick.
     */
    public List<EventSignal> tick(int currentTick, boolean autoEnabled,
                                  EventFactory factory,
                                  Function<MapEventType, Map<String, Object>> configResolver) {
        if (autoEnabled) scheduleAutoTicks(currentTick, factory, configResolver);
        return dispatchDue(currentTick);
    }

    /**
     * Convenience overload that builds each occurrence through the type's
     * {@link TargetSelector} using {@link #createEvent}.
     */
    public List<EventSignal> tick(int currentTick, boolean autoEnabled,
                                  Object match, Function<MapEventType, Map<String, Object>> configResolver,
                                  Random random) {
        return tick(currentTick, autoEnabled,
                (type, config, tick) -> createEvent(type, config, match, tick, random),
                configResolver);
    }

    /**
     * Builds a scheduled occurrence of {@code type} from its target selector and
     * resolved config. Returns null when the match has no valid target.
     */
    public static ScheduledEvent createEvent(MapEventType type, Map<String, Object> config,
                                             Object match, int currentTick, Random random) {
        Objects.requireNonNull(type, "type must not be null");
        Map<String, Object> effectiveConfig = config == null ? type.configSpec() : config;
        MapEventContext context = new MapEventContext(match, currentTick, effectiveConfig, random);
        Map<String, Object> params = type.targetSelector().select(context, effectiveConfig);
        if (params == null) return null;
        int warningSeconds = Math.max(0, MapEventContext.intValue(effectiveConfig, "warning_seconds", 0));
        int impactTick = currentTick + MapEventRules.secondsToTicks(warningSeconds);
        return new ScheduledEvent(type.id(), currentTick, impactTick, params);
    }

    /** Clears all pending events and automatic timers (called on match end). */
    public void close() {
        pending.clear();
        nextAutoTick.clear();
    }

    private void scheduleAutoTicks(int currentTick, EventFactory factory,
                                   Function<MapEventType, Map<String, Object>> configResolver) {
        for (MapEventType type : registry.all()) {
            Map<String, Object> config = configResolver.apply(type);
            int due = nextAutoTick.computeIfAbsent(type.id(),
                    id -> MapEventRules.firstEventTick(MapEventContext.intValue(config, "first_delay_seconds", 45)));
            if (!MapEventRules.isDue(due, currentTick)) continue;
            // A manually triggered event must resolve before automatic scheduling resumes.
            if (isPending(type.id())) continue;
            int intervalSeconds = MapEventContext.intValue(config, "interval_seconds", 90);
            ScheduledEvent created = factory.create(type, config, currentTick);
            if (created == null) {
                nextAutoTick.put(type.id(), MapEventRules.nextEventTick(currentTick, intervalSeconds));
            } else {
                schedule(created, intervalSeconds);
            }
        }
    }

    private static final class Pending {
        final ScheduledEvent event;
        final int intervalSeconds;
        boolean warned;

        Pending(ScheduledEvent event, int intervalSeconds) {
            this.event = event;
            this.intervalSeconds = intervalSeconds;
        }
    }
}
