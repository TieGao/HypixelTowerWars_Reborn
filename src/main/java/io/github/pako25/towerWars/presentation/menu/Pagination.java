package io.github.pako25.towerWars.presentation.menu;

/**
 * Pure index math for paginated chest GUIs.
 *
 * <p>A paginated menu is a 54-slot chest: the first 45 slots (rows 0-4) hold
 * content and the bottom row (slots 45-53) holds navigation controls. Flat
 * lists place one entry per content slot; column layouts (e.g. the place-tower
 * menu, where each tower is a vertical column of up to five icons) place up to
 * {@link #COLUMNS} columns of {@code rowsPerColumn} icons on a page, filling
 * exactly the same 45 content slots.</p>
 *
 * <p>No Bukkit types are referenced so this class can be unit-tested on a
 * plain JVM.</p>
 */
public final class Pagination {

    public static final int COLUMNS = 9;
    public static final int ROWS = 5;
    public static final int CONTENT_SLOTS = COLUMNS * ROWS; // 45
    public static final int NAV_ROW_SLOTS = COLUMNS;        // 9
    public static final int INVENTORY_SIZE = CONTENT_SLOTS + NAV_ROW_SLOTS; // 54

    public static final int PREV_SLOT = CONTENT_SLOTS;               // 45
    public static final int PAGE_INFO_SLOT = CONTENT_SLOTS + 4;     // 49
    public static final int NEXT_SLOT = INVENTORY_SIZE - 1;         // 53

    /** Number of pages required to display {@code itemCount} flat entries (at least 1). */
    public static int totalPages(int itemCount) {
        return Math.max(1, ceilDiv(Math.max(0, itemCount), CONTENT_SLOTS));
    }

    /** First flat index on {@code page} (0-based page numbers). */
    public static int pageStart(int page) {
        return Math.max(0, page) * CONTENT_SLOTS;
    }

    /** Exclusive end flat index on {@code page}, clamped to {@code itemCount}. */
    public static int pageEndExclusive(int page, int itemCount) {
        return Math.min(Math.max(0, itemCount), pageStart(page) + CONTENT_SLOTS);
    }

    /** Inventory slot for flat entry {@code index} on {@code page}, or -1 when not on that page. */
    public static int slotForIndex(int index, int page) {
        if (index < 0 || page < 0) return -1;
        int start = pageStart(page);
        int offset = index - start;
        return offset >= 0 && offset < CONTENT_SLOTS ? offset : -1;
    }

    /** Flat entry index for a content {@code slot} on {@code page}, or -1 when empty/out of range. */
    public static int indexForSlot(int slot, int page, int itemCount) {
        if (slot < 0 || slot >= CONTENT_SLOTS) return -1;
        int index = pageStart(page) + slot;
        return index < Math.max(0, itemCount) ? index : -1;
    }

    /** Clamps {@code page} into {@code [0, totalPages(itemCount) - 1]}. */
    public static int clampPage(int page, int itemCount) {
        return Math.max(0, Math.min(page, totalPages(itemCount) - 1));
    }

    /** Clamps {@code page} into {@code [0, pageCount - 1]} with a known page count. */
    public static int clampPageIndex(int page, int pageCount) {
        int max = Math.max(1, pageCount) - 1;
        return Math.max(0, Math.min(page, max));
    }

    public static boolean hasPrevious(int page) {
        return page > 0;
    }

    public static boolean hasNext(int page, int itemCount) {
        return page + 1 < totalPages(itemCount);
    }

    public static boolean hasNextPage(int page, int pageCount) {
        return page + 1 < Math.max(1, pageCount);
    }

    public static int previousPage(int page, int itemCount) {
        return hasPrevious(page) ? clampPage(page - 1, itemCount) : clampPage(page, itemCount);
    }

    public static int nextPage(int page, int itemCount) {
        return hasNext(page, itemCount) ? clampPage(page + 1, itemCount) : clampPage(page, itemCount);
    }

    /** How many vertical columns fit in the 45 content slots at the given height. */
    public static int columnsPerPage(int rowsPerColumn) {
        if (rowsPerColumn <= 0 || rowsPerColumn > ROWS) {
            throw new IllegalArgumentException("rowsPerColumn must be between 1 and " + ROWS);
        }
        return CONTENT_SLOTS / rowsPerColumn;
    }

    /** Number of pages required for {@code columnCount} columns of {@code rowsPerColumn} icons. */
    public static int totalPagesForColumns(int columnCount, int rowsPerColumn) {
        return Math.max(1, ceilDiv(Math.max(0, columnCount), columnsPerPage(rowsPerColumn)));
    }

    /** Inventory slot of a column icon at {@code row} within {@code columnOnPage}. */
    public static int columnSlot(int columnOnPage, int row) {
        if (columnOnPage < 0 || columnOnPage >= COLUMNS || row < 0 || row >= ROWS) return -1;
        return columnOnPage + row * COLUMNS;
    }

    /** Exclusive end column index on {@code page} for a column layout. */
    public static int columnEndExclusive(int page, int columnCount, int rowsPerColumn) {
        int perPage = columnsPerPage(rowsPerColumn);
        return Math.min(Math.max(0, columnCount), Math.max(0, page) * perPage + perPage);
    }

    private static int ceilDiv(int numerator, int denominator) {
        return (numerator + denominator - 1) / denominator;
    }

    private Pagination() {
    }
}
