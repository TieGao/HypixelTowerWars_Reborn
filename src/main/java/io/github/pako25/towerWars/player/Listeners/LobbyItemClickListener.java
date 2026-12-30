package io.github.pako25.towerWars.player.Listeners;

import io.github.pako25.towerWars.config.CustomConfig;

import io.github.pako25.towerWars.game.GameManager;
import io.github.pako25.towerWars.game.Game;
import io.github.pako25.towerWars.game.PlayerStats;
import io.github.pako25.towerWars.lang.Lang;
import io.github.pako25.towerWars.player.Inventories.StatsInventory;
import io.github.pako25.towerWars.player.TWPlayer;
import io.github.pako25.towerWars.skill.SkillManager;
import io.github.pako25.towerWars.util.ItemIdentity;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

public class LobbyItemClickListener implements Listener {
    private final GameManager gameManager;
    private final SkillManager skillManager;

    public LobbyItemClickListener(GameManager gameManager, SkillManager skillManager) {
        this.gameManager = gameManager;
        this.skillManager = skillManager;
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = false)
    public void onPlayerRightClick(PlayerInteractEvent event) {
        if (!TwInteractRules.isMainHandRightClick(event)) return;
        JavaPlugin plugin = CustomConfig.getPlugin();
        if (plugin == null) return;

        Player player = event.getPlayer();
        ItemStack item = event.getItem();
        String itemId = ItemIdentity.idOf(item, plugin);
        TWPlayer twPlayer = TWPlayer.getTWPlayer(player.getUniqueId());
        if (twPlayer == null) return;

        TwInteractRules.LobbyAction action = TwInteractRules.lobbyAction(
                itemId, twPlayer.isInLobby(), twPlayer.isPreparing());
        if (action == TwInteractRules.LobbyAction.NONE) return;

        if (action == TwInteractRules.LobbyAction.OPEN_SKILL_MENU) {
            // Clicking a team wool must select the team even while the skill
            // selector book is held in the main hand. Leave the event untouched
            // so PreparationListener (HIGHEST, ignoreCancelled = true) can run.
            Block clickedBlock = event.getClickedBlock();
            int teamLane = -1;
            if (twPlayer.isPreparing() && clickedBlock != null) {
                Game game = twPlayer.getGame();
                if (game != null) teamLane = game.getPreparationTeamAt(clickedBlock);
            }
            if (TwInteractRules.shouldLeaveForTeamWool(
                    twPlayer.isPreparing(), clickedBlock != null, teamLane)) {
                return;
            }
        }

        TwInteractRules.denyVanillaUse(event);
        switch (action) {
            case LEAVE_QUEUE -> gameManager.leaveQueue(twPlayer);
            case OPEN_STATS -> {
                if (PlayerStats.trackingEnabled) {
                    player.openInventory(new StatsInventory(twPlayer).getInventory());
                } else {
                    player.sendMessage(Lang.c(player, "misc.lobby.stats_disabled"));
                }
            }
            case OPEN_SKILL_MENU -> skillManager.openMenu(twPlayer);
            default -> { }
        }
    }
}
