package io.github.pako25.towerWars.domain.mapevent;

import io.github.pako25.towerWars.GameManagment.MapEventRules;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Pure-JVM tests for per-match multi-event scheduling and phase ordering. */
class MatchEventSchedulerTest {

    private static final Random RANDOM = new Random(7);
    private static final Object MATCH = new Object();

    private static MapEventType type(String id, Map<String, Object> spec, List<String> log) {
        return new MapEventType(id, spec,
                (context, config) -> Map.of("id", id),
                (context, event) -> log.add("warn:" + event.typeId()),
                (context, event) -> log.add("impact:" + event.typeId()));
    }

    private static ScheduledEvent event(String typeId, int warningTick, int impactTick) {
        return new ScheduledEvent(typeId, warningTick, impactTick, Map.of("id", typeId));
    }

    /** Ticks the scheduler and runs the registered hooks for each emitted signal. */
    private static List<EventSignal> tickAndDispatch(MatchEventScheduler scheduler, int tick, List<String> log) {
        return dispatch(scheduler, scheduler.tick(tick), tick, log);
    }

    private static List<EventSignal> tickAndDispatch(MatchEventScheduler scheduler, int tick,
                                                     boolean autoEnabled, List<String> log) {
        return dispatch(scheduler, scheduler.tick(tick, autoEnabled, MATCH, t -> t.configSpec(), RANDOM),
                tick, log);
    }

    private static List<EventSignal> dispatch(MatchEventScheduler scheduler, List<EventSignal> signals,
                                              int tick, List<String> log) {
        for (EventSignal signal : signals) {
            scheduler.dispatch(signal, new MapEventContext(MATCH, tick, Map.of(), RANDOM));
        }
        return signals;
    }

    @Test
    void twoEventTypesCanBePendingAtTheSameTime() {
        List<String> log = new ArrayList<>();
        MapEventRegistry registry = new MapEventRegistry();
        registry.register(type("fall", Map.of("warning_seconds", 3), log));
        registry.register(type("bless", Map.of("warning_seconds", 5), log));
        MatchEventScheduler scheduler = new MatchEventScheduler(registry);

        assertTrue(scheduler.schedule(event("fall", 10, 22)));
        assertFalse(scheduler.schedule(event("fall", 11, 23)), "at most one pending per type");
        assertTrue(scheduler.schedule(event("bless", 12, 32)));
        assertTrue(scheduler.isPending("FALL"));
        assertTrue(scheduler.isPending("bless"));
        assertEquals(2, scheduler.pendingCount());
        assertEquals(List.of("fall", "bless"), scheduler.pendingEvents().stream()
                .map(ScheduledEvent::typeId).toList());

        List<EventSignal> at10 = tickAndDispatch(scheduler, 10, log);
        assertEquals(List.of("warn:fall"), log);
        assertEquals(List.of(EventSignal.Phase.WARNING), at10.stream().map(EventSignal::phase).toList());

        List<EventSignal> at12 = tickAndDispatch(scheduler, 12, log);
        assertEquals(List.of("warn:fall", "warn:bless"), log);
        assertEquals(List.of(EventSignal.Phase.WARNING), at12.stream().map(EventSignal::phase).toList());

        List<EventSignal> at22 = tickAndDispatch(scheduler, 22, log);
        assertEquals(1, at22.size());
        assertEquals("fall", at22.get(0).event().typeId());
        assertEquals(EventSignal.Phase.IMPACT, at22.get(0).phase());
        assertFalse(scheduler.isPending("fall"));
        assertTrue(scheduler.isPending("bless"));
        assertEquals(1, scheduler.pendingCount());

        List<EventSignal> at32 = tickAndDispatch(scheduler, 32, log);
        assertEquals(1, at32.size());
        assertEquals("bless", at32.get(0).event().typeId());
        assertEquals(EventSignal.Phase.IMPACT, at32.get(0).phase());
        assertEquals(0, scheduler.pendingCount());
        assertEquals(List.of("warn:fall", "warn:bless", "impact:fall", "impact:bless"), log);
    }

    @Test
    void closeClearsAllPendingEventsAndTimers() {
        List<String> log = new ArrayList<>();
        MapEventRegistry registry = new MapEventRegistry();
        registry.register(type("fall", Map.of("warning_seconds", 3), log));
        registry.register(type("bless", Map.of("warning_seconds", 3), log));
        MatchEventScheduler scheduler = new MatchEventScheduler(registry);
        scheduler.schedule(event("fall", 1, 10));
        scheduler.schedule(event("bless", 1, 10));

        scheduler.close();
        assertEquals(0, scheduler.pendingCount());
        assertTrue(scheduler.pendingEvents().isEmpty());
        assertFalse(scheduler.isPending("fall"));
        assertFalse(scheduler.isPending("bless"));
        assertTrue(tickAndDispatch(scheduler, 100, log).isEmpty());
        assertTrue(log.isEmpty());

        // The scheduler remains usable after close (e.g. a restarted match).
        assertTrue(scheduler.schedule(event("fall", 101, 110)));
        assertEquals(1, tickAndDispatch(scheduler, 101, log).size());
        assertEquals(1, tickAndDispatch(scheduler, 110, log).size());
        assertEquals(List.of("warn:fall", "impact:fall"), log);
    }

    @Test
    void tickEmitsWarningBeforeImpactAndNeverRepeatsWarning() {
        List<String> log = new ArrayList<>();
        MapEventRegistry registry = new MapEventRegistry();
        registry.register(type("fall", Map.of("warning_seconds", 3), log));
        MatchEventScheduler scheduler = new MatchEventScheduler(registry);
        scheduler.schedule(event("fall", 10, 20));

        assertTrue(tickAndDispatch(scheduler, 9, log).isEmpty());
        assertEquals(List.of(EventSignal.Phase.WARNING),
                tickAndDispatch(scheduler, 10, log).stream().map(EventSignal::phase).toList());
        assertTrue(tickAndDispatch(scheduler, 15, log).isEmpty(), "warning must fire exactly once");
        assertEquals(List.of(EventSignal.Phase.IMPACT),
                tickAndDispatch(scheduler, 20, log).stream().map(EventSignal::phase).toList());
        assertTrue(tickAndDispatch(scheduler, 21, log).isEmpty());
        assertEquals(List.of("warn:fall", "impact:fall"), log);
    }

    @Test
    void warningAndImpactOnTheSameTickStillEmitWarningFirst() {
        List<String> log = new ArrayList<>();
        MapEventRegistry registry = new MapEventRegistry();
        registry.register(type("fall", Map.of("warning_seconds", 0), log));
        MatchEventScheduler scheduler = new MatchEventScheduler(registry);
        MapEventType type = registry.require("fall");
        ScheduledEvent created = MatchEventScheduler.createEvent(
                type, type.configSpec(), MATCH, 10, RANDOM);
        assertEquals(10, created.warningTick());
        assertEquals(10, created.impactTick());
        assertTrue(scheduler.schedule(created));

        assertEquals(List.of(EventSignal.Phase.WARNING, EventSignal.Phase.IMPACT),
                tickAndDispatch(scheduler, 10, log).stream().map(EventSignal::phase).toList());
        assertEquals(List.of("warn:fall", "impact:fall"), log);
    }

    @Test
    void warningsAreDispatchedBeforeImpactsAcrossDifferentEvents() {
        List<String> log = new ArrayList<>();
        MapEventRegistry registry = new MapEventRegistry();
        registry.register(type("fall", Map.of(), log));
        registry.register(type("bless", Map.of(), log));
        MatchEventScheduler scheduler = new MatchEventScheduler(registry);
        scheduler.schedule(event("fall", 5, 10));
        scheduler.schedule(event("bless", 10, 20));

        assertEquals(List.of(EventSignal.Phase.WARNING),
                tickAndDispatch(scheduler, 5, log).stream().map(EventSignal::phase).toList());
        assertEquals(List.of(EventSignal.Phase.WARNING, EventSignal.Phase.IMPACT),
                tickAndDispatch(scheduler, 10, log).stream().map(EventSignal::phase).toList());
        assertEquals(List.of("warn:fall", "warn:bless", "impact:fall"), log);
    }

    @Test
    void autoSchedulingFollowsTheGameTickCounterAndCanBeDisabled() {
        List<String> log = new ArrayList<>();
        MapEventRegistry registry = new MapEventRegistry();
        registry.register(type("fall", Map.of(
                "first_delay_seconds", 2, "interval_seconds", 4, "warning_seconds", 1), log));
        MatchEventScheduler scheduler = new MatchEventScheduler(registry);

        // firstEventTick(2) == 8 game ticks
        assertEquals(8, MapEventRules.firstEventTick(2));
        assertTrue(tickAndDispatch(scheduler, 8, false, log).isEmpty());
        assertEquals(0, scheduler.pendingCount());

        List<EventSignal> at8 = tickAndDispatch(scheduler, 8, true, log);
        assertEquals(List.of(EventSignal.Phase.WARNING), at8.stream().map(EventSignal::phase).toList());
        assertEquals(1, scheduler.pendingCount());
        assertEquals(12, scheduler.pendingEvents().get(0).impactTick());

        // Impact at 12; next automatic event is interval (16 ticks) after impact = 28.
        assertEquals(List.of(EventSignal.Phase.IMPACT),
                tickAndDispatch(scheduler, 12, true, log).stream().map(EventSignal::phase).toList());
        assertEquals(0, scheduler.pendingCount());
        assertTrue(tickAndDispatch(scheduler, 27, true, log).isEmpty());
        assertEquals(1, tickAndDispatch(scheduler, 28, true, log).size());
        assertEquals(List.of("warn:fall", "impact:fall", "warn:fall"), log);
    }

    @Test
    void manualEventImpactResetsTheAutomaticInterval() {
        List<String> log = new ArrayList<>();
        MapEventRegistry registry = new MapEventRegistry();
        registry.register(type("fall", Map.of(
                "first_delay_seconds", 2, "interval_seconds", 4, "warning_seconds", 1), log));
        MatchEventScheduler scheduler = new MatchEventScheduler(registry);

        // Manual trigger at tick 4, warning immediately, impact at 8.
        assertTrue(scheduler.schedule(event("fall", 4, 8), 4));
        assertEquals(List.of(EventSignal.Phase.WARNING),
                tickAndDispatch(scheduler, 4, true, log).stream().map(EventSignal::phase).toList());
        assertEquals(List.of(EventSignal.Phase.IMPACT),
                tickAndDispatch(scheduler, 8, true, log).stream().map(EventSignal::phase).toList());
        // Automatic cadence restarts interval (16 ticks) after that impact = 24.
        assertTrue(tickAndDispatch(scheduler, 23, true, log).isEmpty());
        assertEquals(List.of(EventSignal.Phase.WARNING),
                tickAndDispatch(scheduler, 24, true, log).stream().map(EventSignal::phase).toList());
        assertEquals(List.of("warn:fall", "impact:fall", "warn:fall"), log);
    }

    @Test
    void selectorReturningNullSchedulesNothingAndRetriesOnNextInterval() {
        List<String> log = new ArrayList<>();
        MapEventRegistry registry = new MapEventRegistry();
        MapEventType empty = new MapEventType("fall", Map.of(
                "first_delay_seconds", 1, "interval_seconds", 2, "warning_seconds", 1),
                (ctx, config) -> null, (ctx, event) -> log.add("warn"), (ctx, event) -> log.add("impact"));
        registry.register(empty);
        MatchEventScheduler scheduler = new MatchEventScheduler(registry);

        assertTrue(tickAndDispatch(scheduler, 4, true, log).isEmpty());
        assertEquals(0, scheduler.pendingCount());
        assertTrue(log.isEmpty());
        assertTrue(tickAndDispatch(scheduler, 20, true, log).isEmpty());
    }
}
