package io.github.pako25.towerWars.Player.Listeners;

import io.github.pako25.towerWars.config.CustomConfig;

import io.github.pako25.towerWars.GameManagment.Game;
import io.github.pako25.towerWars.Player.TWPlayer;
import io.github.pako25.towerWars.Tower.Tower;
import io.github.pako25.towerWars.Tower.TowerType;
import io.github.pako25.towerWars.lang.Lang;
import io.github.pako25.towerWars.util.ItemIdentity;
import net.kyori.adventure.text.Component;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.RayTraceResult;

import java.util.Collection;

public class PlaceTowerListener implements Listener {

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onPlayerRightClick(PlayerInteractEvent event) {
        Action action = event.getAction();
        if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        if (event.getHand() != null && event.getHand() != EquipmentSlot.HAND) return;

        Player player = event.getPlayer();
        ItemStack item = player.getInventory().getItemInMainHand();

        // Tower shortcut items (created by right-clicking a tower in the place-tower menu)
        // place their tower directly. Both branches below are identity-first: the event is
        // only cancelled after the PDC proves this is a plugin item.
        if (ItemIdentity.is(item, CustomConfig.getPlugin(), ItemIdentity.TOWER_SHORTCUT)) {
            event.setCancelled(true);
            handleTowerShortcut(player, item);
            return;
        }

        // Read the PDC identity before touching the event: only the plugin-made
        // place-tower item may be intercepted. A plain armor stand (or any
        // other item) must keep its vanilla behaviour.
        if (!ItemIdentity.is(item, CustomConfig.getPlugin(), ItemIdentity.PLACE_TOWER)) return;
        event.setCancelled(true);
        TWPlayer twPlayer = TWPlayer.getTWPlayer(player.getUniqueId());
        if (twPlayer == null || !ListenerGuards.isInGame(twPlayer)) return;
        if (twPlayer.getTrack() == null || twPlayer.getGame() == null) return;

        RayTraceResult result = player.getWorld().rayTraceEntities(player.getEyeLocation(), player.getEyeLocation().getDirection(), 30, entity -> !entity.equals(player));
        if (result != null) {
            Entity target = result.getHitEntity();
            boolean found = false;
            if (target instanceof Mob mob) {
                Collection<Tower> towers = twPlayer.getTrack().getTowers().values();
                for (Tower tower : towers) {
                    if (tower.isEntityInTower(mob)) {
                        found = true;
                        twPlayer.openTowerMenu(tower.getLocation());
                    }
                }
            }
            if (found) return;
        }

        Game game = twPlayer.getGame();
        Material towerPlaceMaterial = game.getTowerPlaceMaterial();

        Block targetBlock = player.getTargetBlockExact(30);
        if (targetBlock == null || targetBlock.getType() != towerPlaceMaterial) return;
        twPlayer.clickOnBlock(targetBlock.getLocation());
    }

    /**
     * Handles a right-click with a tower shortcut item: places the stored tower
     * straight on the targeted empty lane block (gold/tower-limit checks still
     * run inside TWPlayer#placeTower), or opens the upgrade menu when the
     * targeted block already holds a tower. The shortcut itself is never consumed.
     */
    private void handleTowerShortcut(Player player, ItemStack item) {
        TWPlayer twPlayer = TWPlayer.getTWPlayer(player.getUniqueId());
        if (twPlayer == null || !ListenerGuards.isInGame(twPlayer)) return;
        if (twPlayer.getTrack() == null || twPlayer.getGame() == null) return;

        ItemMeta meta = item.getItemMeta();
        if (meta == null) return;
        String storedType = meta.getPersistentDataContainer().get(new NamespacedKey(CustomConfig.getPlugin(), "TowerType"), PersistentDataType.STRING);
        if (storedType == null || storedType.isEmpty()) return;
        TowerType towerType;
        try {
            towerType = TowerType.valueOf(storedType);
        } catch (IllegalArgumentException e) {
            return;
        }
        Integer storedLevel = meta.getPersistentDataContainer().get(new NamespacedKey(CustomConfig.getPlugin(), "Level"), PersistentDataType.INTEGER);
        Integer storedPrestige = meta.getPersistentDataContainer().get(new NamespacedKey(CustomConfig.getPlugin(), "Prestige"), PersistentDataType.INTEGER);
        int level = storedLevel != null ? storedLevel : 1;
        int prestige = storedPrestige != null ? storedPrestige : 0;
        Component towerName = meta.displayName();

        Block targetBlock = player.getTargetBlockExact(30);
        if (targetBlock == null) {
            player.sendMessage(Lang.c(player, "inv.place.shortcut_invalid"));
            return;
        }
        Location targetLocation = targetBlock.getLocation();
        if (twPlayer.getTrack().isBlockOccupiedByTower(targetLocation)) {
            twPlayer.openTowerMenu(targetLocation);
            return;
        }
        if (targetBlock.getType() != twPlayer.getGame().getTowerPlaceMaterial()
                || !twPlayer.getTrack().isLocationInsideTrackBounds(targetLocation)) {
            player.sendMessage(Lang.c(player, "inv.place.shortcut_invalid"));
            return;
        }
        twPlayer.placeTowerAt(towerType, level, prestige, towerName, targetLocation);
    }
}
