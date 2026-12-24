package io.github.pako25.towerWars.content.tower;

import io.github.pako25.towerWars.Arena.Track;
import io.github.pako25.towerWars.Tower.Tower;
import io.github.pako25.towerWars.Tower.TowerSchemas.*;
import io.github.pako25.towerWars.Tower.TowerType;
import io.github.pako25.towerWars.domain.tower.TowerDefinition;
import io.github.pako25.towerWars.domain.tower.TowerRegistry;
import org.bukkit.Location;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Content-side registry of tower constructors and behaviours.
 *
 * <p>This is the only place in the codebase that names concrete tower classes;
 * engine classes call {@link #create(TowerType, Location, int, int, Track)} and
 * read {@link #definition(String)} / {@link #behavior(String)}. Adding a 10th
 * tower is a single {@link #register(TowerDefinition, Factory, TowerBehavior)}
 * call, with no changes to {@code Tower}, {@code Track} or {@code Skill}.</p>
 */
public final class TowerFactory {

    @FunctionalInterface
    public interface Factory {
        Tower construct(Location location, int level, int prestige, Track track);
    }

    private final TowerRegistry registry;
    private final Map<String, Factory> factories = new LinkedHashMap<>();
    private final Map<String, TowerBehavior> behaviors = new LinkedHashMap<>();

    public TowerFactory(TowerRegistry registry) {
        this.registry = registry;
    }

    public TowerRegistry registry() {
        return registry;
    }

    /** Registers a tower (definition + constructor + behaviour) by stable id. */
    public void register(TowerDefinition definition, Factory factory, TowerBehavior behavior) {
        if (definition == null || factory == null) {
            throw new IllegalArgumentException("definition and factory are required");
        }
        registry.register(definition);
        factories.put(definition.id(), factory);
        behaviors.put(definition.id(), behavior == null ? TowerBehavior.NONE : behavior);
    }

    /** Binds a factory/behaviour for a definition already present in the registry. */
    public void registerFactory(String id, Factory factory, TowerBehavior behavior) {
        if (id == null || !registry.contains(id)) {
            throw new IllegalArgumentException("No tower definition registered for id: " + id);
        }
        if (factory == null) throw new IllegalArgumentException("factory is required");
        factories.put(id, factory);
        behaviors.put(id, behavior == null ? TowerBehavior.NONE : behavior);
    }

    public TowerDefinition definition(String id) {
        return registry.get(id);
    }

    public TowerBehavior behavior(String id) {
        return behaviors.getOrDefault(id, TowerBehavior.NONE);
    }

    /** Registers the eight built-in towers (the only concrete-class bindings). */
    public void registerBuiltins() {
        bindBuiltin("ARCHER", ArcherTower::new, TowerBehavior.NONE);
        bindBuiltin("SLIME", SlimeTower::new, TowerBehavior.NONE);
        bindBuiltin("MAGMA", MagmaTower::new, TowerBehavior.NONE);
        bindBuiltin("WITCH", WitchTower::new, TowerBehavior.NONE);
        bindBuiltin("ENDERMAN", EndermanTower::new, TowerBehavior.NONE);
        bindBuiltin("VILLAGER", VillagerTower::new, BuiltinTowerBehaviors.get(BuiltinTowerBehaviors.VILLAGER));
        bindBuiltin("GUARDIAN", GuardianTower::new, TowerBehavior.NONE);
        bindBuiltin("TESLA", TeslaTower::new, BuiltinTowerBehaviors.get(BuiltinTowerBehaviors.TESLA));
    }

    /** Skips a built-in whose config section is absent instead of aborting startup. */
    private void bindBuiltin(String id, Factory factory, TowerBehavior behavior) {
        if (registry.contains(id)) registerFactory(id, factory, behavior);
    }

    /** Two-phase construction: construct, bind definition/behaviour, initialize; null on failure. */
    public Tower create(TowerType type, Location location, int level, int prestige, Track track) {
        if (type == null) return null;
        return create(type.name(), location, level, prestige, track);
    }

    public Tower create(String id, Location location, int level, int prestige, Track track) {
        if (id == null) return null;
        Factory factory = factories.get(id);
        if (factory == null) return null;
        TowerDefinition definition = registry.get(id);
        if (definition == null) return null;
        Tower tower = factory.construct(location, level, prestige, track);
        if (tower == null) return null;
        tower.bindDefinition(definition, behaviors.getOrDefault(id, TowerBehavior.NONE));
        try {
            tower.initialize();
            return tower;
        } catch (RuntimeException ex) {
            if (track != null && track.getPlugin() != null) {
                track.getPlugin().getLogger().warning("Tower '" + id + "' initialization failed at "
                        + location + ": " + ex);
            }
            try {
                tower.abortInitialization();
            } catch (RuntimeException cleanupFailure) {
                if (track != null && track.getPlugin() != null) {
                    track.getPlugin().getLogger().warning("Tower initialization cleanup failed: " + cleanupFailure);
                }
            }
            return null;
        }
    }

    public Map<String, Factory> factories() {
        return Collections.unmodifiableMap(factories);
    }
}
