package io.github.pako25.towerWars.application.lobby;

import io.github.arcadecore.api.ArcadeGame;
import io.github.arcadecore.api.GameJoinRequest;
import io.github.arcadecore.api.JoinResult;
import io.github.arcadecore.api.JoinSource;
import io.github.arcadecore.api.PlayerLease;
import io.github.arcadecore.api.ReconnectDecision;
import io.github.pako25.towerWars.application.match.MatchService;
import io.github.pako25.towerWars.application.match.ReconnectGraceService;
import io.github.pako25.towerWars.application.session.PlayerSessionService;
import io.github.pako25.towerWars.bootstrap.PluginContext;
import io.github.pako25.towerWars.config.CustomConfig;
import io.github.pako25.towerWars.domain.match.JoinOutcome;
import io.github.pako25.towerWars.game.AutoSummonManager;
import io.github.pako25.towerWars.game.GameManager;
import io.github.pako25.towerWars.lang.Lang;
import io.github.pako25.towerWars.player.Commands.JoinGame;
import io.github.pako25.towerWars.player.TWPlayer;
import io.github.pako25.towerWars.skill.SkillManager;
import io.github.pako25.towerWars.team.TeamMode;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.UUID;

/**
 * ArcadeCore {@link ArcadeGame} registration for TowerWars.
 *
 * <p>ArcadeCore owns the shared lobby (world, HUD, items, protection, buffs),
 * the shared party commands and the global join/quit routing. TowerWars only
 * reacts to Core's callbacks here:</p>
 * <ul>
 *   <li>{@link #requestJoin(GameJoinRequest)} forwards {@code /party join towerwars ...}
 *       and the lobby selector to TowerWars' own {@link MatchService}.</li>
 *   <li>{@link #onLobbyJoin(Player)} creates the lobby-side {@link TWPlayer}
 *       session used by TowerWars commands.</li>
 *   <li>{@link #onLobbyQuit(UUID)} discards that idle session.</li>
 *   <li>{@link #onPlayerQuit(UUID, PlayerLease)} runs the existing
 *       match/disconnect handling (which may start TowerWars' reconnect grace
 *       and keep the Core lease).</li>
 *   <li>{@link #onPlayerReconnect(Player, PlayerLease)} restores an in-match
 *       player inside the grace window.</li>
 * </ul>
 */
public final class TowerWarsArcadeGame implements ArcadeGame {

    private final GameManager gameManager;
    private final SkillManager skillManager;
    private final AutoSummonManager autoSummonManager;
    private final ReconnectGraceService reconnectGraceService;
    private final PlayerSessionService<TWPlayer, Object> sessionService;
    private final MatchService matchService;
    private volatile boolean registered;

    public TowerWarsArcadeGame(GameManager gameManager, SkillManager skillManager,
                               AutoSummonManager autoSummonManager,
                               ReconnectGraceService reconnectGraceService,
                               PlayerSessionService<TWPlayer, Object> sessionService,
                               MatchService matchService) {
        this.gameManager = gameManager;
        this.skillManager = skillManager;
        this.autoSummonManager = autoSummonManager;
        this.reconnectGraceService = reconnectGraceService;
        this.sessionService = sessionService;
        this.matchService = matchService;
    }

    /** Marks the registration as live (called right after Core accepted it). */
    public void markRegistered(boolean value) {
        this.registered = value;
    }

    @Override
    public String id() {
        return ArcadeGateway.GAME_ID;
    }

    @Override
    public Component displayName() {
        return Component.text("TowerWars", NamedTextColor.GOLD);
    }

    @Override
    public boolean available() {
        if (!registered) return false;
        for (String arena : gameManager.getAllArenas()) {
            if (gameManager.isArenaEnabled(arena) && gameManager.isArenaFree(arena)) return true;
        }
        return false;
    }

    @Override
    public JoinResult requestJoin(GameJoinRequest request) {
        Player player = Bukkit.getPlayer(request.requesterId());
        if (player == null || !player.isOnline()) {
            return JoinResult.rejected(Component.text("Player is offline.", NamedTextColor.RED));
        }
        TWPlayer twPlayer = TWPlayer.getOrCreate(player);
        if (twPlayer == null) {
            return JoinResult.rejected(Lang.c(player, "common.error"));
        }

        List<String> args = request.args();
        String arena;
        if (args.isEmpty()) {
            List<String> available = gameManager.getAvailableArenas();
            if (available.isEmpty()) {
                return JoinResult.rejected(Lang.c(player, "arcade.join.no_arena"));
            }
            arena = available.get(0);
        } else {
            arena = args.get(0);
        }

        TeamMode mode;
        if (args.size() >= 2) {
            mode = TeamMode.parse(args.get(1));
            if (mode == null) {
                return JoinResult.rejected(Lang.c(player, "teams.invalid_mode", args.get(1)));
            }
        } else {
            mode = null;
        }

        io.github.pako25.towerWars.domain.match.JoinSource source = request.source() == JoinSource.PARTY_COMMAND
                ? io.github.pako25.towerWars.domain.match.JoinSource.PARTY
                : io.github.pako25.towerWars.domain.match.JoinSource.COMMAND;
        JoinOutcome outcome = matchService.join(request.party(), twPlayer, source, arena, mode);
        if (outcome.isSuccess()) {
            TeamMode effective = mode != null ? mode
                    : (request.party().inParty() ? TeamMode.TEAM : gameManager.resolveDefaultMode());
            Component modeName = Lang.c(player, effective == TeamMode.TEAM ? "teams.mode_team" : "teams.mode_solo");
            return JoinResult.accepted(Lang.c(player, "arcade.join.queued", arena, modeName));
        }
        return JoinResult.rejected(JoinGame.failureText(player, outcome, arena, matchService));
    }

    // ------------------------------------------------------------------
    // Lobby session callbacks (Core owns the global join/quit listeners)
    // ------------------------------------------------------------------

    @Override
    public void onLobbyJoin(Player player) {
        if (player == null || !player.isOnline()) return;
        TWPlayer existing = sessionService.get(player.getUniqueId());
        if (existing != null && existing.isIdle() && existing.getPlayer() == player) return;
        if (existing != null && existing.isIdle()) {
            // A stale idle session still points at an old Player object (relog):
            // evict it so the online Player gets a fresh session.
            sessionService.remove(player.getUniqueId(), existing);
            existing = null;
        }
        if (existing != null) {
            // onLobbyJoin only fires when the player finally has no Core lease
            // (respawn/late reconnect/ABANDON/admin release). Any retained
            // non-idle TowerWars state is therefore stale: settle it now so a
            // pending grace timer cannot later settle a player already in the lobby.
            try {
                existing.abortGame();
            } catch (RuntimeException ignored) {
                // Best-effort cleanup; the fallback below still removes the session.
            }
            if (!existing.isIdle()) {
                try {
                    existing.leaveServer();
                } catch (RuntimeException ignored) {
                    // Best-effort cleanup; the new session below still wins.
                }
            }
            sessionService.remove(player.getUniqueId(), existing);
        }
        if (sessionService.get(player.getUniqueId()) != null) return;
        TWPlayer.newTWPlayer(player, CustomConfig.getPlugin(), gameManager, skillManager,
                autoSummonManager, reconnectGraceService);
    }

    @Override
    public void onLobbyQuit(UUID playerId) {
        TWPlayer twPlayer = sessionService.get(playerId);
        if (twPlayer != null && twPlayer.isIdle()) {
            sessionService.remove(playerId, twPlayer);
        }
    }

    @Override
    public void onPlayerQuit(UUID playerId, PlayerLease lease) {
        TWPlayer twPlayer = sessionService.get(playerId);
        if (twPlayer == null) {
            // No TowerWars session object: release the lease so the player cannot
            // be stranded with a lease nobody serves.
            releaseLease(playerId);
            return;
        }
        try {
            twPlayer.leaveServer();
        } catch (RuntimeException ex) {
            CustomConfig.getPlugin().getLogger().warning(
                    "Session quit cleanup failed for " + playerId + ": " + ex);
        } finally {
            if (!twPlayer.isReconnecting()) {
                sessionService.remove(playerId, twPlayer);
                // Safety net for any teardown path that did not release the lease.
                releaseLease(playerId);
            }
        }
    }

    @Override
    public ReconnectDecision onPlayerReconnect(Player player, PlayerLease lease) {
        if (player == null) return ReconnectDecision.ABANDON;
        TWPlayer existing = sessionService.get(player.getUniqueId());
        if (existing != null && existing.restoreAfterReconnect(player)) {
            return ReconnectDecision.RESTORE;
        }
        if (existing != null) {
            // Core has decided to abandon the reconnect (or the grace already
            // expired): it will put the player back in the lobby without firing
            // onLobbyJoin. Settle the old participation now so a pending grace
            // timer can never later settle a player who is already in the lobby.
            try {
                existing.leaveServer();
            } catch (RuntimeException ex) {
                CustomConfig.getPlugin().getLogger().warning(
                        "Reconnect abandon cleanup failed for " + player.getUniqueId() + ": " + ex);
            } finally {
                sessionService.remove(player.getUniqueId(), existing);
            }
        }
        return ReconnectDecision.ABANDON;
    }

    /** Releases the player's lease through the gateway stored in the plugin context. */
    private void releaseLease(UUID playerId) {
        PluginContext context = PluginContext.currentOrNull();
        if (context == null) return;
        ArcadeGateway arcade = context.arcade();
        if (arcade == null) return;
        try {
            arcade.leaseOf(playerId)
                    .filter(lease -> ArcadeGateway.GAME_ID.equals(lease.gameId()))
                    .ifPresent(lease -> arcade.releasePlayer(playerId, lease.ticketId()));
        } catch (RuntimeException ignored) {
            // Best effort on disconnect; Core's shutdown clears remaining leases.
        }
    }
}
