package io.github.pako25.towerWars.player.Listeners;

import io.github.pako25.towerWars.config.CustomConfig;

import io.github.pako25.towerWars.player.TWPlayer;
import io.github.pako25.towerWars.tower.Tower;
import io.github.pako25.towerWars.util.ItemIdentity;
import org.bukkit.Material;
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
import org.bukkit.util.RayTraceResult;

public class UpgradeTowerListener implements Listener {
    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = false)
    public void onPlayerRightClick(PlayerInteractEvent event) {
        Player player = event.getPlayer();
        if (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        if (event.getHand() != EquipmentSlot.HAND) return;

        ItemStack item = event.getItem();

        if (item == null || item.getType() != Material.EXPERIENCE_BOTTLE) return;
        if (!ItemIdentity.is(item, CustomConfig.getPlugin(), ItemIdentity.UPGRADE_TOWER)) return;

        // Deny vanilla throwing BEFORE any session guard can return: the bottle must never leave the hand.
        TwInteractRules.denyVanillaUse(event);

        TWPlayer twPlayer = TWPlayer.getTWPlayer(player.getUniqueId());
        if (twPlayer == null || !twPlayer.isInGame() || twPlayer.getTrack() == null) return;

        RayTraceResult result = player.getWorld().rayTraceEntities(player.getEyeLocation(), player.getEyeLocation().getDirection(), 30, entity -> entity != player);
        if (result == null) return;
        Entity target = result.getHitEntity();

        if (target instanceof Mob mob) {
            for (Tower tower : twPlayer.getTrack().getTowers().values()) {
                if (tower.isEntityInTower(mob)) {
                    tower.upgradeFromDistance(twPlayer);
                    break;
                }
            }
        }
    }
}
