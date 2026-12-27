package io.github.pako25.towerWars.domain.mode;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class StealLifeCompensationRulesTest {

    @Test
    void compensatesTenPercentOfTheIncomeGapAboveTenPercent() {
        assertEquals(0, StealLifeCompensationRules.compensation(100, 100));
        assertEquals(0, StealLifeCompensationRules.compensation(120, 100));
        assertEquals(0, StealLifeCompensationRules.compensation(90, 100));   // exactly 10%
        assertEquals(1, StealLifeCompensationRules.compensation(89, 100));   // 11% gap -> 1
        assertEquals(9, StealLifeCompensationRules.compensation(50, 140));   // 90 gap -> 9
        assertEquals(0, StealLifeCompensationRules.compensation(0, 0));
    }
}
