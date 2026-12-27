package io.github.pako25.towerWars.presentation.menu;

import io.github.pako25.towerWars.player.TWPlayer;
import io.github.pako25.towerWars.util.PdcKeys;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The single listener for all plugin-owned GUIs.
 *
 * <p>Replaces {@code InventoryClickListener} and {@code SkillMenuListener}.
 * Every plugin inventory implements {@link GuiHolder} (and {@link Menu}), so
 * this listener recognises all menus without a hard-coded class list. It:</p>
 * <ol>
 *   <li>cancels all clicks and drags on plugin menus and during active sessions,</li>
 *   <li>validates the viewer's UUID against the holder and item PDC,</li>
 *   <li>routes only plain LEFT / RIGHT clicks (no shift, keyboard or double click),</li>
 *   <li>dispatches by PDC action (with slot fallback for menu navigation),</li>
 *   <li>cleans up menu state on {@link InventoryCloseEvent}.</li>
 * </ol>
 */
public final class MenuListener implements Listener {

    private final Map<UUID, GuiHolder> openMenus = new ConcurrentHashMap<>();

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onInventoryClick(@NotNull InventoryClickEvent event) {
        UUID uuid = event.getWhoClicked().getUniqueId();
        TWPlayer twPlayer = TWPlayer.getTWPlayer(uuid);
        boolean session = isInAnySession(twPlayer);

        Inventory top = event.getView().getTopInventory();
        Object topHolder = top.getHolder(false);
        Inventory clicked = event.getClickedInventory();
        boolean pluginTop = topHolder instanceof GuiHolder;
        boolean pluginClicked = clicked != null && clicked.getHolder(false) instanceof GuiHolder;

        if (!session && !pluginTop && !pluginClicked) return;
        // Every plugin session owns the player's inventory: menu and display
        // items must never be movable, including clicks outside the window.
        event.setCancelled(true);

        if (!(topHolder instanceof Menu menu)) return;
        if (clicked == null || clicked != top) return;
        if (!uuid.equals(menu.getOwnerUuid())) return;

        // Shift / hotbar-swap / double clicks move items between the menu and
        // the player inventory; they are cancelled above and never routed.
        if (event.isShiftClick() || event.getClick().isKeyboardClick()
                || event.getClick() == ClickType.DOUBLE_CLICK) {
            return;
        }
        ClickType clickType = event.getClick();
        if (clickType != ClickType.LEFT && clickType != ClickType.RIGHT) return;

        ItemStack current = event.getCurrentItem();
        if (current == null || current.getType() == Material.AIR) return;

        // Legacy PDC owner check: a tagged item can never be used by another player.
        String itemOwner = PdcKeys.Storage.readOwnerUuid(current, menu.getPlugin());
        if (itemOwner != null && !itemOwner.isEmpty() && !uuid.toString().equals(itemOwner)) return;

        Player player = event.getWhoClicked() instanceof Player p ? p : null;
        openMenus.put(uuid, menu);
        menu.onClick(MenuClickContext.from(event, player));
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onInventoryDrag(@NotNull InventoryDragEvent event) {
        TWPlayer twPlayer = TWPlayer.getTWPlayer(event.getWhoClicked().getUniqueId());
        boolean session = isInAnySession(twPlayer);
        boolean pluginMenu = event.getView().getTopInventory().getHolder(false) instanceof GuiHolder;
        if (session || pluginMenu) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onInventoryClose(@NotNull InventoryCloseEvent event) {
        UUID uuid = event.getPlayer().getUniqueId();
        GuiHolder menu = openMenus.remove(uuid);
        if (menu == null) {
            Object holder = event.getView().getTopInventory().getHolder(false);
            if (holder instanceof GuiHolder guiHolder) menu = guiHolder;
        }
        if (menu != null) {
            Player player = event.getPlayer() instanceof Player p ? p : null;
            menu.onClose(player);
        }
    }

    /** Mirrors {@code ListenerGuards#isInAnySession} without package-private coupling. */
    private static boolean isInAnySession(TWPlayer player) {
        return player != null && (player.isInGame()
                || player.isPreparing()
                || player.isInLobby()
                || player.isInEditor()
                || player.isSpectating()
                || player.isReconnecting());
    }
}
