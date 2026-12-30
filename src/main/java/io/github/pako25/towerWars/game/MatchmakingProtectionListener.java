package io.github.pako25.towerWars.game;

import io.github.pako25.towerWars.player.TWPlayer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;

/**
 * Protects players while they wait in a map's matchmaking room (QUEUED) or
 * during the pre-match preparation phase. Once a leased player leaves a Core
 * lobby world ArcadeCore clears its lobby buffs/protection, so the game has
 * to keep the waiting room safe on its own (fall, fire, void, PvP, ...).
 */
public final class MatchmakingProtectionListener implements Listener {

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onEntityDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        // Keep administrative /kill working for cleanup.
        if (event.getCause() == EntityDamageEvent.DamageCause.KILL) return;
        TWPlayer twPlayer = TWPlayer.getTWPlayer(player.getUniqueId());
        if (twPlayer == null) return;
        if (twPlayer.isInLobby() || twPlayer.isPreparing()) {
            event.setCancelled(true);
        }
    }
}
