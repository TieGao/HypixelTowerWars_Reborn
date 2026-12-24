package io.github.pako25.towerWars.domain.mob;

import io.github.pako25.towerWars.contract.ResourceTree;
import io.github.pako25.towerWars.contract.YamlTestSupport;
import io.github.pako25.towerWars.domain.status.StatusCategories;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MobCatalogTest {

    private static Map<String, Object> flat(String id) {
        Map<String, Object> flat = new LinkedHashMap<>();
        flat.put(id + ".entity_type", "ZOMBIE");
        flat.put(id + ".health", 300);
        flat.put(id + ".speed", 3.0);
        return flat;
    }

    @Test
    void parsesRealMobConfigFlatDottedKeys() throws Exception {
        Map<String, Object> flat = YamlTestSupport.flatten(
                YamlTestSupport.loadMap(ResourceTree.resource("mobConfig.yml")));
        MobRegistry registry = MobCatalog.fromFlatConfig(flat);

        assertEquals(MobCatalog.discoveredIds(flat).size(), registry.size());
        assertTrue(registry.size() >= 29, "expected all bundled mobs, got " + registry.size());

        MobDefinition zombie = registry.get("ZOMBIE");
        assertEquals("ZOMBIE", zombie.entityType());
        assertEquals(300.0, zombie.baseHealth());
        assertEquals(3.0, zombie.baseSpeed());
        assertEquals("GOLD_ZOMBIE", zombie.evolutionTarget());
        assertFalse(zombie.customNavigator());
        assertTrue(zombie.hasTag("basic"));

        MobDefinition blackSpider = registry.get("BLACK_SPIDER");
        assertEquals("SPIDER", blackSpider.entityType());
        assertTrue(blackSpider.customNavigator());
        assertTrue(blackSpider.hasTag(MobTags.CUSTOM_NAVIGATOR));

        MobDefinition ghast = registry.get("GHAST");
        assertEquals(1200000.0, ghast.baseHealth());
        assertTrue(ghast.customNavigator());
        assertTrue(ghast.hasTag("basic"));

        assertEquals("SKELETON_HORSE", registry.get("DEATH_RIDER").entityType());
        assertEquals("ZOMBIE", registry.get("MINI_ZOMBIE").entityType());
    }

    @Test
    void unknownAbilityIdErrorIsReadable() {
        Map<String, Object> flat = flat("ZOMBIE");
        flat.put("ZOMBIE.abilities.0.type", "split");
        flat.put("ZOMBIE.abilities.1.type", "stun");
        flat.put("ZOMBIE.abilities.2.type", "explode");

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> MobCatalog.fromFlatConfig(flat));
        assertEquals("mob[ZOMBIE].abilities[2].type: unknown ability id 'explode'", ex.getMessage());
    }

    @Test
    void unknownTagAndImmunityErrorsAreReadable() {
        Map<String, Object> badTag = flat("ZOMBIE");
        badTag.put("ZOMBIE.tags.0", "DEBUFF");
        badTag.put("ZOMBIE.tags.1", "hover");
        assertEquals("mob[ZOMBIE].tags[1]: unknown tag 'hover'",
                assertThrows(IllegalArgumentException.class,
                        () -> MobCatalog.fromFlatConfig(badTag)).getMessage());

        Map<String, Object> badImmunity = flat("ZOMBIE");
        badImmunity.put("ZOMBIE.immunities", List.of("SLOW", "explode"));
        assertEquals("mob[ZOMBIE].immunities[1]: unknown immunity 'explode'",
                assertThrows(IllegalArgumentException.class,
                        () -> MobCatalog.fromFlatConfig(badImmunity)).getMessage());
    }

    @Test
    void unknownConfigKeyAndAbilityKeyErrorAreReadable() {
        Map<String, Object> badKey = flat("ZOMBIE");
        badKey.put("ZOMBIE.explode", true);
        assertEquals("mob[ZOMBIE].explode: unknown config key 'explode'",
                assertThrows(IllegalArgumentException.class,
                        () -> MobCatalog.fromFlatConfig(badKey)).getMessage());

        Map<String, Object> badAbilityKey = flat("ZOMBIE");
        badAbilityKey.put("ZOMBIE.abilities.0.type", "split");
        badAbilityKey.put("ZOMBIE.abilities.0.boom", 1);
        assertEquals("mob[ZOMBIE].abilities[0].boom: unknown ability key 'boom'",
                assertThrows(IllegalArgumentException.class,
                        () -> MobCatalog.fromFlatConfig(badAbilityKey)).getMessage());
    }

    @Test
    void parsesAbilitiesParamsImmunitiesTagsAndEquipment() {
        Map<String, Object> flat = flat("ZOMBIE");
        flat.put("ZOMBIE.lives", 2);
        flat.put("ZOMBIE.custom_navigator", true);
        flat.put("ZOMBIE.tags", "DEBUFF, boss");
        flat.put("ZOMBIE.immunities", "DEBUFF, CROWD_CONTROL");
        flat.put("ZOMBIE.abilities.0.type", "split");
        flat.put("ZOMBIE.abilities.0.params.count", 3);
        flat.put("ZOMBIE.abilities.1.type", "STUN");
        flat.put("ZOMBIE.abilities.1.params.range", 5);
        flat.put("ZOMBIE.abilities.1.params.duration", 2);
        flat.put("ZOMBIE.equipment.helmet", "DIAMOND_HELMET");

        MobDefinition zombie = MobCatalog.definitionFor("ZOMBIE", flat);

        assertEquals(2, zombie.lives());
        assertTrue(zombie.customNavigator());
        assertTrue(zombie.hasTag(StatusCategories.DEBUFF));
        assertTrue(zombie.hasTag(MobTags.BOSS));
        assertTrue(zombie.hasTag(MobTags.CUSTOM_NAVIGATOR));
        assertTrue(zombie.hasImmunity(StatusCategories.DEBUFF));
        assertTrue(zombie.hasImmunity(StatusCategories.CROWD_CONTROL));
        assertEquals(2, zombie.abilities().size());
        assertEquals(AbilityIds.SPLIT, zombie.abilities().get(0).typeId());
        assertEquals(3, zombie.abilities().get(0).param("count", 0));
        assertEquals(AbilityIds.STUN, zombie.abilities().get(1).typeId());
        assertEquals(5, zombie.abilities().get(1).param("range", 0));
        assertEquals("DIAMOND_HELMET", zombie.equipment().get("helmet"));
    }

    @Test
    void mobRegistryIsInstanceOwned() {
        MobRegistry first = new MobRegistry();
        MobRegistry second = new MobRegistry();
        MobDefinition zombie = MobCatalog.definitionFor("ZOMBIE", flat("ZOMBIE"));

        assertTrue(first.register(zombie));
        assertFalse(first.register(zombie));
        assertFalse(second.contains("ZOMBIE"));
        assertEquals(0, second.size());
        assertEquals(1, first.size());
        assertEquals(zombie, first.get("ZOMBIE"));
    }

    @Test
    void builtinDefaultsMatchLegacyAbilitiesAndImmunities() {
        assertTrue(MobCatalog.builtinAbilities("ZOMBIE").stream()
                .anyMatch(spec -> spec.typeId().equals(AbilityIds.SPLIT)));
        assertTrue(MobCatalog.builtinAbilities("PRIEST").stream()
                .anyMatch(spec -> spec.typeId().equals(AbilityIds.HEAL)));
        assertTrue(MobCatalog.builtinAbilities("GHAST").stream()
                .anyMatch(spec -> spec.typeId().equals(AbilityIds.DAMAGE_ABSORBER)));
        assertTrue(MobCatalog.builtinImmunities("DEATH_RIDER").containsAll(
                List.of(StatusCategories.SLOW, StatusCategories.FATIGUE, StatusCategories.TELEPORT)));
        assertTrue(MobCatalog.builtinTags("GHAST").contains(StatusCategories.GHAST_SHIELD));
        assertTrue(MobCatalog.builtinCustomNavigator("SQUID"));

        MobDefinition merged = MobCatalog.withBuiltinDefaults(
                MobCatalog.definitionFor("ZOMBIE", flat("ZOMBIE")));
        assertTrue(merged.hasAbility(AbilityIds.SPLIT));
    }
}
