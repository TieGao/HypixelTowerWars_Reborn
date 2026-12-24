package io.github.pako25.towerWars.util;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Regression tests for the income-evolution arithmetic that used to spin the
 * main thread forever when {@code income_evolution_base = 0} or
 * {@code cost_multiplier <= 1}.
 */
class MobEvolutionMathTest {

    @Test
    void normalCurveKeepsTheOldNumbers() {
        // 100 * 16 = 1600; 2000 > 1600 but not > 2720 (1600 * 1.7)
        assertEquals(1, MobEvolutionMath.evolutionStars(100, 16, 1.7, 5, 2000));
        // 3000 > 1600 and > 2720, but not > 4624
        assertEquals(2, MobEvolutionMath.evolutionStars(100, 16, 1.7, 5, 3000));
        assertEquals(0, MobEvolutionMath.evolutionStars(100, 16, 1.7, 5, 1600));
    }

    @Test
    void evolutionIsCappedByMaxEvolution() {
        assertEquals(5, MobEvolutionMath.evolutionStars(100, 16, 1.7, 5, Integer.MAX_VALUE));
        assertEquals(0, MobEvolutionMath.evolutionStars(100, 16, 1.7, 0, Integer.MAX_VALUE));
    }

    @Test
    void incomeEvolutionBaseZeroCannotHang() {
        int stars = assertTimeoutPreemptively(Duration.ofSeconds(2),
                () -> MobEvolutionMath.evolutionStars(100, 0, 1.7, 5, Integer.MAX_VALUE));
        assertTrue(stars >= 0 && stars <= 5);
    }

    @Test
    void costMultiplierAtOrBelowOneCannotHang() {
        for (double multiplier : new double[]{1.0, 0.5, 0.0, -2.0, Double.NaN,
                Double.POSITIVE_INFINITY}) {
            int stars = assertTimeoutPreemptively(Duration.ofSeconds(2),
                    () -> MobEvolutionMath.evolutionStars(100, 16, multiplier, 5, Integer.MAX_VALUE));
            assertTrue(stars >= 0 && stars <= 5, "multiplier=" + multiplier);
        }
    }

    @Test
    void hugeMaxEvolutionIsBoundedByTheAbsoluteIterationCap() {
        int stars = assertTimeoutPreemptively(Duration.ofSeconds(2),
                () -> MobEvolutionMath.evolutionStars(100, 16, 1.0000001,
                        Integer.MAX_VALUE, Integer.MAX_VALUE));
        assertTrue(stars <= MobEvolutionMath.MAX_ITERATIONS);
    }

    @Test
    void negativeMaxEvolutionBehavesLikeZero() {
        assertEquals(0, MobEvolutionMath.evolutionStars(100, 16, 1.7, -3, Integer.MAX_VALUE));
        assertEquals(0, MobEvolutionMath.nextRequirement(100, 16, 1.7, -3, Integer.MAX_VALUE));
    }

    @Test
    void nextRequirementReturnsTheFirstThresholdAboveIncome() {
        assertEquals(1600, MobEvolutionMath.nextRequirement(100, 16, 1.7, 5, 0));
        assertEquals(2720, MobEvolutionMath.nextRequirement(100, 16, 1.7, 5, 2000));
        assertEquals(4624, MobEvolutionMath.nextRequirement(100, 16, 1.7, 5, 3000));
    }

    @Test
    void nextRequirementIsZeroWhenFullyEvolvedOrTheCurveStopsGrowing() {
        assertEquals(0, MobEvolutionMath.nextRequirement(100, 16, 1.7, 5, Integer.MAX_VALUE));
        assertEquals(0, MobEvolutionMath.nextRequirement(100, 16, 1.0, 5, Integer.MAX_VALUE));
        assertEquals(0, MobEvolutionMath.nextRequirement(100, 16, 0.5, 5, Integer.MAX_VALUE));
    }

    @Test
    void thresholdsUseLongArithmeticToAvoidOverflow() {
        // 50_000 * 50_000 overflows an int (negative); long arithmetic must not.
        assertEquals(0, MobEvolutionMath.evolutionStars(50_000, 50_000, 1.7, 5, 0));
        assertEquals(2_500_000_000L, MobEvolutionMath.initialThreshold(50_000, 50_000));
        // nextRequirement clamps to Integer.MAX_VALUE rather than going negative.
        assertEquals(Integer.MAX_VALUE,
                MobEvolutionMath.nextRequirement(50_000, 50_000, 1.7, 5, Integer.MAX_VALUE));
    }
}
