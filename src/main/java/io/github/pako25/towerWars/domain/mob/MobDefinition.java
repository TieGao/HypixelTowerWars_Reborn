package io.github.pako25.towerWars.domain.mob;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

/**
 * Pure, immutable, EntityType-independent specification of one lane monster.
 *
 * <p>No Bukkit types are referenced: {@code entityType} and {@code equipment} are
 * plain strings/maps so definitions can be loaded, validated and tested without a
 * server. The Bukkit adapter resolves {@code entityType} via {@code EntityType.valueOf}
 * at spawn time.</p>
 */
public final class MobDefinition {

    private final String id;
    private final String entityType;
    private final double baseHealth;
    private final double baseSpeed;
    private final int lives;
    private final String evolutionTarget;
    private final boolean customNavigator;
    private final List<String> tags;
    private final List<String> immunities;
    private final List<AbilitySpec> abilities;
    private final Map<String, Object> equipment;

    public MobDefinition(String id, String entityType, double baseHealth, double baseSpeed, int lives,
                         String evolutionTarget, boolean customNavigator,
                         Collection<String> tags, Collection<String> immunities,
                         Collection<AbilitySpec> abilities, Map<String, Object> equipment) {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("mob id must not be blank");
        }
        if (entityType == null || entityType.isBlank()) {
            throw new IllegalArgumentException("mob[" + id + "].entity_type: missing required key 'entity_type'");
        }
        if (!Double.isFinite(baseHealth) || baseHealth < 0) {
            throw new IllegalArgumentException("mob[" + id + "].health: must be a finite non-negative number");
        }
        if (!Double.isFinite(baseSpeed) || baseSpeed < 0) {
            throw new IllegalArgumentException("mob[" + id + "].speed: must be a finite non-negative number");
        }
        if (lives < 0) {
            throw new IllegalArgumentException("mob[" + id + "].lives: must be non-negative");
        }
        this.id = id;
        this.entityType = entityType;
        this.baseHealth = baseHealth;
        this.baseSpeed = baseSpeed;
        this.lives = lives;
        this.evolutionTarget = evolutionTarget == null ? "" : evolutionTarget;
        this.customNavigator = customNavigator;
        this.tags = unmodifiableList(tags, "tags", id);
        this.immunities = unmodifiableList(immunities, "immunities", id);
        this.abilities = unmodifiableList(abilities, "abilities", id);
        this.equipment = equipment == null || equipment.isEmpty()
                ? Map.of()
                : Collections.unmodifiableMap(new LinkedHashMap<>(equipment));
    }

    public String id() {
        return id;
    }

    public String entityType() {
        return entityType;
    }

    public double baseHealth() {
        return baseHealth;
    }

    public double baseSpeed() {
        return baseSpeed;
    }

    public int lives() {
        return lives;
    }

    public String evolutionTarget() {
        return evolutionTarget;
    }

    public boolean customNavigator() {
        return customNavigator;
    }

    public List<String> tags() {
        return tags;
    }

    public List<String> immunities() {
        return immunities;
    }

    public List<AbilitySpec> abilities() {
        return abilities;
    }

    public Map<String, Object> equipment() {
        return equipment;
    }

    public boolean hasTag(String tag) {
        return tag != null && tags.contains(tag);
    }

    public boolean hasImmunity(String immunity) {
        return immunity != null && immunities.contains(immunity);
    }

    public boolean hasAbility(String abilityId) {
        String canonical = AbilityIds.canonical(abilityId);
        if (canonical == null) return false;
        for (AbilitySpec ability : abilities) {
            if (ability.typeId().equals(canonical)) return true;
        }
        return false;
    }

    private static <T> List<T> unmodifiableList(Collection<T> source, String name, String id) {
        if (source == null || source.isEmpty()) return List.of();
        LinkedHashSet<T> seen = new LinkedHashSet<>();
        for (T item : source) {
            if (item == null) {
                throw new IllegalArgumentException("mob[" + id + "]." + name + ": null entry");
            }
            seen.add(item);
        }
        return List.copyOf(seen);
    }
}
