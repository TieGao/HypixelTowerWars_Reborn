package io.github.pako25.towerWars.presentation.menu;

import io.github.pako25.towerWars.util.PdcKeys;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Base class for plugin menus with 45 content slots and a 9-slot navigation row.
 *
 * <p>Subclasses call {@link #renderContent(List)} for flat lists or
 * {@link #renderColumns(List, int)} for vertical columns, and call
 * {@link #handleNavigation(MenuClickContext)} at the start of their
 * {@link #onClick(MenuClickContext)} implementation.</p>
 */
public abstract class PaginatedMenu implements Menu {

    public static final int CONTENT_SLOTS = Pagination.CONTENT_SLOTS;
    public static final int INVENTORY_SIZE = Pagination.INVENTORY_SIZE;
    public static final int PREV_SLOT = Pagination.PREV_SLOT;
    public static final int PAGE_INFO_SLOT = Pagination.PAGE_INFO_SLOT;
    public static final int NEXT_SLOT = Pagination.NEXT_SLOT;

    private int currentPage = 0;
    private int totalPages = 1;

    public final int getCurrentPage() {
        return currentPage;
    }

    public final int getTotalPages() {
        return totalPages;
    }

    public final boolean hasPreviousPage() {
        return Pagination.hasPrevious(currentPage);
    }

    public final boolean hasNextPage() {
        return Pagination.hasNextPage(currentPage, totalPages);
    }

    /** Jumps to a page (clamped to the current page count) and re-renders. */
    public final void setPage(int page) {
        currentPage = Pagination.clampPageIndex(page, totalPages);
        loadInventory();
    }

    /** Sets the page count and clamps the current page before rendering. */
    protected final void resetPagination(int pageCount) {
        totalPages = Math.max(1, pageCount);
        currentPage = Pagination.clampPageIndex(currentPage, totalPages);
    }

    /** Clears the 45 content slots. */
    protected final void clearContent() {
        Inventory inv = getInventory();
        for (int slot = 0; slot < CONTENT_SLOTS; slot++) {
            inv.setItem(slot, null);
        }
    }

    /**
     * Renders a flat list of entries into the 45 content slots (45 per page),
     * followed by the navigation row.
     */
    protected final void renderContent(@NotNull List<ItemStack> items) {
        resetPagination(Pagination.totalPages(items.size()));
        clearContent();
        int start = Pagination.pageStart(currentPage);
        int end = Pagination.pageEndExclusive(currentPage, items.size());
        for (int index = start; index < end; index++) {
            int slot = Pagination.slotForIndex(index, currentPage);
            if (slot >= 0) getInventory().setItem(slot, items.get(index));
        }
        finishRender();
    }

    /**
     * Renders vertical columns (one column per tower, up to {@code rowsPerColumn}
     * icons tall) into the 45 content slots. Columns never split across pages.
     */
    protected final void renderColumns(@NotNull List<List<ItemStack>> columns, int rowsPerColumn) {
        int perPage = Pagination.columnsPerPage(rowsPerColumn);
        resetPagination(Pagination.totalPagesForColumns(columns.size(), rowsPerColumn));
        clearContent();
        int startColumn = currentPage * perPage;
        int endColumn = Pagination.columnEndExclusive(currentPage, columns.size(), rowsPerColumn);
        for (int column = startColumn; column < endColumn; column++) {
            List<ItemStack> entries = columns.get(column);
            int columnOnPage = column - startColumn;
            for (int row = 0; row < entries.size() && row < rowsPerColumn; row++) {
                int slot = Pagination.columnSlot(columnOnPage, row);
                if (slot >= 0) getInventory().setItem(slot, entries.get(row));
            }
        }
        finishRender();
    }

    private void finishRender() {
        PdcKeys.Storage.writeOwnerUuid(getInventory(), getPlugin(), getOwnerUuid());
        renderNavigation();
    }

    /** Renders previous/next arrows and a page indicator in slots 45-53. */
    protected final void renderNavigation() {
        Inventory inv = getInventory();
        for (int slot = CONTENT_SLOTS; slot < INVENTORY_SIZE; slot++) {
            inv.setItem(slot, null);
        }
        if (hasPreviousPage()) {
            inv.setItem(PREV_SLOT, navigationItem(Material.ARROW, "Previous Page",
                    PdcKeys.ACTION_PAGE_PREV));
        }
        ItemStack indicator = new ItemStack(Material.PAPER, 1);
        ItemMeta meta = indicator.getItemMeta();
        if (meta != null) {
            meta.displayName(Component.text("Page " + (currentPage + 1) + " / " + totalPages,
                    NamedTextColor.YELLOW));
            indicator.setItemMeta(meta);
        }
        PdcKeys.Storage.tag(indicator, getPlugin(), PdcKeys.ACTION_STATS_DISPLAY,
                getOwnerUuid(), getMenuId());
        inv.setItem(PAGE_INFO_SLOT, indicator);
        if (hasNextPage()) {
            inv.setItem(NEXT_SLOT, navigationItem(Material.ARROW, "Next Page",
                    PdcKeys.ACTION_PAGE_NEXT));
        }
    }

    private ItemStack navigationItem(Material material, String label, String action) {
        ItemStack item = new ItemStack(material, 1);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(Component.text(label, NamedTextColor.YELLOW));
            item.setItemMeta(meta);
        }
        PdcKeys.Storage.tag(item, getPlugin(), action, getOwnerUuid(), getMenuId());
        PdcKeys.Storage.writeItemInt(item, getPlugin(), PdcKeys.PAGE, currentPage);
        return item;
    }

    /**
     * Handles a prev/next navigation click by PDC action or by navigation slot.
     *
     * @return true when the click was consumed by pagination
     */
    protected final boolean handleNavigation(@NotNull MenuClickContext context) {
        String action = context.action(getPlugin());
        boolean previous = PdcKeys.ACTION_PAGE_PREV.equals(action)
                || (action == null && context.getSlot() == PREV_SLOT);
        boolean next = PdcKeys.ACTION_PAGE_NEXT.equals(action)
                || (action == null && context.getSlot() == NEXT_SLOT);
        if (!previous && !next) return false;
        if (previous && hasPreviousPage()) {
            currentPage--;
            loadInventory();
        } else if (next && hasNextPage()) {
            currentPage++;
            loadInventory();
        }
        return true;
    }

    /** Resets to page 1 for the next open of a cached inventory holder. */
    @Override
    public void onClose(@Nullable Player player) {
        currentPage = 0;
    }
}
