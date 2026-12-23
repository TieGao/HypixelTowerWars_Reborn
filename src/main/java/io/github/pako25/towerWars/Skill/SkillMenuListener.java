package io.github.pako25.towerWars.Skill;

import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;

/**
 * Dedicated listener for the skill selection GUI so the shared inventory
 * listener (summon / place / upgrade / stats / editor / lobby) stays untouched.
 */
public class SkillMenuListener implements Listener {

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        Inventory top = event.getView().getTopInventory();
        if (!(top.getHolder(false) instanceof SkillMenuInventory menu)) return;
        event.setCancelled(true);
        Inventory clicked = event.getClickedInventory();
        if (clicked == null) return;
        if (!(clicked.getHolder(false) instanceof SkillMenuInventory)) return;
        menu.itemClick(event.getCurrentItem());
    }

    @EventHandler
    public void onInventoryDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder(false) instanceof SkillMenuInventory) {
            event.setCancelled(true);
        }
    }
}
