package io.github.pako25.towerWars.skill;

import io.github.pako25.towerWars.Skill.SkillRules;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SkillRulesTest {

    // ------------------------------------------------------------------
    // Cooldowns (4 game ticks = 1 second)
    // ------------------------------------------------------------------

    @Test
    void cooldownIsReadyExactlyAtTheReadyTick() {
        assertTrue(SkillRules.isReady(240, 240));
        assertTrue(SkillRules.isReady(240, 241));
        assertFalse(SkillRules.isReady(240, 239));
    }

    @Test
    void cooldownOneTickBeforeReadyShowsOneSecondLeft() {
        assertFalse(SkillRules.isReady(241, 240));
        assertEquals(1, SkillRules.remainingSeconds(241, 240));
    }

    @Test
    void remainingSecondsRoundsUp() {
        assertEquals(1, SkillRules.remainingSeconds(4, 0));
        assertEquals(2, SkillRules.remainingSeconds(5, 0));
        assertEquals(15, SkillRules.remainingSeconds(60, 0));
        assertEquals(0, SkillRules.remainingSeconds(60, 60));
        assertEquals(0, SkillRules.remainingSeconds(60, 61));
    }

    @Test
    void readyTickUsesFourTicksPerSecond() {
        assertEquals(240, SkillRules.readyTick(0, 60));
        assertEquals(400, SkillRules.readyTick(0, 100));
        assertEquals(180, SkillRules.readyTick(0, 45));
        assertEquals(60, SkillRules.secondsToTicks(15));
        assertEquals(0, SkillRules.secondsToTicks(-5));
    }

    @Test
    void zeroCooldownIsReadyImmediately() {
        int ready = SkillRules.readyTick(17, 0);
        assertEquals(17, ready);
        assertTrue(SkillRules.isReady(ready, 17));
        assertEquals(0, SkillRules.remainingSeconds(ready, 17));
    }

    // ------------------------------------------------------------------
    // Nuke
    // ------------------------------------------------------------------

    @Test
    void nukeDealsHalfOfMaximumHealthByDefault() {
        assertEquals(500, SkillRules.nukeDamage(1000, 0.5));
        assertEquals(50, SkillRules.nukeDamage(100, 0.5));
    }

    @Test
    void nukeRoundsToNearestAndNeverDropsBelowOne() {
        assertEquals(2, SkillRules.nukeDamage(3, 0.5));
        assertEquals(1, SkillRules.nukeDamage(1, 0.5));
        assertEquals(0, SkillRules.nukeDamage(0, 0.5));
        assertEquals(0, SkillRules.nukeDamage(100, 0.0));
    }

    @Test
    void nukeFractionIsClampedToZeroThroughOne() {
        assertEquals(100, SkillRules.nukeDamage(100, 1.5));
        assertEquals(0, SkillRules.nukeDamage(100, -0.5));
        assertEquals(0, SkillRules.nukeDamage(100, Double.NaN));
    }

    @Test
    void nukeHitsGhastsWhenImmunityIsDisabled() {
        // 0.4+: Ghasts are no longer immune.
        assertEquals(500, SkillRules.nukeDamageForMob(1000, 0.5, false, 0.5, true, false));
    }

    @Test
    void nukeSkipsGhastsWhenImmunityIsEnabled() {
        assertEquals(0, SkillRules.nukeDamageForMob(1000, 0.5, false, 0.5, true, true));
    }

    @Test
    void nukeDeathRiderUsesItsOwnMaxHealthFraction() {
        // Archive: Death Rider takes 50% max health. This is a direct fraction,
        // not 0.5 * max_health_percent (which would be 25%).
        assertEquals(500, SkillRules.nukeDamageForMob(1000, 0.5, true, 0.5, false, false));
        assertEquals(250, SkillRules.nukeDamageForMob(1000, 0.5, true, 0.25, false, false));
    }

    @Test
    void nukeDeathRiderFractionIsClamped() {
        assertEquals(0, SkillRules.nukeDamageForMob(1000, 0.5, true, -1.0, false, false));
        assertEquals(1000, SkillRules.nukeDamageForMob(1000, 0.5, true, 2.0, false, false));
    }

    // ------------------------------------------------------------------
    // OverCharge
    // ------------------------------------------------------------------

    @Test
    void overchargeDoublesDamageAndHalvesReload() {
        assertEquals(40, SkillRules.overchargeDamage(20, 2.0));
        assertEquals(1.0, SkillRules.overchargeReload(2.0, 2.0), 1e-9);
        assertEquals(30, SkillRules.overchargeDamage(20, 1.5));
        assertEquals(2.0 / 1.5, SkillRules.overchargeReload(2.0, 1.5), 1e-9);
    }

    @Test
    void overchargeMultiplierBelowOneIsClampedToOne() {
        assertEquals(1.0, SkillRules.clampOverchargeMultiplier(0.5), 1e-9);
        assertEquals(1.0, SkillRules.clampOverchargeMultiplier(Double.NaN), 1e-9);
        assertEquals(20, SkillRules.overchargeDamage(20, 0.5));
        assertEquals(2.0, SkillRules.overchargeReload(2.0, 0.5), 1e-9);
        assertEquals(2.5, SkillRules.clampOverchargeMultiplier(2.5), 1e-9);
    }

    @Test
    void overchargeDurationUsesFourTicksPerSecond() {
        assertEquals(60, SkillRules.overchargeDurationTicks(15));
        assertEquals(0, SkillRules.overchargeDurationTicks(0));
    }

    // ------------------------------------------------------------------
    // Fireball
    // ------------------------------------------------------------------

    @Test
    void fireballRadiusIncludesTheBoundary() {
        assertTrue(SkillRules.isInRadius(4.0, 0.0, 0.0, 4.0));
        assertTrue(SkillRules.isInRadius(0.0, 0.0, 0.0, 4.0));
        assertTrue(SkillRules.isInRadius(2.0, 2.0, 2.0, 4.0)); // sqrt(12) < 4
    }

    @Test
    void fireballRadiusExcludesOutsidePoints() {
        assertFalse(SkillRules.isInRadius(4.01, 0.0, 0.0, 4.0));
        assertFalse(SkillRules.isInRadius(3.0, 3.0, 3.0, 4.0)); // sqrt(27) > 4
        assertFalse(SkillRules.isInRadius(0.0, 0.0, 0.0, -1.0));
    }

    // ------------------------------------------------------------------
    // Cosmic Anomaly
    // ------------------------------------------------------------------

    @Test
    void portalSizeThreeCoversExactlyThreeByThreeBlocks() {
        assertEquals(1.5, SkillRules.portalHalfExtent(3), 1e-9);
        assertTrue(SkillRules.isInsidePortal(1.5, 0.0, 1.5, 3));
        assertTrue(SkillRules.isInsidePortal(-1.5, 0.0, -1.5, 3));
        assertFalse(SkillRules.isInsidePortal(1.51, 0.0, 0.0, 3));
        assertFalse(SkillRules.isInsidePortal(0.0, 0.0, -1.51, 3));
    }

    @Test
    void evenPortalSizeRoundsDownToAnOddFootprint() {
        // 4 -> floor(4/2)=2 -> 5x5 blocks, half-extent 2.5.
        assertEquals(2.5, SkillRules.portalHalfExtent(4), 1e-9);
        assertEquals(0.5, SkillRules.portalHalfExtent(1), 1e-9);
    }

    @Test
    void portalHasAVerticalTolerance() {
        assertTrue(SkillRules.isInsidePortal(0.0, 3.0, 0.0, 3));
        assertFalse(SkillRules.isInsidePortal(0.0, 3.01, 0.0, 3));
        assertFalse(SkillRules.isInsidePortal(0.0, -3.01, 0.0, 3));
    }

    @Test
    void portalStopsAtMaxSwallow() {
        assertTrue(SkillRules.canSwallowMore(0, 5));
        assertTrue(SkillRules.canSwallowMore(4, 5));
        assertFalse(SkillRules.canSwallowMore(5, 5));
        assertFalse(SkillRules.canSwallowMore(0, 0));
        assertFalse(SkillRules.canSwallowMore(0, -1));
    }

    @Test
    void swallowedCounterIsCappedAtMaxSwallow() {
        assertEquals(1, SkillRules.swallowedAfterOne(0, 5));
        assertEquals(5, SkillRules.swallowedAfterOne(4, 5));
        assertEquals(5, SkillRules.swallowedAfterOne(5, 5));
        assertEquals(0, SkillRules.swallowedAfterOne(0, 0));
    }

    @Test
    void portalDurationAndExpiryUseGameTicks() {
        assertEquals(40, SkillRules.portalDurationTicks(10));
        assertFalse(SkillRules.isPortalExpired(40, 39));
        assertTrue(SkillRules.isPortalExpired(40, 40));
        assertTrue(SkillRules.isPortalExpired(40, 41));
    }
}
