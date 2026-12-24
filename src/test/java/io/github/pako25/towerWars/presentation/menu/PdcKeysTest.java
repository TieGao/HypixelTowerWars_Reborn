package io.github.pako25.towerWars.presentation.menu;

import io.github.pako25.towerWars.util.PdcKeys;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.*;

/** Pure-JVM tests for PDC key normalization and legacy alias mapping. */
class PdcKeysTest {

    @Test
    void normalizesLegacyCamelCaseKeys() {
        assertEquals("mob_type", PdcKeys.normalize("MobType"));
        assertEquals("tower_type", PdcKeys.normalize("TowerType"));
        assertEquals("skill_type", PdcKeys.normalize("SkillType"));
        assertEquals("tw_action", PdcKeys.normalize("TWAction"));
        assertEquals("tw_owner", PdcKeys.normalize("TWOwner"));
        assertEquals("level", PdcKeys.normalize("Level"));
        assertEquals("prestige", PdcKeys.normalize("Prestige"));
    }

    @Test
    void normalizesAlreadyCanonicalAndSeparatorVariants() {
        assertEquals("tw_action", PdcKeys.normalize("tw_action"));
        assertEquals("mob_type", PdcKeys.normalize("  Mob-Type  "));
        assertEquals("mob_type", PdcKeys.normalize("mob type"));
        assertEquals("mob_type", PdcKeys.normalize("MOB_TYPE"));
        assertEquals("mob_type", PdcKeys.normalize("mob__type"));
        assertEquals("", PdcKeys.normalize(null));
        assertEquals("", PdcKeys.normalize("   "));
    }

    @Test
    void canonicalKeyCatalogueIsLowercaseSnakeCase() {
        String[] keys = {
                PdcKeys.ACTION, PdcKeys.OWNER, PdcKeys.MENU, PdcKeys.PAGE,
                PdcKeys.ITEM_ID, PdcKeys.MOB_TYPE, PdcKeys.TOWER_TYPE,
                PdcKeys.LEVEL, PdcKeys.PRESTIGE, PdcKeys.PRESTIGE_TIER,
                PdcKeys.SKILL_TYPE, PdcKeys.EDITOR_OPTION, PdcKeys.EDITOR_VALUE
        };
        for (String key : keys) {
            assertEquals(key, key.toLowerCase(Locale.ROOT), key);
            assertEquals(key, PdcKeys.normalize(key), key);
        }
        assertEquals("tw_item", PdcKeys.ITEM_ID);
    }

    @Test
    void legacyKeyMatchesBukkitNamespacedKeyLowercasingOfCamelCase() {
        // Bukkit's NamespacedKey("MobType") yields "mobtype".
        assertEquals("mobtype", PdcKeys.legacyKey("MobType"));
        assertEquals("mobtype", PdcKeys.legacyKey("mob_type"));
        assertEquals("towertype", PdcKeys.legacyKey("TowerType"));
        assertEquals("skilltype", PdcKeys.legacyKey(PdcKeys.SKILL_TYPE));
        assertEquals("level", PdcKeys.legacyKey("Level"));
        assertEquals("twaction", PdcKeys.legacyKey("tw_action"));
        assertEquals("", PdcKeys.legacyKey(null));
    }

    @Test
    void readAliasesIncludeCanonicalThenLegacy() {
        assertEquals(List.of("mob_type", "mobtype"), PdcKeys.readAliases("MobType"));
        assertEquals(List.of("tower_type", "towertype"), PdcKeys.readAliases(PdcKeys.TOWER_TYPE));
        assertEquals(List.of("skill_type", "skilltype"), PdcKeys.readAliases(PdcKeys.SKILL_TYPE));
        assertEquals(List.of("level"), PdcKeys.readAliases("Level"));
        assertTrue(PdcKeys.readAliases(null).isEmpty());
    }

    @Test
    void resolveUsesCanonicalFirstThenLegacyAlias() {
        assertEquals("canon", PdcKeys.resolve("mob_type", key ->
                key.equals("mob_type") ? "canon" : key.equals("mobtype") ? "legacy" : null));
        assertEquals("legacy", PdcKeys.resolve("mob_type", key ->
                key.equals("mobtype") ? "legacy" : null));
        assertNull(PdcKeys.resolve("mob_type", key -> null));
        assertNull(PdcKeys.resolve("mob_type", null));
    }

    @Test
    void actionCatalogueIsCanonicalAndKnown() {
        assertTrue(PdcKeys.isKnownAction(PdcKeys.ACTION_PLACE_TOWER));
        assertTrue(PdcKeys.isKnownAction(PdcKeys.ACTION_SUMMON_MOB));
        assertTrue(PdcKeys.isKnownAction(PdcKeys.ACTION_SKILL_SELECT));
        assertTrue(PdcKeys.isKnownAction(PdcKeys.ACTION_PAGE_PREV));
        assertTrue(PdcKeys.isKnownAction(PdcKeys.ACTION_PAGE_NEXT));
        assertFalse(PdcKeys.isKnownAction("MobType"));
        assertFalse(PdcKeys.isKnownAction(null));
        assertEquals(19, PdcKeys.knownActions().size());
        for (String action : PdcKeys.knownActions()) {
            assertEquals(action, PdcKeys.normalize(action), action);
        }
    }
}
