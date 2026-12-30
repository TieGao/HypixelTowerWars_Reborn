package io.github.pako25.towerWars.game;

import io.github.pako25.towerWars.config.CustomConfig;
import io.github.pako25.towerWars.player.Listeners.TwInteractRules;
import io.github.pako25.towerWars.player.TWPlayer;
import io.github.pako25.towerWars.util.ItemIdentity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Handles the inventory-based coloured-wool team selector during preparation.
 *
 * <p>Players choose a team by right-clicking a wool item in the world or
 * clicking it inside their inventory (hotbar slots 1-6). No selector blocks
 * or sky preparation platform are used anymore.</p>
 */
public final class PreparationListener implements Listener {

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onPlayerInteract(PlayerInteractEvent event) {
        if (!TwInteractRules.isMainHandRightClick(event)) return;
        JavaPlugin plugin = CustomConfig.getPlugin();
        if (plugin == null) return;
        ItemStack item = event.getItem();
        if (!ItemIdentity.is(item, plugin, ItemIdentity.PREPARATION_TEAM)) return;
        Player player = event.getPlayer();
        TWPlayer twPlayer = TWPlayer.getTWPlayer(player.getUniqueId());
        if (twPlayer == null || !twPlayer.isPreparing()) return;
        Game game = twPlayer.getGame();
        if (game == null || !game.isPreparing()) return;
        int lane = ItemIdentity.teamLaneOf(item, plugin);
        if (lane < 0) return;
        // Air right-clicks arrive pre-cancelled; deny both vanilla use flags so
        // the wool can neither be placed as a block nor consumed.
        TwInteractRules.denyVanillaUse(event);
        game.selectTeam(twPlayer, lane);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        JavaPlugin plugin = CustomConfig.getPlugin();
        if (plugin == null) return;
        boolean currentTeamWool = ItemIdentity.is(event.getCurrentItem(), plugin, ItemIdentity.PREPARATION_TEAM);
        boolean cursorTeamWool = ItemIdentity.is(event.getCursor(), plugin, ItemIdentity.PREPARATION_TEAM);
        if (!currentTeamWool && !cursorTeamWool) return;
        TWPlayer twPlayer = TWPlayer.getTWPlayer(player.getUniqueId());
        if (twPlayer == null || !twPlayer.isPreparing()) return;
        // Never let the team selector wool leave its hotbar slot or enter a crafting grid.
        event.setCancelled(true);
        if (!currentTeamWool) return;
        Game game = twPlayer.getGame();
        if (game == null || !game.isPreparing()) return;
        int lane = ItemIdentity.teamLaneOf(event.getCurrentItem(), plugin);
        if (lane < 0) return;
        game.selectTeam(twPlayer, lane);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onInventoryDrag(InventoryDragEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        JavaPlugin plugin = CustomConfig.getPlugin();
        if (plugin == null) return;
        boolean touchesTeamWool = ItemIdentity.is(event.getOldCursor(), plugin, ItemIdentity.PREPARATION_TEAM);
        if (!touchesTeamWool) {
            for (ItemStack stack : event.getNewItems().values()) {
                if (ItemIdentity.is(stack, plugin, ItemIdentity.PREPARATION_TEAM)) {
                    touchesTeamWool = true;
                    break;
                }
            }
        }
        if (!touchesTeamWool) return;
        TWPlayer twPlayer = TWPlayer.getTWPlayer(player.getUniqueId());
        if (twPlayer == null || !twPlayer.isPreparing()) return;
        event.setCancelled(true);
    }
}
