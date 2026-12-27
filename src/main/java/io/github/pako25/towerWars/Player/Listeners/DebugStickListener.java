package io.github.pako25.towerWars.Player.Listeners;

import io.github.pako25.towerWars.config.CustomConfig;

import io.github.pako25.towerWars.Arena.Track;
import io.github.pako25.towerWars.lang.Lang;
import io.github.pako25.towerWars.Player.TWPlayer;
import io.github.pako25.towerWars.Tower.Tower;
import io.github.pako25.towerWars.util.ItemIdentity;
import net.kyori.adventure.text.Component;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.RayTraceResult;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class DebugStickListener implements Listener {
    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onPlayerRightClick(PlayerInteractEvent event) {
        Player player = event.getPlayer();
        if (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) return;

        ItemStack item = player.getInventory().getItemInMainHand();

        if (item.getType() != Material.STICK) return;
        if (!ItemIdentity.is(item, CustomConfig.getPlugin(), ItemIdentity.DEBUG_STICK)) return;

        TWPlayer twPlayer = TWPlayer.getTWPlayer(player.getUniqueId());
        if (twPlayer == null || !twPlayer.isInGame()) return;
        event.setCancelled(true);

        RayTraceResult result = player.getWorld().rayTraceEntities(player.getEyeLocation(), player.getEyeLocation().getDirection(), 30, entity -> !entity.equals(player));
        if (result == null) {
            player.sendMessage(Lang.c(player, "misc.debug.no_entity_hit"));
            checkBlock(twPlayer);
            return;
        }
        Entity target = result.getHitEntity();
        boolean found = false;

        if (target instanceof Mob mob) {
            Map<UUID, TWPlayer> allPlayers = TWPlayer.debugGetTWPlayerMap();
            // Set: in team mode both members share one track, so the same tower
            // would otherwise be listed (and reported) twice.
            Set<Tower> allTowers = new LinkedHashSet<>();
            for (TWPlayer oneTwPlayer : allPlayers.values()) {
                if (oneTwPlayer.isInGame() && oneTwPlayer.getTrack() != null) {
                    allTowers.addAll(oneTwPlayer.getTrack().getTowers().values());
                }
            }
            for (Tower tower : allTowers) {
                if (tower.isEntityInTower(mob)) {
                    found = true;
                    player.sendMessage(Lang.c(player, "misc.debug.entity_belongs", tower));
                    if (tower instanceof io.github.pako25.towerWars.content.tower.DebugInfoTower debugTower) {
                        twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "misc.debug.tesla_extra", debugTower.debugInfo()));
                    }
                }
            }
        }
        if (!found) {
            player.sendMessage(Lang.c(player, "misc.debug.entity_not_tower"));
            if (target instanceof Mob mob) {
                String mobStatus = mob + "{" +
                        "dead=" + mob.isDead() +
                        ", invisible=" + mob.isInvisible() +
                        ", ticking=" + mob.isTicking() +
                        ", empty(!haspassanger)=" + mob.isEmpty() +
                        ", location=" + mob.getLocation() +
                        ", valid=" + mob.isValid() +
                        '}';
                player.sendMessage(Component.text(mobStatus));
            }
        }
    }

    private void checkBlock(TWPlayer twPlayer) {
        Block targetBlock = twPlayer.getPlayer().getTargetBlockExact(50);
        if (targetBlock == null || targetBlock.getType() != Material.GRASS_BLOCK) return;
        Location targetLocation = targetBlock.getLocation();

        Map<UUID, TWPlayer> allPlayers = TWPlayer.debugGetTWPlayerMap();
        Set<Track> allTracks = new LinkedHashSet<>();
        for (TWPlayer oneTwPlayer : allPlayers.values()) {
            if (oneTwPlayer.isInGame()) {
                allTracks.add(oneTwPlayer.getTrack());
            }
        }

        boolean found = false;
        for (Track track : allTracks) {
            if (track.isLocationInsideTrackBounds(targetLocation)) {
                if (track.isBlockOccupiedByTower(targetLocation)) {
                    found = true;
                    Tower tower = track.getTowers().get(targetLocation);
                    twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "misc.debug.block_belongs", tower.toString()));
                    if (tower instanceof io.github.pako25.towerWars.content.tower.DebugInfoTower debugTower) {
                        twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "misc.debug.tesla_extra", debugTower.debugInfo()));
                    }
                }
            }
        }

        if (!found) {
            twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "misc.debug.block_not_tower"));
        }
    }
}
