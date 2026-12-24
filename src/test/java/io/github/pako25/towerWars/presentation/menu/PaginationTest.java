package io.github.pako25.towerWars.presentation.menu;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** Pure-JVM tests for 45-slot pagination index math. */
class PaginationTest {

    @Test
    void geometryConstants() {
        assertEquals(45, Pagination.CONTENT_SLOTS);
        assertEquals(9, Pagination.NAV_ROW_SLOTS);
        assertEquals(54, Pagination.INVENTORY_SIZE);
        assertEquals(45, Pagination.PREV_SLOT);
        assertEquals(49, Pagination.PAGE_INFO_SLOT);
        assertEquals(53, Pagination.NEXT_SLOT);
    }

    @Test
    void totalPagesAndClamping() {
        assertEquals(1, Pagination.totalPages(0));
        assertEquals(1, Pagination.totalPages(1));
        assertEquals(1, Pagination.totalPages(45));
        assertEquals(2, Pagination.totalPages(46));
        assertEquals(2, Pagination.totalPages(50));
        assertEquals(3, Pagination.totalPages(91));

        assertEquals(0, Pagination.clampPage(-5, 50));
        assertEquals(0, Pagination.clampPage(0, 50));
        assertEquals(1, Pagination.clampPage(1, 50));
        assertEquals(1, Pagination.clampPage(99, 50));
        assertEquals(1, Pagination.clampPageIndex(9, 2));
        assertEquals(1, Pagination.clampPageIndex(1, 2));
    }

    @Test
    void flatPageBoundariesAndSlots() {
        assertEquals(0, Pagination.pageStart(0));
        assertEquals(45, Pagination.pageStart(1));
        assertEquals(90, Pagination.pageStart(2));
        assertEquals(45, Pagination.pageEndExclusive(0, 50));
        assertEquals(50, Pagination.pageEndExclusive(1, 50));
        assertEquals(50, Pagination.pageEndExclusive(2, 50));

        assertEquals(0, Pagination.slotForIndex(0, 0));
        assertEquals(44, Pagination.slotForIndex(44, 0));
        assertEquals(-1, Pagination.slotForIndex(45, 0));
        assertEquals(0, Pagination.slotForIndex(45, 1));
        assertEquals(4, Pagination.slotForIndex(49, 1));
        assertEquals(-1, Pagination.slotForIndex(-1, 0));
        assertEquals(-1, Pagination.slotForIndex(0, -1));

        assertEquals(0, Pagination.indexForSlot(0, 0, 50));
        assertEquals(44, Pagination.indexForSlot(44, 0, 50));
        assertEquals(-1, Pagination.indexForSlot(45, 0, 50));
        assertEquals(45, Pagination.indexForSlot(0, 1, 50));
        assertEquals(-1, Pagination.indexForSlot(5, 1, 50));
        assertEquals(-1, Pagination.indexForSlot(0, 1, 45));
    }

    @Test
    void navigationFlagsAndSteps() {
        assertFalse(Pagination.hasPrevious(0));
        assertTrue(Pagination.hasPrevious(1));
        assertTrue(Pagination.hasNext(0, 46));
        assertFalse(Pagination.hasNext(1, 46));
        assertFalse(Pagination.hasNext(0, 45));
        assertTrue(Pagination.hasNextPage(0, 3));
        assertFalse(Pagination.hasNextPage(2, 3));

        assertEquals(0, Pagination.previousPage(0, 50));
        assertEquals(0, Pagination.previousPage(1, 50));
        assertEquals(1, Pagination.nextPage(0, 50));
        assertEquals(1, Pagination.nextPage(1, 50));
    }

    @Test
    void tenthTowerLandsOnSecondPageFirstColumn() {
        // 9 towers per page (9 columns x 5 rows = 45 content slots).
        assertEquals(9, Pagination.columnsPerPage(5));
        assertEquals(1, Pagination.totalPagesForColumns(9, 5));
        assertEquals(2, Pagination.totalPagesForColumns(10, 5));

        int tenthTowerIndex = 9; // 0-based
        int page = tenthTowerIndex / Pagination.columnsPerPage(5);
        int columnOnPage = tenthTowerIndex % Pagination.columnsPerPage(5);
        assertEquals(1, page);
        assertEquals(0, columnOnPage);
        assertEquals(0, Pagination.columnSlot(columnOnPage, 0));
        assertEquals(9, Pagination.columnSlot(columnOnPage, 1));
        assertEquals(36, Pagination.columnSlot(columnOnPage, 4));

        assertEquals(9, Pagination.columnEndExclusive(0, 10, 5));
        assertEquals(10, Pagination.columnEndExclusive(1, 10, 5));
    }

    @Test
    void sixthSkillRendersOnFirstPage() {
        // 6 skill entries (index 0..5) all fit on page 0 of a 45-slot menu.
        assertEquals(1, Pagination.totalPages(6));
        assertEquals(5, Pagination.slotForIndex(5, 0));
        assertEquals(5, Pagination.indexForSlot(5, 0, 6));
        assertEquals(0, Pagination.pageStart(0));
        assertEquals(6, Pagination.pageEndExclusive(0, 6));
    }

    @Test
    void columnLayoutValidatesHeight() {
        assertEquals(45, Pagination.columnsPerPage(1));
        assertEquals(9, Pagination.columnsPerPage(5));
        assertThrows(IllegalArgumentException.class, () -> Pagination.columnsPerPage(9));
        assertEquals(1, Pagination.totalPagesForColumns(0, 5));
        assertEquals(-1, Pagination.columnSlot(9, 0));
        assertEquals(-1, Pagination.columnSlot(0, 5));
        assertThrows(IllegalArgumentException.class, () -> Pagination.columnsPerPage(0));
        assertThrows(IllegalArgumentException.class, () -> Pagination.columnsPerPage(6));
    }
}
