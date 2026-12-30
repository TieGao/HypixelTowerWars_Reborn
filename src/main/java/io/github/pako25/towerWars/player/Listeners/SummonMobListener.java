package io.github.pako25.towerWars.player.Listeners;

import io.github.pako25.towerWars.config.CustomConfig;

import io.github.pako25.towerWars.player.TWPlayer;
import io.github.pako25.towerWars.util.ItemIdentity;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;

public class SummonMobListener implements Listener {

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = false)
    public void onPlayerRightClick(PlayerInteractEvent event) {
        if (!TwInteractRules.isMainHandRightClick(event)) return;

        Player player = event.getPlayer();
        ItemStack item = event.getItem();

        if (item == null || item.getType() != Material.NETHER_STAR) return;
        if (!ItemIdentity.is(item, CustomConfig.getPlugin(), ItemIdentity.SUMMON_MOB)) return;

        TwInteractRules.denyVanillaUse(event);
        TWPlayer twPlayer = TWPlayer.getTWPlayer(player.getUniqueId());
        if (twPlayer == null || !ListenerGuards.isInGame(twPlayer)) return;
        twPlayer.openSummonMobInventory();
    }
}
