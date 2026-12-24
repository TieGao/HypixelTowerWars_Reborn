package io.github.pako25.towerWars.domain.tower;

import io.github.pako25.towerWars.content.tower.BuiltinTowerBehaviors;
import io.github.pako25.towerWars.content.tower.TowerBehavior;
import io.github.pako25.towerWars.content.tower.TowerCatalog;
import io.github.pako25.towerWars.content.tower.TowerBehaviorId;
import io.github.pako25.towerWars.infrastructure.config.YamlIO;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.nio.file.Files;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** Pure-JVM tests for the tower definition/registry/growth-tier SPI. */
class TowerSpiTest {

    private static TowerDefinition tenthTower() {
        List<TowerTier> tiers = new ArrayList<>();
        int cost = 100;
        for (int level = 1; level <= 4; level++) {
            tiers.add(new TowerTier(level, 0, 8 + level * 2, 1.5 - level * 0.1, 12 + level, 0, cost));
            cost += 150;
        }
        tiers.add(new TowerTier(5, 1, 40, 0.8, 20, 2, 1200));
        tiers.add(new TowerTier(5, 2, 30, 1.0, 26, 3, 1100));
        return new TowerDefinition("frost_spire", 4, tiers, "ICE", "tower_attack_archer",
                List.of("attack", "slow"), "");
    }

    @Test
    void tenthTowerWithFourGrowthLevelsNeedsNoEngineSwitch() {
        TowerDefinition def = tenthTower();
        TowerRegistry registry = new TowerRegistry();
        assertTrue(registry.register(def));
        assertFalse(registry.register(def));
        assertSame(def, registry.get("frost_spire"));
        assertEquals(4, def.maxLevel());
        assertEquals(550, def.tier(4, 0).cost());
        assertEquals(100, TowerStatsRules.buyCost(def, 1, 0));
        assertTrue(TowerStatsRules.canUpgrade(def, 1, 0));
        assertTrue(TowerStatsRules.canUpgrade(def, 3, 0));
        assertFalse(TowerStatsRules.canUpgrade(def, 4, 0));
        assertEquals(150, TowerStatsRules.upgradeCost(def, 1));
        assertEquals(150, TowerStatsRules.upgradeCost(def, 3));
        assertFalse(TowerStatsRules.canPrestige(def, 3, 0));
        assertTrue(TowerStatsRules.canPrestige(def, 4, 0));
        assertEquals(List.of(1, 2), TowerStatsRules.prestigeBranches(def));
        assertEquals(650, TowerStatsRules.prestigeCost(def, 4, 1));
        assertEquals(550, TowerStatsRules.prestigeCost(def, 4, 2));
        assertEquals(550, TowerStatsRules.minPrestigeCost(def, 4));
        assertFalse(TowerStatsRules.canPrestige(def, 4, 1));
    }

    @Test
    void supportCatalogDerivesTwoLevelsAndSupportBehaviour() {
        Map<String, Object> flat = new LinkedHashMap<>();
        flat.put("HEALER.type", "support");
        flat.put("HEALER.shop_material", "EMERALD");
        flat.put("HEALER.levels.1.cost", 100);
        flat.put("HEALER.levels.1.reload", 2.0);
        flat.put("HEALER.levels.2.cost", 250);
        flat.put("HEALER.levels.2.reload", 1.5);
        flat.put("HEALER.levels.3.cost", 999); // ignored for support towers
        TowerRegistry registry = TowerCatalog.fromFlatConfig(flat);
        TowerDefinition healer = registry.get("HEALER");
        assertNotNull(healer);
        assertEquals(2, healer.maxLevel());
        assertTrue(healer.hasTag("support"));
        assertEquals(BuiltinTowerBehaviors.VILLAGER, healer.behaviorId());
        assertNotNull(healer.tier(1, 0));
        assertNotNull(healer.tier(2, 0));
        assertNull(healer.tier(3, 0));
        assertEquals(150, TowerStatsRules.upgradeCost(healer, 1));
        assertFalse(TowerStatsRules.canPrestige(healer, 2, 0));
    }

    @Test
    void builtinIdsAndBehaviourMappingAreStable() {
        assertEquals(8, TowerCatalog.builtinIds().size());
        assertEquals(BuiltinTowerBehaviors.TESLA, TowerBehaviorId.forTower("TESLA", false));
        assertEquals(BuiltinTowerBehaviors.VILLAGER, TowerBehaviorId.forTower("VILLAGER", false));
        assertEquals("", TowerBehaviorId.forTower("ARCHER", false));
        assertEquals(TowerBehavior.NONE, BuiltinTowerBehaviors.get("unknown"));
        assertNotSame(TowerBehavior.NONE, BuiltinTowerBehaviors.get(BuiltinTowerBehaviors.TESLA));
        assertNotSame(TowerBehavior.NONE, BuiltinTowerBehaviors.get(BuiltinTowerBehaviors.VILLAGER));
    }

    @Test
    void tierAndRegistryRejectInvalidInput() {
        assertThrows(IllegalArgumentException.class,
                () -> new TowerTier(1, 0, 10, -1.0, 5, 0, 100));
        assertThrows(IllegalArgumentException.class,
                () -> new TowerTier(1, 0, 10, Double.NaN, 5, 0, 100));
        assertThrows(IllegalArgumentException.class, () -> new TowerDefinition("", 3, List.of(), "", "", List.of(), ""));
        assertThrows(IllegalArgumentException.class, () -> new TowerDefinition("dup", 3,
                List.of(new TowerTier(1, 0, 1, 1, 1, 0, 1), new TowerTier(1, 0, 2, 1, 1, 0, 2)),
                "", "", List.of(), ""));
        assertThrows(IllegalArgumentException.class, () -> new TowerRegistry().register(null));
        assertNull(new TowerRegistry().get(null));
    }

    @Test
    void overchargeMathUsesPureDomainRules() {
        assertEquals(1.0, OverChargeRules.clampMultiplier(Double.NaN));
        assertEquals(2.0, OverChargeRules.clampMultiplier(2.0));
        assertEquals(20, OverChargeRules.damage(10, 2.0));
        assertEquals(0.5, OverChargeRules.reload(1.0, 2.0), 1e-9);
        assertEquals(1, OverChargeRules.damage(1, 0.5));
    }

    @Test
    void shippedTowerConfigBuildsAllEightDefinitionsWithoutStartupFailure() throws Exception {
        java.nio.file.Path file = io.github.pako25.towerWars.contract.ResourceTree.resource("towerConfig.yml");
        java.util.Map<String, Object> flat = YamlIO.parseFlat(Files.readString(file));
        TowerRegistry registry = TowerCatalog.fromFlatConfig(flat);
        for (String id : TowerCatalog.builtinIds()) {
            TowerDefinition definition = registry.get(id);
            assertNotNull(definition, "missing built-in definition: " + id);
            assertFalse(definition.tiers().isEmpty(), id);
            assertTrue(definition.hasTier(1, 0), id);
        }
        assertEquals(0.0, registry.get("VILLAGER").tier(1, 0).reload(), 1e-9,
                "support towers keep reload 0 from towerConfig.yml");
        assertEquals("", registry.get("VILLAGER").attackCue(),
                "support towers have no attack cue");
        assertEquals("tower_attack_archer", registry.get("ARCHER").attackCue());
        assertEquals(3, registry.get("ARCHER").maxLevel());
        assertEquals(2, registry.get("VILLAGER").maxLevel());
        assertTrue(TowerStatsRules.canPrestige(registry.get("ARCHER"), 3, 0));
    }
}
