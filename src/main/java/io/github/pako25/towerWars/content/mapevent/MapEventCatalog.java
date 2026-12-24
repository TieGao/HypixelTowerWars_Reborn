package io.github.pako25.towerWars.content.mapevent;

import io.github.pako25.towerWars.domain.mapevent.MapEventRegistry;
import io.github.pako25.towerWars.domain.mapevent.MapEventType;

import java.util.List;

/**
 * Registers the built-in map event types into an instance-owned registry.
 *
 * <p>Adding a new event type means registering one {@code MapEventType} here;
 * commands, automatic scheduling and per-match state are registry-driven.</p>
 */
public final class MapEventCatalog {

    /** Default type used when {@code /towerwars mapevent <arena>} omits the type. */
    public static final String DEFAULT_TYPE = FallMapEvent.ID;

    private MapEventCatalog() {
    }

    public static MapEventRegistry createRegistry() {
        MapEventRegistry registry = new MapEventRegistry();
        registerBuiltins(registry);
        return registry;
    }

    public static void registerBuiltins(MapEventRegistry registry) {
        if (registry == null) throw new IllegalArgumentException("registry must not be null");
        for (MapEventType type : builtins()) {
            registry.register(type);
        }
    }

    public static List<MapEventType> builtins() {
        return List.of(FallMapEvent.type());
    }

    public static List<String> builtinIds() {
        return List.of(FallMapEvent.ID);
    }
}
