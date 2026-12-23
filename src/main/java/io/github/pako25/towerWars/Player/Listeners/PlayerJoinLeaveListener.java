package io.github.pako25.towerWars.Player.Listeners;

import io.github.pako25.towerWars.Player.TWPlayer;
import io.github.pako25.towerWars.TowerWars;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

public class PlayerJoinLeaveListener implements Listener {


    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        TWPlayer existing = TWPlayer.getTWPlayer(player.getUniqueId());
        // A mid-match disconnect inside the grace window keeps its TWPlayer in
        // place; reattach the new Player object instead of creating a fresh
        // lobby state. Expired records return false and fall through.
        if (existing != null && existing.restoreAfterReconnect(player)) return;
        TWPlayer.newTWPlayer(player, TowerWars.getPlugin());
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        TWPlayer twPlayer = TWPlayer.getTWPlayer(event.getPlayer().getUniqueId());
        if (twPlayer == null) return;
        twPlayer.leaveServer();
        // Active-match disconnects keep their TWPlayer for the reconnect grace;
        // everyone else (lobby, preparing, spectator, grace disabled) is
        // removed immediately as before.
        if (!twPlayer.isReconnecting()) {
            TWPlayer.removePlayer(event.getPlayer().getUniqueId(), twPlayer);
        }
    }
}
