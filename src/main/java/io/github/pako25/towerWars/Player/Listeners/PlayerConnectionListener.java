package io.github.pako25.towerWars.Player.Listeners;

import io.github.pako25.towerWars.Editor.ArenaEditor;
import io.github.pako25.towerWars.GameManagment.AutoSummonManager;
import io.github.pako25.towerWars.GameManagment.GameManager;
import io.github.pako25.towerWars.Player.TWPlayer;
import io.github.pako25.towerWars.Skill.SkillManager;
import io.github.pako25.towerWars.application.match.ReconnectGraceService;
import io.github.pako25.towerWars.application.party.PartyManager;
import io.github.pako25.towerWars.application.session.PlayerSessionService;
import io.github.pako25.towerWars.domain.session.SessionState;
import io.github.pako25.towerWars.config.CustomConfig;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.UUID;

/**
 * The single entry point for player connection and disconnection lifecycle.
 *
 * <p>Quit handling runs in a fixed order so editor drafts, match grace,
 * spectator links, party seats and session registry cannot race with each
 * other:</p>
 * <ol>
 *   <li>Discard an open editor draft (never auto-save on quit).</li>
 *   <li>Run {@link TWPlayer#leaveServer()} (reconnect grace / forfeit / lobby / spectator).</li>
 *   <li>Notify {@link PartyManager} with the resulting grace state so a party
 *       seat survives a reconnect and is released only on grace expiry.</li>
 *   <li>Remove the session entry unless it is still inside reconnect grace.</li>
 * </ol>
 */
public final class PlayerConnectionListener implements Listener {

    private final GameManager gameManager;
    private final SkillManager skillManager;
    private final AutoSummonManager autoSummonManager;
    private final ReconnectGraceService reconnectGraceService;
    private final PartyManager partyManager;
    private final PlayerSessionService<TWPlayer, ?> sessionService;

    public PlayerConnectionListener(GameManager gameManager, SkillManager skillManager,
                                    AutoSummonManager autoSummonManager,
                                    ReconnectGraceService reconnectGraceService,
                                    PartyManager partyManager,
                                    PlayerSessionService<TWPlayer, ?> sessionService) {
        this.gameManager = gameManager;
        this.skillManager = skillManager;
        this.autoSummonManager = autoSummonManager;
        this.reconnectGraceService = reconnectGraceService;
        this.partyManager = partyManager;
        this.sessionService = sessionService;
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        TWPlayer existing = sessionService.get(player.getUniqueId());
        // A mid-match disconnect inside the shared grace window keeps its
        // TWPlayer in place; reattach the new Player object instead of creating
        // a fresh lobby state. Expired records return false and fall through.
        if (existing != null && existing.restoreAfterReconnect(player)) return;
        TWPlayer.newTWPlayer(player, CustomConfig.getPlugin(), gameManager, skillManager,
                autoSummonManager, reconnectGraceService, partyManager);
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onPlayerQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        UUID uuid = player.getUniqueId();
        TWPlayer twPlayer = sessionService.get(uuid);
        if (twPlayer == null) {
            // Players without a TWPlayer session (e.g. joined before plugin
            // enable) can still hold party seats or pending invites.
            partyManager.onPlayerDisconnect(uuid, player.getName(), false);
            return;
        }
        try {
            // 1. Editor drafts are discarded before any session teardown.
            if (twPlayer.state() == SessionState.EDITING) {
                try {
                    ArenaEditor.discardOnQuit(twPlayer);
                } catch (RuntimeException ex) {
                    CustomConfig.getPlugin().getLogger().warning(
                            "Editor quit discard failed for " + player.getName() + ": " + ex);
                }
            }
            // 2. Shared match / spectator / queue teardown.
            try {
                twPlayer.leaveServer();
            } catch (RuntimeException ex) {
                CustomConfig.getPlugin().getLogger().warning(
                        "Session quit cleanup failed for " + player.getName() + ": " + ex);
            }
        } finally {
            try {
                // 3. Party decision follows the resulting grace state; invites
                //    are always cleared, but the party seat is kept during grace.
                partyManager.onPlayerDisconnect(uuid, player.getName(), twPlayer.isReconnecting());
            } finally {
                // 4. Only grace records remain registered; everyone else is
                //    removed even if a teardown step threw.
                if (!twPlayer.isReconnecting()) {
                    sessionService.remove(uuid, twPlayer);
                }
            }
        }
    }
}
