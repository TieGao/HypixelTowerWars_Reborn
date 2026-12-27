package io.github.pako25.towerWars.Editor;

import io.github.pako25.towerWars.Player.TWPlayer;
import io.github.pako25.towerWars.config.CustomConfig;
import io.github.pako25.towerWars.lang.Lang;
import io.github.pako25.towerWars.util.ItemIdentity;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.List;

public class EditorClickListener implements Listener {
    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onPlayerLeftClick(PlayerInteractEvent event) {
        if (event.getAction() != Action.LEFT_CLICK_BLOCK && event.getAction() != Action.LEFT_CLICK_AIR) {
            return;
        }

        Player player = event.getPlayer();
        ItemStack item = player.getInventory().getItemInMainHand();
        TWPlayer twPlayer = TWPlayer.getTWPlayer(player.getUniqueId());
        if (twPlayer == null || !twPlayer.isInEditor()) return;
        ArenaEditor arenaEditor = twPlayer.getActiveArenaEditor();
        if (arenaEditor == null) return;
        event.setCancelled(true);

        switch (item.getType()) {
            case STICK:
                if (event.getClickedBlock() == null) return;
                if (arenaEditor.getTrackSpawns().size() >= arenaEditor.getAvailableColors().size()) {
                    player.sendMessage(Lang.c(player, "editor.track_spawns.all_set"));
                    arenaEditor.giveDefaultInventory();
                    arenaEditor.showEditorOptions();
                    return;
                }
                arenaEditor.addNewTrackSpawn(event.getClickedBlock().getLocation());
                break;
            case OAK_FENCE:
                if (event.getClickedBlock() == null) return;
                if (arenaEditor.getTrackBoundsLength() >= 4) {
                    player.sendMessage(Lang.c(player, "editor.track_bounds.all_set"));
                    arenaEditor.giveDefaultInventory();
                    arenaEditor.showEditorOptions();
                    return;
                }
                arenaEditor.addNewTrackBound(event.getClickedBlock().getLocation());
                break;
            case REPEATER:
                arenaEditor.changeSelectedPathIndex();
                remakeRepeater(item, arenaEditor, player);
                break;
            case RAIL:
                if (event.getClickedBlock() == null) return;
                arenaEditor.addNewWaypoint(event.getClickedBlock().getLocation().clone().add(0, 1, 0));
                remakeRepeater(findPathSelector(player), arenaEditor, player);
                break;
            case CLOCK:
                if (twPlayer.getPlayer().isConversing()) {
                    twPlayer.getPlayer().sendMessage(Lang.c(player, "editor.material.answer_first"));
                    return;
                }
                ArenaEditor.saveInstanceByPlayer(twPlayer);
                break;
        }
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onPlayerRightClick(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) {
            return;
        }

        Player player = event.getPlayer();
        ItemStack item = player.getInventory().getItemInMainHand();
        TWPlayer twPlayer = TWPlayer.getTWPlayer(player.getUniqueId());
        if (twPlayer == null || !twPlayer.isInEditor()) return;
        ArenaEditor arenaEditor = twPlayer.getActiveArenaEditor();
        if (arenaEditor == null) return;

        // The editor's own instruction book must open like a normal book. Leave
        // the event untouched for it instead of cancelling and un-cancelling,
        // so a protection plugin's cancellation is never overwritten with
        // setCancelled(false). Any other item is still consumed by the editor.
        if (item.getType() == Material.WRITTEN_BOOK && isEditorInstructionsBook(item)) {
            return;
        }
        event.setCancelled(true);

        switch (item.getType()) {
            case COMPASS:
                arenaEditor.showEditorOptions();
                break;
            case STICK:
                if (event.getClickedBlock() == null) return;
                Location removedTrackSpawn = arenaEditor.removeTrackSpawn(event.getClickedBlock().getLocation());
                if (removedTrackSpawn != null) {
                    twPlayer.getPlayer().sendMessage(Lang.c(player, "editor.track_spawns.removed_one", removedTrackSpawn.toVector()));
                }
                break;
            case OAK_FENCE:
                if (event.getClickedBlock() == null) return;
                Vector removedTrackBound = arenaEditor.removeTrackBound(event.getClickedBlock().getLocation());
                if (removedTrackBound != null) {
                    twPlayer.getPlayer().sendMessage(Lang.c(player, "editor.track_bounds.removed_one", removedTrackBound));
                }
                break;
            case REPEATER:
                arenaEditor.removeSelectedPath();
                remakeRepeater(item, arenaEditor, player);
                break;
            case RAIL:
                if (event.getClickedBlock() == null) return;
                arenaEditor.removeWaypoint(event.getClickedBlock().getLocation().clone().add(0, 1, 0));
                remakeRepeater(findPathSelector(player), arenaEditor, player);
                break;
            case CLOCK:
                if (twPlayer.getPlayer().isConversing()) {
                    twPlayer.getPlayer().sendMessage(Lang.c(player, "editor.material.answer_first"));
                    return;
                }
                if (!player.isSneaking()) {
                    player.sendMessage(Lang.c(player, "editor.arena.discard_hint"));
                    return;
                }
                ArenaEditor.discardInstanceByPlayer(twPlayer);
                break;
        }
    }

    private void remakeRepeater(ItemStack repeater, ArenaEditor arenaEditor, Player player) {
        if (repeater == null) return;
        ItemMeta repeaterMeta = repeater.getItemMeta();
        List<Component> repeaterMetaLoreComponents = new ArrayList<>(Lang.list(player, "editor.item.path_selection.lore"));
        int pathCount = 0;
        for (List<Vector> path : arenaEditor.getPaths()) {
            NamedTextColor pathColorInLore = pathCount == arenaEditor.getSelectedPathIndex() ? NamedTextColor.YELLOW : NamedTextColor.GRAY;
            repeaterMetaLoreComponents.add(Lang.c(player,
                    pathCount == arenaEditor.getSelectedPathIndex() ? "editor.path.entry_selected" : "editor.path.entry",
                    Component.text(pathCount, pathColorInLore),
                    Component.text(path.size(), pathColorInLore)));
            pathCount++;
        }
        repeaterMeta.lore(repeaterMetaLoreComponents);
        repeater.setItemMeta(repeaterMeta);
    }

    /** Locates the path selector by material instead of assuming hotbar slot 1. */
    private ItemStack findPathSelector(Player player) {
        ItemStack[] contents = player.getInventory().getContents();
        for (int slot = 0; slot < contents.length; slot++) {
            ItemStack stack = contents[slot];
            if (stack != null && stack.getType() == Material.REPEATER) {
                return player.getInventory().getItem(slot);
            }
        }
        return null;
    }

    private boolean isEditorInstructionsBook(ItemStack item) {
        return item != null && item.getType() == Material.WRITTEN_BOOK
                && ItemIdentity.is(item, CustomConfig.getPlugin(), ItemIdentity.EDITOR_BOOK);
    }
}
