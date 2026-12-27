package io.github.pako25.towerWars.GameManagment;

import io.github.pako25.towerWars.Player.TWPlayer;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;

/**
 * Handles the coloured-wool team selector during preparation.
 */
public final class PreparationListener implements Listener {

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPlayerInteract(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        if (event.getHand() != EquipmentSlot.HAND) return;
        Block clicked = event.getClickedBlock();
        if (clicked == null) return;
        Player player = event.getPlayer();
        TWPlayer twPlayer = TWPlayer.getTWPlayer(player.getUniqueId());
        if (twPlayer == null || !twPlayer.isPreparing()) return;
        Game game = twPlayer.getGame();
        if (game == null || !game.isPreparing()) return;
        int lane = game.getPreparationTeamAt(clicked);
        if (lane < 0) return;
        event.setCancelled(true);
        game.selectTeam(twPlayer, lane);
    }
}
