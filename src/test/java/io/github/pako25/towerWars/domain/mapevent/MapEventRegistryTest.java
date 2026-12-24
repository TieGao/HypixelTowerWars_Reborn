package io.github.pako25.towerWars.domain.mapevent;

import io.github.pako25.towerWars.content.mapevent.MapEventCatalog;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Pure-JVM tests for the map event type registry and unknown-id errors. */
class MapEventRegistryTest {

    private static MapEventType dummyType(String id, Map<String, Object> spec) {
        return new MapEventType(id, spec, (ctx, config) -> Map.of(), (ctx, event) -> {
        }, (ctx, event) -> {
        });
    }

    @Test
    void catalogRegistersFallAndLookupIsCaseInsensitive() {
        MapEventRegistry registry = MapEventCatalog.createRegistry();
        assertEquals(1, registry.size());
        assertEquals(List.of("fall"), registry.ids());
        assertNotNull(registry.get("fall"));
        assertSame(registry.get("fall"), registry.get("FALL"));
        assertSame(registry.get("fall"), registry.require(" Fall "));
        assertTrue(registry.contains("fall"));
        assertEquals(45, registry.get("fall").intDefault("first_delay_seconds", -1));
        assertEquals(3.0, registry.get("fall").doubleDefault("radius", -1.0), 1e-9);
    }

    @Test
    void duplicateRegistrationIsRejectedButCustomTypesCanBeAdded() {
        MapEventRegistry registry = new MapEventRegistry();
        assertTrue(registry.register(dummyType("Bless", Map.of("heal", 4))));
        assertFalse(registry.register(dummyType("bless", Map.of("heal", 9))));
        assertEquals(List.of("bless"), registry.ids());
        assertEquals(4, registry.get("bless").intDefault("heal", -1));
    }

    @Test
    void unknownIdLookupReturnsNullAndRequireThrowsDescriptiveError() {
        MapEventRegistry registry = MapEventCatalog.createRegistry();
        assertEquals(null, registry.get("meteor"));
        assertEquals(null, registry.get(null));
        assertFalse(registry.contains("meteor"));

        UnknownMapEventException ex = assertThrows(UnknownMapEventException.class,
                () -> registry.require("meteor"));
        assertEquals("meteor", ex.typeId());
        assertEquals(List.of("fall"), ex.availableIds());
        assertTrue(ex.getMessage().contains("meteor"));
        assertTrue(ex.getMessage().contains("fall"));
    }

    @Test
    void typeValidatesIdCopiesSpecAndRequiresHooks() {
        Map<String, Object> spec = new HashMap<>();
        spec.put("warning_seconds", 3);
        MapEventType type = dummyType("  FALL  ", spec);
        assertEquals("fall", type.id());
        spec.put("warning_seconds", 99);
        assertEquals(3, type.intDefault("warning_seconds", -1));
        assertThrows(UnsupportedOperationException.class, () -> type.configSpec().put("x", 1));

        assertThrows(IllegalArgumentException.class, () -> dummyType(" ", Map.of()));
        assertThrows(NullPointerException.class, () -> new MapEventType("x", Map.of(),
                null, (ctx, event) -> {
                }, (ctx, event) -> {
                }));
    }
}
