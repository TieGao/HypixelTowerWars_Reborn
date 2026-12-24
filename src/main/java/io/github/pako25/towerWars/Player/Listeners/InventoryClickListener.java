package io.github.pako25.towerWars.Player.Listeners;

import io.github.pako25.towerWars.config.CustomConfig;

import io.github.pako25.towerWars.Arena.MobType;
import io.github.pako25.towerWars.Editor.EditorOptionsInventory;
import io.github.pako25.towerWars.Player.Inventories.PlaceTowerInventory;
import io.github.pako25.towerWars.Player.Inventories.StatsInventory;
import io.github.pako25.towerWars.Player.Inventories.SummonMobInventory;
import io.github.pako25.towerWars.Player.Inventories.UpgradeTowerInventory;
import io.github.pako25.towerWars.Player.TWPlayer;
import org.bukkit.NamespacedKey;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

public class InventoryClickListener implements Listener {

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        TWPlayer twPlayer = TWPlayer.getTWPlayer(event.getWhoClicked().getUniqueId());
        if (twPlayer == null) return;

        // Every plugin session owns the player's inventory: menu and display
        // items must never be movable. This also covers preparation, which used
        // to fall through the old !isInGame() early return and leak the items
        // of a stats GUI opened from the preparation lobby.
        boolean session = ListenerGuards.isInAnySession(twPlayer);
        Inventory inventory = event.getClickedInventory();
        if (inventory == null) {
            // Clicking outside the window is the vanilla "drop item" shortcut.
            if (session) event.setCancelled(true);
            return;
        }
        if (!session) {
            // A display menu can outlive its session (e.g. the queue is left
            // while the stats GUI is still open). Never let its items escape.
            if (!isPluginInventoryHolder(event.getView().getTopInventory().getHolder(false))) return;
            event.setCancelled(true);
            return;
        }
        event.setCancelled(true);

        // Shift / hotbar-swap / double clicks move items between the menu and
        // the player inventory. They are cancelled above and never routed as a
        // buy/place/upgrade action.
        if (event.isShiftClick() || event.getClick().isKeyboardClick()
                || event.getClick() == ClickType.DOUBLE_CLICK) {
            return;
        }
        if (event.getClick() != ClickType.LEFT && event.getClick() != ClickType.RIGHT) return;

        if (inventory.getHolder(false) instanceof EditorOptionsInventory editorOptionsInventory) {
            ItemStack clicked = event.getCurrentItem();
            if (clicked != null) {
                editorOptionsInventory.itemClick(clicked, event.isLeftClick(), event.isRightClick());
            }
            return;
        }
        if (!ListenerGuards.isInGame(twPlayer)) return;

        if (inventory.getHolder(false) instanceof SummonMobInventory summonMobInventory) {
            ItemStack clicked = event.getCurrentItem();
            if (clicked != null) {
                ItemMeta meta = clicked.getItemMeta();
                if (meta == null) return;
                String storedMobType = meta.getPersistentDataContainer().get(new NamespacedKey(CustomConfig.getPlugin(), "MobType"), PersistentDataType.STRING);
                if (storedMobType == null || storedMobType.isEmpty()) return;
                MobType mobType;
                try {
                    mobType = MobType.valueOf(storedMobType);
                } catch (IllegalArgumentException e) {
                    return;
                }
                // Left click sends one unit; right click toggles auto-summon
                // (original 0.4: "right-click on a monster to enable
                // auto-summon"). Before this branch existed, right-clicking a
                // summon-menu icon silently sent a single monster instead.
                if (event.isRightClick()) {
                    summonMobInventory.itemRightClick(mobType);
                } else {
                    summonMobInventory.itemClick(mobType);
                }
            }
        }
        if (inventory.getHolder(false) instanceof PlaceTowerInventory placeTowerInventory) {
            ItemStack clicked = event.getCurrentItem();
            if (clicked != null) {
                if (event.isRightClick()) {
                    // Right-click on a tower entry creates a reusable shortcut item.
                    placeTowerInventory.itemRightClick(clicked);
                } else {
                    placeTowerInventory.itemClick(clicked);
                }
            }
        }
        if (inventory.getHolder(false) instanceof UpgradeTowerInventory upgradeTowerInventory) {
            ItemStack clicked = event.getCurrentItem();
            if (clicked != null) {
                upgradeTowerInventory.itemClick(clicked);
            }
        }
    }

    @EventHandler
    public void onInventoryDrag(InventoryDragEvent event) {
        TWPlayer twPlayer = TWPlayer.getTWPlayer(event.getWhoClicked().getUniqueId());
        if (twPlayer == null) return;
        if (ListenerGuards.isInAnySession(twPlayer)
                || isPluginInventoryHolder(event.getView().getTopInventory().getHolder(false))) {
            event.setCancelled(true);
        }
    }

    /** Plugin menus/display inventories must never leak their items. */
    private static boolean isPluginInventoryHolder(Object holder) {
        return holder instanceof EditorOptionsInventory
                || holder instanceof SummonMobInventory
                || holder instanceof PlaceTowerInventory
                || holder instanceof UpgradeTowerInventory
                || holder instanceof StatsInventory;
    }
}
