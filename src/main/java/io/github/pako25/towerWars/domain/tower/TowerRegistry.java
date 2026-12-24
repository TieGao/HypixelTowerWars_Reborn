package io.github.pako25.towerWars.domain.tower;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/** Pure, instance-owned registry of tower definitions keyed by stable id. */
public final class TowerRegistry {

    private final Map<String, TowerDefinition> definitions = new LinkedHashMap<>();

    /** Registers a definition; returns false when its id is already taken. */
    public boolean register(TowerDefinition definition) {
        if (definition == null) throw new IllegalArgumentException("definition must not be null");
        return definitions.putIfAbsent(definition.id(), definition) == null;
    }

    public TowerDefinition get(String id) {
        return id == null ? null : definitions.get(id);
    }

    public boolean contains(String id) {
        return id != null && definitions.containsKey(id);
    }

    public Collection<TowerDefinition> all() {
        return Collections.unmodifiableCollection(definitions.values());
    }

    public int size() {
        return definitions.size();
    }
}
