package io.github.pako25.towerWars.domain.mob;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/** Pure, instance-owned registry of {@link MobDefinition}s keyed by stable id. */
public final class MobRegistry {

    private final Map<String, MobDefinition> definitions = new LinkedHashMap<>();

    /** Registers a definition; returns false when its id is already taken. */
    public boolean register(MobDefinition definition) {
        if (definition == null) throw new IllegalArgumentException("definition must not be null");
        return definitions.putIfAbsent(definition.id(), definition) == null;
    }

    public MobDefinition get(String id) {
        return id == null ? null : definitions.get(id);
    }

    public boolean contains(String id) {
        return id != null && definitions.containsKey(id);
    }

    public Collection<MobDefinition> all() {
        return Collections.unmodifiableCollection(definitions.values());
    }

    public int size() {
        return definitions.size();
    }
}
