package io.github.pako25.towerWars.domain.skill;

import io.github.pako25.towerWars.Skill.SkillType;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/** Pure-JVM tests for {@link SkillDefinition} and the instance-owned {@link SkillRegistry}. */
class SkillRegistryTest {

    @Test
    void builtinsDeriveFiveDefinitionsFromSkillType() {
        SkillRegistry registry = SkillRegistry.builtins();
        assertEquals(5, registry.size());
        assertEquals(Set.of("fireball", "freeze", "nuke", "cosmic_anomaly", "overcharge"), registry.ids());

        for (SkillType type : SkillType.values()) {
            SkillDefinition def = registry.get(type.configKey());
            assertNotNull(def, type.name());
            assertEquals(type.configKey(), def.id());
            assertEquals(type.configKey(), def.configPrefix());
            assertEquals(type.configKey(), def.behaviorId());
            assertEquals(type.defaultCooldownSeconds(), def.defaultCooldownSeconds());
            assertEquals("skill." + type.configKey() + ".name", def.nameKey());
            assertEquals("skill." + type.configKey() + ".description", def.descriptionKey());
            assertTrue(registry.contains(type.configKey()));
            assertFalse(def.tags().isEmpty(), type.name());
        }
        assertEquals("FIRE_CHARGE", registry.get("fireball").iconMaterial());
        assertEquals("PACKED_ICE", registry.get("freeze").iconMaterial());
        assertEquals("TNT", registry.get("nuke").iconMaterial());
        assertEquals("ENDER_EYE", registry.get("cosmic_anomaly").iconMaterial());
        assertEquals("REDSTONE_TORCH", registry.get("overcharge").iconMaterial());
        assertTrue(registry.get("fireball").hasTag("projectile"));
        assertTrue(registry.get("overcharge").hasTag("buff"));
        assertEquals(60, registry.get("cosmic_anomaly").defaultCooldownSeconds());
        assertEquals(45, registry.get("overcharge").defaultCooldownSeconds());
    }

    @Test
    void registryIsInstanceOwnedAndRejectsDuplicateIds() {
        SkillRegistry first = new SkillRegistry();
        SkillRegistry second = SkillRegistry.builtins();
        assertTrue(first.all().isEmpty());
        assertEquals(5, second.size());

        SkillDefinition def = new SkillDefinition("meteor", "FIREBALL", 90, "meteor",
                List.of("damage", "area"), "meteor_impact");
        assertTrue(first.register(def));
        assertFalse(first.register(def));
        assertEquals(1, first.size());
        assertSame(def, first.get("meteor"));
        assertNull(second.get("meteor"), "registries must not share static state");
        assertNull(first.get(null));
        assertFalse(first.contains(null));
        assertEquals(List.of("meteor"), List.copyOf(first.all().stream().map(SkillDefinition::id).toList()));
    }

    @Test
    void definitionNormalisesDefaultsAndValidatesInput() {
        SkillDefinition def = new SkillDefinition("arcane_bolt", null, 30, " ", null, null);
        assertEquals("arcane_bolt", def.id());
        assertEquals("", def.iconMaterial());
        assertEquals(30, def.defaultCooldownSeconds());
        assertEquals("arcane_bolt", def.configPrefix());
        assertEquals("arcane_bolt.cooldown_seconds", def.configPath("cooldown_seconds"));
        assertTrue(def.tags().isEmpty());
        assertFalse(def.hasTag(null));
        assertEquals("", def.behaviorId());

        assertThrows(IllegalArgumentException.class,
                () -> new SkillDefinition("", "STONE", 10, "", List.of(), ""));
        assertThrows(IllegalArgumentException.class,
                () -> new SkillDefinition(null, "STONE", 10, "", List.of(), ""));
        assertThrows(IllegalArgumentException.class,
                () -> new SkillDefinition("bad", "STONE", -1, "", List.of(), ""));
        assertThrows(IllegalArgumentException.class, () -> new SkillRegistry().register(null));
        assertThrows(IllegalArgumentException.class, () -> SkillRegistry.fromSkillType(null));
    }

    @Test
    void suggestionsDeriveTabCompletionFromRegistryOrder() {
        SkillRegistry registry = SkillRegistry.builtins();
        assertEquals(List.of("fireball", "freeze", "nuke", "cosmic_anomaly", "overcharge"),
                registry.suggestions(null));
        assertEquals(List.of("fireball", "freeze"), registry.suggestions("F"));
        assertEquals(List.of("cosmic_anomaly"), registry.suggestions("cosmic-"));
        assertEquals(List.of(), registry.suggestions("unknown"));
    }
}
