package io.github.pako25.towerWars.skill;

import io.github.pako25.towerWars.Skill.SkillType;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class SkillTypeTest {

    @Test
    void hasTheFiveOriginalSkillsWithTheirCooldowns() {
        assertEquals(5, SkillType.values().length);
        assertEquals(60, SkillType.FIREBALL.defaultCooldownSeconds());
        assertEquals(60, SkillType.FREEZE.defaultCooldownSeconds());
        assertEquals(100, SkillType.NUKE.defaultCooldownSeconds());
        assertEquals(60, SkillType.COSMIC_ANOMALY.defaultCooldownSeconds());
        assertEquals(45, SkillType.OVERCHARGE.defaultCooldownSeconds());
    }

    @Test
    void configKeysMatchTheSkillsYamlSections() {
        assertEquals("fireball", SkillType.FIREBALL.configKey());
        assertEquals("freeze", SkillType.FREEZE.configKey());
        assertEquals("nuke", SkillType.NUKE.configKey());
        assertEquals("cosmic_anomaly", SkillType.COSMIC_ANOMALY.configKey());
        assertEquals("overcharge", SkillType.OVERCHARGE.configKey());
    }

    @Test
    void langKeysFollowTheSkillPrefix() {
        assertEquals("skill.fireball.name", SkillType.FIREBALL.nameKey());
        assertEquals("skill.cosmic_anomaly.description", SkillType.COSMIC_ANOMALY.descriptionKey());
        assertEquals("skill.overcharge.name", SkillType.OVERCHARGE.nameKey());
    }

    @Test
    void parsesEnumNamesConfigKeysAndHyphenatedForms() {
        assertEquals(SkillType.FIREBALL, SkillType.fromString("fireball"));
        assertEquals(SkillType.FIREBALL, SkillType.fromString("FIREBALL"));
        assertEquals(SkillType.COSMIC_ANOMALY, SkillType.fromString("cosmic_anomaly"));
        assertEquals(SkillType.COSMIC_ANOMALY, SkillType.fromString("COSMIC_ANOMALY"));
        assertEquals(SkillType.COSMIC_ANOMALY, SkillType.fromString("cosmic-anomaly"));
        assertEquals(SkillType.OVERCHARGE, SkillType.fromString("  OverCharge "));
    }

    @Test
    void rejectsUnknownOrMissingInput() {
        assertNull(SkillType.fromString(null));
        assertNull(SkillType.fromString(""));
        assertNull(SkillType.fromString("   "));
        assertNull(SkillType.fromString("meteor"));
    }
}
