package io.github.pako25.towerWars.domain.arena;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BoundsBudgetTest {

    @Test
    void areaBudgetCapsSyncWorldScan() {
        assertEquals(250_000L, BoundsBudget.cellCount(0, 499, 0, 499));
        assertTrue(BoundsBudget.withinAreaBudget(0, 499, 0, 499));
        assertFalse(BoundsBudget.withinAreaBudget(0, 500, 0, 500));
        assertEquals(0L, BoundsBudget.cellCount(10, 0, 0, 10));
    }

    @Test
    void chunkBudgetCapsChunkPreloads() {
        assertEquals(256, BoundsBudget.chunkCount(0, 15, 0, 15));
        assertTrue(BoundsBudget.withinChunkBudget(0, 15, 0, 15));
        assertFalse(BoundsBudget.withinChunkBudget(0, 16, 0, 15));
        assertEquals(0, BoundsBudget.chunkCount(5, 0, 0, 10));
    }
}
