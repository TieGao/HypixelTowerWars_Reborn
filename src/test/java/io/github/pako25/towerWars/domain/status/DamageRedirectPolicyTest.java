package io.github.pako25.towerWars.domain.status;

import io.github.pako25.towerWars.domain.status.DamageRedirectPolicy.RedirectCandidate;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DamageRedirectPolicyTest {

    @Test
    void findsNearestAliveShieldAndNeverShieldsItself() {
        RedirectCandidate deadShield = new RedirectCandidate("DEAD_SHIELD", 1.0, false,
                Set.of(StatusCategories.GHAST_SHIELD), Set.of());
        RedirectCandidate farGhast = new RedirectCandidate("GHAST", 25.0);
        RedirectCandidate tiedA = new RedirectCandidate("A_SHIELD", 4.0, true,
                Set.of(StatusCategories.GHAST_SHIELD), Set.of());
        RedirectCandidate tiedB = new RedirectCandidate("B_SHIELD", 4.0, true,
                Set.of(StatusCategories.GHAST_SHIELD), Set.of());
        List<RedirectCandidate> nearby = List.of(deadShield, farGhast, tiedB, tiedA);

        RedirectCandidate chosen = DamageRedirectPolicy.findShield("ZOMBIE", nearby).orElseThrow();
        assertEquals("A_SHIELD", chosen.id(), "nearest alive shield must win with deterministic tie-break");
        assertTrue(DamageRedirectPolicy.shouldRedirect("ZOMBIE", farGhast));
        assertFalse(DamageRedirectPolicy.shouldRedirect("ZOMBIE", deadShield));
        assertFalse(DamageRedirectPolicy.shouldRedirect("A_SHIELD", tiedA));

        // A Ghast (even with another shield nearby) never absorbs its own effects.
        assertTrue(DamageRedirectPolicy.findShield("GHAST", List.of(farGhast)).isEmpty());
        assertEquals("A_SHIELD", DamageRedirectPolicy.findShield("GHAST", nearby).orElseThrow().id());
    }

    @Test
    void shieldImmunityAndAbsorptionMath() {
        RedirectCandidate ghast = new RedirectCandidate("GHAST", 1.0, true,
                Set.of(), Set.of(StatusCategories.FATIGUE));
        assertTrue(ghast.isImmuneTo(StatusEffectRegistry.FATIGUE));
        // Category immunity covers any debuff carrying DEBUFF, including SLOW.
        assertFalse(ghast.isImmuneTo(StatusEffectRegistry.SLOW));
        RedirectCandidate auraProtected = new RedirectCandidate("PRIEST", 1.0, true,
                Set.of(), Set.of(StatusCategories.DEBUFF));
        assertTrue(auraProtected.isImmuneTo(StatusEffectRegistry.SLOW));

        // Ghast absorbs 100% of damage up to its remaining health (legacy part=1.0).
        assertEquals(50, DamageRedirectPolicy.absorbedDamage(50, 1.0, 100));
        assertEquals(80, DamageRedirectPolicy.absorbedDamage(100, 1.0, 80));
        assertEquals(25, DamageRedirectPolicy.absorbedDamage(100, 0.25, 100));
        assertEquals(0, DamageRedirectPolicy.absorbedDamage(100, 0.25, 0));
        assertEquals(0, DamageRedirectPolicy.absorbedDamage(0, 1.0, 100));
        assertEquals(75, DamageRedirectPolicy.remainingDamage(100, 25));
    }

    @Test
    void healAbilityExcludesSelf() {
        assertFalse(DamageRedirectPolicy.canHeal("PRIEST", "PRIEST"));
        assertTrue(DamageRedirectPolicy.canHeal("PRIEST", "ZOMBIE"));
        assertTrue(DamageRedirectPolicy.canHeal("HIGH_PRIEST", "PRIEST"));
        assertFalse(DamageRedirectPolicy.canHeal(null, "ZOMBIE"));
        assertFalse(DamageRedirectPolicy.canHeal("PRIEST", null));
    }
}
