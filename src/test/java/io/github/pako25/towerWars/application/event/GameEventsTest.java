package io.github.pako25.towerWars.application.event;

import io.github.pako25.towerWars.api.GameMode;
import io.github.pako25.towerWars.api.MatchEndReason;
import io.github.pako25.towerWars.api.TowerUpgradeKind;
import io.github.pako25.towerWars.api.event.TowerWarsGameEndEvent;
import io.github.pako25.towerWars.api.event.TowerWarsPlayerJoinQueueEvent;
import io.github.pako25.towerWars.api.event.TowerWarsSkillCastEvent;
import io.github.pako25.towerWars.api.event.TowerWarsTowerPlaceEvent;
import io.github.pako25.towerWars.api.event.TowerWarsTowerUpgradeEvent;
import org.bukkit.event.Event;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Pure-JVM cancellation semantics of the custom-event dispatch gate used by all
 * business hooks: events are fired before the state change and a cancelled
 * event must stop the guarded action entirely.
 */
class GameEventsTest {

    private static final UUID PLAYER = UUID.randomUUID();
    private static final UUID MATCH = UUID.randomUUID();
    private static final UUID LANE = UUID.randomUUID();

    @AfterEach
    void clearSink() {
        GameEvents.bind(null);
    }

    @Test
    void firingWithoutASinkIsANoOpAndAllowsCancellableActions() {
        assertFalse(GameEvents.isBound());
        boolean allowed = GameEvents.fireCancellable(new TowerWarsSkillCastEvent(
                PLAYER, MATCH, "arena1", LANE, "fireball", 20));
        assertTrue(allowed, "without a bound listener nothing can cancel the action");
        assertDoesNotThrow(() -> GameEvents.fire(new TowerWarsGameEndEvent(
                MATCH, "arena1", GameMode.SOLO, MatchEndReason.TIMEOUT, true, null, List.of(), 0)));
    }

    @Test
    void boundSinkReceivesNotificationEventsInOrder() {
        List<Event> seen = new ArrayList<>();
        GameEvents.bind(seen::add);
        assertTrue(GameEvents.isBound());

        TowerWarsGameEndEvent end = new TowerWarsGameEndEvent(
                MATCH, "arena1", GameMode.TEAM, MatchEndReason.LAST_LANE_STANDING, true, LANE, List.of(PLAYER), 2);
        GameEvents.fire(end);

        assertEquals(List.of(end), seen);
        assertTrue(seen.get(0) instanceof TowerWarsGameEndEvent);
    }

    @Test
    void uncancelledCancellableEventLetsTheGuardedActionRun() {
        AtomicInteger sideEffects = new AtomicInteger();
        List<Event> seen = new ArrayList<>();
        GameEvents.bind(event -> {
            seen.add(event);
            // A listener that inspects but does not cancel.
            assertFalse(((org.bukkit.event.Cancellable) event).isCancelled());
        });

        TowerWarsTowerPlaceEvent place = new TowerWarsTowerPlaceEvent(PLAYER, MATCH, "arena1", LANE,
                "ARCHER", 1, 0, 100, "world", 1, 64, 2, 0, 60);
        // Mirrors the production guard: fire first, mutate only when allowed.
        boolean allowed = GameEvents.fireCancellable(place);
        if (allowed) sideEffects.incrementAndGet();

        assertTrue(allowed);
        assertEquals(1, sideEffects.get());
        assertEquals(List.of(place), seen);
    }

    @Test
    void cancelledEventStopsTheGuardedActionBeforeAnyStateChange() {
        AtomicInteger goldCharged = new AtomicInteger();
        AtomicInteger towerPlaced = new AtomicInteger();
        GameEvents.bind(event -> {
            if (event instanceof TowerWarsTowerPlaceEvent place) {
                place.setCancelled(true);
            }
        });

        TowerWarsTowerPlaceEvent place = new TowerWarsTowerPlaceEvent(PLAYER, MATCH, "arena1", LANE,
                "ARCHER", 1, 0, 100, "world", 1, 64, 2, 0, 60);
        // Mirrors TWPlayer#placeTower: the event is fired before buyForCoin and
        // before Track#placeTower, so neither runs when cancelled.
        boolean allowed = GameEvents.fireCancellable(place);
        if (allowed) {
            goldCharged.addAndGet(place.getCost());
            towerPlaced.incrementAndGet();
        }

        assertFalse(allowed);
        assertTrue(place.isCancelled());
        assertEquals(0, goldCharged.get(), "cancelled placement must not charge gold");
        assertEquals(0, towerPlaced.get(), "cancelled placement must not create a tower");
    }

    @Test
    void cancellingOneOfSeveralEventsOnlyStopsItsOwnAction() {
        GameEvents.bind(event -> {
            if (event instanceof TowerWarsTowerUpgradeEvent upgrade
                    && upgrade.getKind() == TowerUpgradeKind.PRESTIGE) {
                upgrade.setCancelled(true);
            }
        });

        TowerWarsTowerUpgradeEvent level = new TowerWarsTowerUpgradeEvent(PLAYER, MATCH, "arena1", LANE,
                "ARCHER", TowerUpgradeKind.LEVEL, 1, 0, 2, 0, 80, "world", 1, 64, 2);
        TowerWarsTowerUpgradeEvent prestige = new TowerWarsTowerUpgradeEvent(PLAYER, MATCH, "arena1", LANE,
                "ARCHER", TowerUpgradeKind.PRESTIGE, 3, 0, 4, 1, 300, "world", 1, 64, 2);

        assertTrue(GameEvents.fireCancellable(level), "level upgrades stay allowed");
        assertFalse(GameEvents.fireCancellable(prestige), "prestige upgrade was cancelled");
        assertFalse(level.isCancelled());
        assertTrue(prestige.isCancelled());
    }

    @Test
    void joinQueueCancellationIsVisibleToTheCaller() {
        GameEvents.bind(event -> {
            if (event instanceof TowerWarsPlayerJoinQueueEvent join) join.setCancelled(true);
        });
        TowerWarsPlayerJoinQueueEvent join = new TowerWarsPlayerJoinQueueEvent(
                PLAYER, "arena1", GameMode.SOLO, 1, 0, 6);
        assertFalse(GameEvents.fireCancellable(join));
        assertTrue(join.isCancelled());
    }

    @Test
    void nonCancellableEventsAreRejectedByTheCancellableEntryPoint() {
        TowerWarsGameEndEvent end = new TowerWarsGameEndEvent(
                MATCH, "arena1", GameMode.SOLO, MatchEndReason.TIMEOUT, true, null, List.of(), 0);
        assertThrows(IllegalArgumentException.class, () -> GameEvents.fireCancellable(end));
        assertThrows(IllegalArgumentException.class, () -> GameEvents.fireCancellable(null));
    }

    @Test
    void bindingNullClearsTheSink() {
        AtomicInteger received = new AtomicInteger();
        GameEvents.bind(event -> received.incrementAndGet());
        GameEvents.fire(new TowerWarsGameEndEvent(
                MATCH, "arena1", GameMode.SOLO, MatchEndReason.TIMEOUT, true, null, List.of(), 0));
        assertEquals(1, received.get());

        GameEvents.bind(null);
        assertFalse(GameEvents.isBound());
        GameEvents.fire(new TowerWarsGameEndEvent(
                MATCH, "arena1", GameMode.SOLO, MatchEndReason.TIMEOUT, true, null, List.of(), 0));
        assertEquals(1, received.get(), "cleared sink must not receive further events");
    }
}
