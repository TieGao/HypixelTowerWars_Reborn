package io.github.pako25.towerWars.team;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests the shared-pool arithmetic of TeamState (one instance per lane/team).
 *
 * Pure Java, no Bukkit type is touched.
 */
class TeamStateTest {

    // ---------------------------------------------------------------- construction

    @Test
    void startsWithConfiguredCoinAndIncome() {
        TeamState state = new TeamState(50, 5);
        assertEquals(50, state.getCoin());
        assertEquals(5, state.getIncome());
    }

    // ---------------------------------------------------------------- addCoin

    @Test
    void addCoinIncreasesSharedPool() {
        TeamState state = new TeamState(50, 5);
        state.addCoin(25);
        assertEquals(75, state.getCoin());
        state.addCoin(0);
        assertEquals(75, state.getCoin());
        // income is untouched by gold changes
        assertEquals(5, state.getIncome());
    }

    // ---------------------------------------------------------------- addIncome

    @Test
    void addIncomeIncreasesSharedIncome() {
        TeamState state = new TeamState(50, 5);
        state.addIncome(3);
        assertEquals(8, state.getIncome());
        state.addIncome(0);
        assertEquals(8, state.getIncome());
        // gold is untouched by income changes
        assertEquals(50, state.getCoin());
    }

    // ---------------------------------------------------------------- spend

    @Test
    void spendDeductsWhenAffordable() {
        TeamState state = new TeamState(50, 5);
        assertTrue(state.spend(30));
        assertEquals(20, state.getCoin());
        assertTrue(state.spend(0));
        assertEquals(20, state.getCoin());
        // income is never spent
        assertEquals(5, state.getIncome());
    }

    @Test
    void spendExactlyTheBalanceLeavesZero() {
        TeamState state = new TeamState(50, 5);
        assertTrue(state.spend(50));
        assertEquals(0, state.getCoin());
    }

    @Test
    void spendRejectsAmountsAboveTheBalanceAndLeavesPoolUntouched() {
        TeamState state = new TeamState(50, 5);
        assertFalse(state.spend(51));
        assertEquals(50, state.getCoin());
        // one over is still rejected; a later affordable spend still works
        assertTrue(state.spend(50));
        assertEquals(0, state.getCoin());
        assertFalse(state.spend(1));
        assertEquals(0, state.getCoin());
    }

    @Test
    void spendRejectsNegativeAmountsSoGoldCanNeverBeMinted() {
        TeamState state = new TeamState(50, 5);
        assertFalse(state.spend(-1));
        assertEquals(50, state.getCoin());
        assertFalse(state.spend(-100));
        assertEquals(50, state.getCoin());
    }
}
