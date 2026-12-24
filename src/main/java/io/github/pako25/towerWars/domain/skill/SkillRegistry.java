package io.github.pako25.towerWars.domain.skill;

import io.github.pako25.towerWars.Skill.SkillType;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Pure, instance-owned registry of skill definitions keyed by stable id.
 *
 * <p>No static singleton and no Bukkit types: each application owns its own
 * registry instance, so tests and extension content can register additional
 * skills (e.g. a sixth skill) without touching engine switches or enums.</p>
 */
public final class SkillRegistry {

    private final Map<String, SkillDefinition> definitions = new LinkedHashMap<>();

    /** Creates an empty registry; use {@link #builtins()} for the shipped five. */
    public SkillRegistry() {
    }

    /** Creates a new registry pre-populated with the five skills from {@link SkillType}. */
    public static SkillRegistry builtins() {
        SkillRegistry registry = new SkillRegistry();
        for (SkillType type : SkillType.values()) {
            registry.register(fromSkillType(type));
        }
        return registry;
    }

    /** Converts one of the five legacy {@link SkillType} entries to a definition. */
    public static SkillDefinition fromSkillType(SkillType type) {
        if (type == null) throw new IllegalArgumentException("skill type must not be null");
        String id = type.configKey();
        String icon = switch (type) {
            case FIREBALL -> "FIRE_CHARGE";
            case FREEZE -> "PACKED_ICE";
            case NUKE -> "TNT";
            case COSMIC_ANOMALY -> "ENDER_EYE";
            case OVERCHARGE -> "REDSTONE_TORCH";
        };
        List<String> tags = switch (type) {
            case FIREBALL -> List.of("projectile", "damage");
            case FREEZE -> List.of("debuff", "crowd_control");
            case NUKE -> List.of("damage", "area");
            case COSMIC_ANOMALY -> List.of("portal", "summon");
            case OVERCHARGE -> List.of("buff", "targeted");
        };
        return new SkillDefinition(id, icon, type.defaultCooldownSeconds(), id, tags, id);
    }

    /** Registers a definition; returns false when its id is already taken. */
    public boolean register(SkillDefinition definition) {
        if (definition == null) throw new IllegalArgumentException("definition must not be null");
        return definitions.putIfAbsent(definition.id(), definition) == null;
    }

    public SkillDefinition get(String id) {
        return id == null ? null : definitions.get(id);
    }

    public boolean contains(String id) {
        return id != null && definitions.containsKey(id);
    }

    /** All registered definitions in registration order. */
    public Collection<SkillDefinition> all() {
        return Collections.unmodifiableCollection(definitions.values());
    }

    /** Registered ids in registration order (drives menus, Tab completion and listings). */
    public Set<String> ids() {
        return Collections.unmodifiableSet(new LinkedHashSet<>(definitions.keySet()));
    }

    /**
     * Tab-completion candidates derived from the registry. A null or blank
     * prefix returns every registered id; otherwise ids starting with the
     * lowercased prefix are returned in registration order.
     */
    public List<String> suggestions(String prefix) {
        String normalized = prefix == null ? "" : prefix.trim().toLowerCase(Locale.ROOT).replace('-', '_');
        List<String> result = new ArrayList<>();
        for (String id : definitions.keySet()) {
            if (id.startsWith(normalized)) result.add(id);
        }
        return result;
    }

    public int size() {
        return definitions.size();
    }
}
