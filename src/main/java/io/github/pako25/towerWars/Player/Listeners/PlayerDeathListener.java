package io.github.pako25.towerWars.Player.Listeners;

import io.github.pako25.towerWars.Arena.Track;
import io.github.pako25.towerWars.Player.TWPlayer;
import io.github.pako25.towerWars.lang.Lang;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.plugin.Plugin;

/**
 * Keeps TowerWars players' items and game state when they die during a match.
 *
 * <p>Outside a game ({@link TWPlayer#isInGame()} false) nothing is touched, so
 * vanilla death/respawn behaviour is preserved.</p>
 *
 * <p>In game: the death drops and dropped experience are suppressed and the
 * inventory/level are kept; on respawn the player is placed at their lane's
 * spawn (same offset as {@code TWPlayer.gameStart}) and, one tick later, the
 * game state is restored: full health/hunger/saturation, invulnerable,
 * adventure mode and flight enabled.</p>
 *
 * <p>Integration: register with
 * {@code plugin.getServer().getPluginManager().registerEvents(new PlayerDeathListener(), plugin)}
 * inside {@code TowerWars.registerEvents()}.</p>
 */
public class PlayerDeathListener implements Listener {

    private static final String LANG_RESPAWN = "features.death.respawn";

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlayerDeath(PlayerDeathEvent event) {
        Player player = event.getEntity();
        TWPlayer twPlayer = TWPlayer.getTWPlayer(player.getUniqueId());
        if (twPlayer == null || !twPlayer.isInGame()) return;

        // Keep the whole inventory and experience level; drop nothing.
        event.setKeepInventory(true);
        event.setKeepLevel(true);
        event.setDroppedExp(0);
        event.getDrops().clear();
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlayerRespawn(PlayerRespawnEvent event) {
        Player player = event.getPlayer();
        TWPlayer twPlayer = TWPlayer.getTWPlayer(player.getUniqueId());
        if (twPlayer == null || !twPlayer.isInGame()) return;

        Track track = twPlayer.getTrack();
        if (track == null) return;
        Location trackSpawn = track.getTrackSpawn();
        if (trackSpawn == null || trackSpawn.getWorld() == null) return;

        Plugin plugin = track.getPlugin();
        if (plugin == null) return;

        event.setRespawnLocation(trackSpawn.clone().add(0, 2, 0));

        // One tick after respawn the player is actually online in the world, so
        // flight/health/gamemode can be applied reliably.
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> restoreAfterRespawn(player, track), 1L);
    }

    private void restoreAfterRespawn(Player player, Track track) {
        if (player == null || !player.isOnline()) return;
        // The match may have ended (or the player left) during that tick; do not
        // re-apply game state to a player who is no longer in this game.
        TWPlayer current = TWPlayer.getTWPlayer(player.getUniqueId());
        if (current == null || !current.isInGame() || current.getTrack() != track) return;

        player.setFireTicks(0);
        player.setFallDistance(0F);
        player.setHealth(20.0);
        player.setFoodLevel(20);
        player.setSaturation(20F);
        player.setInvulnerable(true);
        player.setAllowFlight(true);
        player.setFlying(true);
        player.setGameMode(GameMode.ADVENTURE);
        player.sendMessage(Lang.c(player, LANG_RESPAWN));
    }
}
