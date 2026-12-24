package io.github.pako25.towerWars.domain.mapevent;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Instance-owned, pure-Java registry of map event types keyed by lowercase id.
 *
 * <p>Commands, automatic scheduling and manual triggering all resolve types
 * through this registry, so adding a new event needs no command or scheduler
 * changes.</p>
 */
public final class MapEventRegistry {

    private final Map<String, MapEventType> types = new LinkedHashMap<>();

    /** Registers a type; returns false when its id is already taken. */
    public boolean register(MapEventType type) {
        if (type == null) throw new IllegalArgumentException("type must not be null");
        return types.putIfAbsent(type.id(), type) == null;
    }

    /** Case-insensitive lookup, or null when unknown. */
    public MapEventType get(String id) {
        return id == null ? null : types.get(id.trim().toLowerCase(Locale.ROOT));
    }

    /** Lookup that fails loudly with the list of available ids when unknown. */
    public MapEventType require(String id) {
        MapEventType type = get(id);
        if (type == null) throw new UnknownMapEventException(id, ids());
        return type;
    }

    public boolean contains(String id) {
        return get(id) != null;
    }

    /** Registered types in registration order. */
    public Collection<MapEventType> all() {
        return Collections.unmodifiableCollection(new ArrayList<>(types.values()));
    }

    /** Registered ids in registration order, for command error messages and Tab completion. */
    public List<String> ids() {
        return List.copyOf(types.keySet());
    }

    public int size() {
        return types.size();
    }
}
