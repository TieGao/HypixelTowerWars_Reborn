package io.github.pako25.towerWars.api;

import io.github.pako25.towerWars.api.event.TowerWarsGameEndEvent;
import io.github.pako25.towerWars.api.event.TowerWarsGameStartEvent;
import io.github.pako25.towerWars.api.event.TowerWarsLaneEliminatedEvent;
import io.github.pako25.towerWars.api.event.TowerWarsMobSummonEvent;
import io.github.pako25.towerWars.api.event.TowerWarsPartyCreateEvent;
import io.github.pako25.towerWars.api.event.TowerWarsPartyDisbandEvent;
import io.github.pako25.towerWars.api.event.TowerWarsPlayerJoinQueueEvent;
import io.github.pako25.towerWars.api.event.TowerWarsReconnectExpireEvent;
import io.github.pako25.towerWars.api.event.TowerWarsReconnectRestoreEvent;
import io.github.pako25.towerWars.api.event.TowerWarsReconnectStartEvent;
import io.github.pako25.towerWars.api.event.TowerWarsSkillCastEvent;
import io.github.pako25.towerWars.api.event.TowerWarsSkillSelectEvent;
import io.github.pako25.towerWars.api.event.TowerWarsTowerPlaceEvent;
import io.github.pako25.towerWars.api.event.TowerWarsTowerSellEvent;
import io.github.pako25.towerWars.api.event.TowerWarsTowerUpgradeEvent;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.lang.reflect.WildcardType;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * API surface guard: external plugins must be able to depend on the
 * {@code api} packages alone, without touching internal managers or live state.
 */
class ApiContractTest {

    private static final String API_PREFIX = "io.github.pako25.towerWars.api.";

    private static final List<Class<?>> SNAPSHOTS = List.of(
            MatchSnapshot.class, LaneSnapshot.class, TowerSnapshot.class, QueueSnapshot.class,
            ArenaSnapshot.class, PlayerSessionSnapshot.class, ReconnectSnapshot.class);

    private static final List<Class<?>> PUBLIC_ENUMS = List.of(
            GameMode.class, PlayerStatus.class, MatchEndReason.class,
            TowerUpgradeKind.class, PartyDisbandCause.class);

    private static final List<Class<? extends Event>> CANCELLABLE_EVENTS = List.of(
            TowerWarsPlayerJoinQueueEvent.class, TowerWarsTowerPlaceEvent.class,
            TowerWarsTowerUpgradeEvent.class, TowerWarsTowerSellEvent.class,
            TowerWarsMobSummonEvent.class, TowerWarsSkillSelectEvent.class,
            TowerWarsSkillCastEvent.class);

    private static final List<Class<? extends Event>> NOTIFICATION_EVENTS = List.of(
            TowerWarsGameStartEvent.class, TowerWarsGameEndEvent.class,
            TowerWarsLaneEliminatedEvent.class, TowerWarsPartyCreateEvent.class,
            TowerWarsPartyDisbandEvent.class, TowerWarsReconnectStartEvent.class,
            TowerWarsReconnectRestoreEvent.class, TowerWarsReconnectExpireEvent.class);

    private static boolean isPublicApiType(Type type) {
        if (type instanceof Class<?> clazz) {
            if (clazz.isPrimitive()) return true;
            if (clazz.isArray()) return isPublicApiType(clazz.getComponentType());
            String name = clazz.getName();
            return name.startsWith("java.") || name.startsWith(API_PREFIX);
        }
        if (type instanceof ParameterizedType parameterized) {
            if (!isPublicApiType(parameterized.getRawType())) return false;
            for (Type argument : parameterized.getActualTypeArguments()) {
                if (!isPublicApiType(argument)) return false;
            }
            return true;
        }
        if (type instanceof WildcardType wildcard) {
            for (Type bound : wildcard.getUpperBounds()) {
                if (!isPublicApiType(bound)) return false;
            }
            return true;
        }
        return false;
    }

    /** Events may additionally expose Bukkit's own {@code HandlerList} plumbing. */
    private static boolean isAllowedEventSignatureType(Type type) {
        if (type instanceof Class<?> clazz && clazz.getName().equals("org.bukkit.event.HandlerList")) {
            return true;
        }
        return isPublicApiType(type);
    }

    @Test
    void serviceInterfaceOnlyExposesPublicApiTypes() {
        assertTrue(TowerWarsService.class.isInterface());
        Map<String, Class<?>> expected = new LinkedHashMap<>();
        for (Method method : TowerWarsService.class.getDeclaredMethods()) {
            expected.put(method.getName(), method.getReturnType());
            assertTrue(isPublicApiType(method.getGenericReturnType()),
                    "return type leaks internals: " + method);
            for (Type parameter : method.getGenericParameterTypes()) {
                assertTrue(isPublicApiType(parameter), "parameter type leaks internals: " + method);
            }
        }
        for (String name : List.of("getMatches", "getMatch", "getMatchAtArena", "getQueues",
                "getQueueAtArena", "getQueueOf", "getArenas", "getArena", "getPlayerSessions",
                "getPlayerSession", "getLaneOf", "isOnline", "isQueued", "isPlaying",
                "getReconnects", "getReconnect", "canPlaceTower", "canCastSkill")) {
            assertTrue(expected.containsKey(name), "missing service method: " + name);
        }
        assertEquals(List.class, expected.get("getMatches"));
        assertEquals(Optional.class, expected.get("getMatch"));
        assertEquals(Optional.class, expected.get("getMatchAtArena"));
        assertEquals(List.class, expected.get("getQueues"));
        assertEquals(Optional.class, expected.get("getQueueAtArena"));
        assertEquals(Optional.class, expected.get("getQueueOf"));
        assertEquals(List.class, expected.get("getArenas"));
        assertEquals(Optional.class, expected.get("getArena"));
        assertEquals(Collection.class, expected.get("getPlayerSessions"));
        assertEquals(Optional.class, expected.get("getPlayerSession"));
        assertEquals(Optional.class, expected.get("getLaneOf"));
        assertEquals(boolean.class, expected.get("isOnline"));
        assertEquals(boolean.class, expected.get("isQueued"));
        assertEquals(boolean.class, expected.get("isPlaying"));
        assertEquals(List.class, expected.get("getReconnects"));
        assertEquals(Optional.class, expected.get("getReconnect"));
        assertEquals(boolean.class, expected.get("canPlaceTower"));
        assertEquals(boolean.class, expected.get("canCastSkill"));
    }

    @Test
    void snapshotRecordsAreFinalRecordsWithOnlyPublicApiComponents() {
        for (Class<?> snapshot : SNAPSHOTS) {
            assertTrue(snapshot.isRecord(), snapshot.getSimpleName() + " must be a record");
            assertTrue(Modifier.isPublic(snapshot.getModifiers()), snapshot.getSimpleName() + " must be public");
            assertTrue(Modifier.isFinal(snapshot.getModifiers()), snapshot.getSimpleName() + " must be final");
            assertEquals(API_PREFIX, snapshot.getPackageName() + ".");
            var components = snapshot.getRecordComponents();
            assertNotNull(components);
            assertTrue(components.length > 0, snapshot.getSimpleName() + " has no components");
            for (var component : components) {
                assertTrue(isPublicApiType(component.getGenericType()),
                        snapshot.getSimpleName() + "." + component.getName() + " leaks internals");
            }
            for (Method method : snapshot.getDeclaredMethods()) {
                if (method.isSynthetic()) continue;
                assertTrue(isPublicApiType(method.getGenericReturnType()),
                        snapshot.getSimpleName() + "." + method.getName() + " leaks internals");
            }
        }
    }

    @Test
    void publicEnumsAreStableApiTypes() {
        for (Class<?> type : PUBLIC_ENUMS) {
            assertTrue(type.isEnum(), type.getSimpleName() + " must be an enum");
            assertTrue(Modifier.isPublic(type.getModifiers()));
            assertEquals(API_PREFIX, type.getPackageName() + ".");
        }
    }

    @Test
    void eventsFollowTheDocumentedCancellablePolicy() throws Exception {
        for (Class<? extends Event> eventType : CANCELLABLE_EVENTS) {
            assertEventShape(eventType);
            assertTrue(Cancellable.class.isAssignableFrom(eventType),
                    eventType.getSimpleName() + " must be cancellable");
        }
        for (Class<? extends Event> eventType : NOTIFICATION_EVENTS) {
            assertEventShape(eventType);
            assertFalse(Cancellable.class.isAssignableFrom(eventType),
                    eventType.getSimpleName() + " must stay a notification event");
        }
        assertEquals(15, CANCELLABLE_EVENTS.size() + NOTIFICATION_EVENTS.size());
    }

    private static void assertEventShape(Class<? extends Event> eventType) throws Exception {
        assertTrue(Modifier.isPublic(eventType.getModifiers()), eventType.getSimpleName() + " must be public");
        assertTrue(Modifier.isFinal(eventType.getModifiers()), eventType.getSimpleName() + " must be final");
        assertEquals("io.github.pako25.towerWars.api.event", eventType.getPackageName());
        assertEquals(Event.class, eventType.getSuperclass(), eventType.getSimpleName() + " must extend Event");

        Method getHandlers = eventType.getMethod("getHandlers");
        assertEquals(HandlerList.class, getHandlers.getReturnType());
        Method getHandlerList = eventType.getMethod("getHandlerList");
        assertTrue(Modifier.isStatic(getHandlerList.getModifiers()));
        assertEquals(HandlerList.class, getHandlerList.getReturnType());
        Event sample = sampleEvent(eventType);
        assertSame(getHandlerList.invoke(null), getHandlers.invoke(sample),
                eventType.getSimpleName() + " getHandlers() must return its static handler list");

        boolean hasPublicConstructor = false;
        for (Constructor<?> constructor : eventType.getConstructors()) {
            hasPublicConstructor = true;
            for (Type parameter : constructor.getGenericParameterTypes()) {
                assertTrue(isPublicApiType(parameter),
                        eventType.getSimpleName() + " constructor leaks internals: " + parameter);
            }
        }
        assertTrue(hasPublicConstructor, eventType.getSimpleName() + " needs a public constructor");
        for (Method method : eventType.getDeclaredMethods()) {
            if (method.isSynthetic()) continue;
            assertTrue(isAllowedEventSignatureType(method.getGenericReturnType()),
                    eventType.getSimpleName() + "." + method.getName() + " leaks internals");
            for (Type parameter : method.getGenericParameterTypes()) {
                assertTrue(isAllowedEventSignatureType(parameter),
                        eventType.getSimpleName() + "." + method.getName() + " leaks internals");
            }
        }
    }

    /** Builds a sample event through its public constructor; exercised further in ApiEventTest. */
    private static Event sampleEvent(Class<? extends Event> eventType) throws Exception {
        for (Constructor<?> constructor : eventType.getConstructors()) {
            Class<?>[] parameterTypes = constructor.getParameterTypes();
            Object[] args = new Object[parameterTypes.length];
            for (int i = 0; i < parameterTypes.length; i++) {
                args[i] = defaultValue(parameterTypes[i]);
            }
            return (Event) constructor.newInstance(args);
        }
        throw new AssertionError("no public constructor on " + eventType.getSimpleName());
    }

    private static Object defaultValue(Class<?> type) {
        if (type == int.class) return 0;
        if (type == long.class) return 0L;
        if (type == boolean.class) return false;
        if (type == String.class) return "x";
        if (type == UUID.class) return UUID.randomUUID();
        if (type == List.class) return List.of();
        if (type.isEnum()) return type.getEnumConstants()[0];
        throw new IllegalArgumentException("unsupported event parameter type: " + type);
    }
}
