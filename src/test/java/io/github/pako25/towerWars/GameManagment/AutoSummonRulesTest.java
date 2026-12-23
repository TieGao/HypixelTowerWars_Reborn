package io.github.pako25.towerWars.GameManagment;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Regression tests for the auto-summon right-click bug: already-evolved
 * monsters can be auto-summoned, while a basic monster still turns auto-summon
 * off when it evolves.
 */
class AutoSummonRulesTest {

    @Test
    void incomeMustStrictlyExceedTheEvolutionThresholdToCountAsEvolved() {
        assertFalse(AutoSummonRules.alreadyEvolvedAtEnable(0, 0));
        assertFalse(AutoSummonRules.alreadyEvolvedAtEnable(1_000, 1_000));
        assertTrue(AutoSummonRules.alreadyEvolvedAtEnable(1_001, 1_000));
        assertTrue(AutoSummonRules.alreadyEvolvedAtEnable(50_000, 1_000));
    }

    @Test
    void basicMonsterEnabledBeforeEvolutionTurnsOffWhenItEvolves() {
        assertTrue(AutoSummonRules.mustDisableOnEvolution(true, false, true));
        // Even with the keep-summoning setting, if the advanced form is missing there is nothing to summon.
        assertTrue(AutoSummonRules.mustDisableOnEvolution(false, false, false));
    }

    @Test
    void alreadyEvolvedMonsterStaysEnabledWhenRightClicked() {
        assertFalse(AutoSummonRules.mustDisableOnEvolution(true, true, true));
        assertFalse(AutoSummonRules.mustDisableOnEvolution(false, true, true));
        // A missing advanced form is always an off condition, regardless of startedEvolved.
        assertTrue(AutoSummonRules.mustDisableOnEvolution(true, true, false));
    }

    @Test
    void disableOnEvolutionFalseKeepsAutoSummoningAcrossEvolution() {
        assertFalse(AutoSummonRules.mustDisableOnEvolution(false, false, true));
    }

    @Test
    void confirmationUsesClickedEvolvedFormInsteadOfHiddenBaseForm() {
        // At high income the Chicken shop slot displays "Piggy Bank ★".
        // Clicking it must confirm Piggy Bank, not Chicken.
        assertEquals("Piggy Bank", AutoSummonRules.confirmationForm("Piggy Bank", "Chicken"));
        assertEquals("Chicken", AutoSummonRules.confirmationForm("Chicken", "Chicken"));
        assertEquals("Chicken", AutoSummonRules.confirmationForm(null, "Chicken"));
    }
}
