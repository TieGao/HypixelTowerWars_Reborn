package io.github.pako25.towerWars.Player.Listeners;

import io.github.pako25.towerWars.config.CustomConfig;

import io.github.pako25.towerWars.GameManagment.GameManager;
import io.github.pako25.towerWars.GameManagment.Game;
import io.github.pako25.towerWars.GameManagment.PlayerStats;
import io.github.pako25.towerWars.lang.Lang;
import io.github.pako25.towerWars.Player.Inventories.StatsInventory;
import io.github.pako25.towerWars.Player.TWPlayer;
import io.github.pako25.towerWars.Skill.SkillManager;
import io.github.pako25.towerWars.util.ItemIdentity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;

public class LobbyItemClickListener implements Listener {
    private final GameManager gameManager;
    private final SkillManager skillManager;

    public LobbyItemClickListener(GameManager gameManager, SkillManager skillManager) {
        this.gameManager = gameManager;
        this.skillManager = skillManager;
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onPlayerRightClick(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) {
            return;
        }

        Player player = event.getPlayer();
        ItemStack item = player.getInventory().getItemInMainHand();
        TWPlayer twPlayer = TWPlayer.getTWPlayer(player.getUniqueId());
        if (twPlayer == null || (!twPlayer.isInLobby() && !twPlayer.isPreparing())) return;

        if (ItemIdentity.is(item, CustomConfig.getPlugin(), ItemIdentity.LOBBY_LEAVE)) {
            event.setCancelled(true);
            gameManager.leaveQueue(twPlayer);
        }
        if (ItemIdentity.is(item, CustomConfig.getPlugin(), ItemIdentity.LOBBY_STATS)) {
            event.setCancelled(true);
            if (PlayerStats.trackingEnabled) {
                player.openInventory(new StatsInventory(twPlayer).getInventory());
            } else {
                player.sendMessage(Lang.c(player, "misc.lobby.stats_disabled"));
            }
        }
        if (ItemIdentity.is(item, CustomConfig.getPlugin(), ItemIdentity.PREPARATION_SKILL)) {
            // Clicking a team wool must select the team even while the skill
            // selector book is held in the main hand.
            if (twPlayer.isPreparing() && event.getClickedBlock() != null) {
                Game game = twPlayer.getGame();
                if (game != null && game.getPreparationTeamAt(event.getClickedBlock()) >= 0) return;
            }
            event.setCancelled(true);
            skillManager.openMenu(twPlayer);
        }
    }
}
