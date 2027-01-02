package io.github.pako25.towerWars.application.lobby;

import io.github.arcadecore.api.ArcadeGame;
import io.github.arcadecore.api.GameMapOption;
import io.github.arcadecore.api.GameJoinRequest;
import io.github.arcadecore.api.JoinResult;
import io.github.arcadecore.api.JoinSource;
import io.github.arcadecore.api.LeaveLobbyResult;
import io.github.arcadecore.api.MapMenuMode;
import io.github.arcadecore.api.PartySnapshot;
import io.github.arcadecore.api.PlayerLease;
import io.github.arcadecore.api.ReconnectDecision;
import io.github.arcadecore.api.RejoinResult;
import io.github.pako25.towerWars.application.match.MatchPermissions;
import io.github.pako25.towerWars.application.match.MatchService;
import io.github.pako25.towerWars.application.match.ReconnectGraceService;
import io.github.pako25.towerWars.application.session.PlayerSessionService;
import io.github.pako25.towerWars.bootstrap.PluginContext;
import io.github.pako25.towerWars.config.CustomConfig;
import io.github.pako25.towerWars.config.Settings;
import io.github.pako25.towerWars.domain.arena.ArenaSlot;
import io.github.pako25.towerWars.domain.match.JoinOutcome;
import io.github.pako25.towerWars.domain.session.SessionState;
import io.github.pako25.towerWars.game.AutoSummonManager;
import io.github.pako25.towerWars.game.GameManager;
import io.github.pako25.towerWars.game.GameQueue;
import io.github.pako25.towerWars.lang.Lang;
import io.github.pako25.towerWars.player.Commands.JoinGame;
import io.github.pako25.towerWars.player.TWPlayer;
import io.github.pako25.towerWars.skill.SkillManager;
import io.github.pako25.towerWars.team.TeamMode;
import io.github.pako25.towerWars.team.TeamRules;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * ArcadeCore {@link ArcadeGame} registration for TowerWars.
 *
 * <p>ArcadeCore owns the shared lobby (world, HUD, items, protection, buffs),
 * the shared party commands and the global join/quit routing. TowerWars only
 * reacts to Core's callbacks here:</p>
 * <ul>
 *   <li>{@link #requestJoin(GameJoinRequest)} forwards {@code /party join towerwars ...}
 *       and Core's map-selection chest to TowerWars' own {@link MatchService}.</li>
 *   <li>{@link #mapOptions(Player)} and {@link #mapMenuModes(Player)} feed Core's
 *       shared 54-slot map chest with arena icons, lane/queue state and solo/team modes.</li>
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
        if (request.party().inParty() && !request.party().leaderId().equals(request.requesterId())) {
            boolean zh = isChinese(viewerLocale(player));
            return JoinResult.rejected(Component.text(zh
                    ? "只有队长可以开始 TowerWars 匹配。" : "Only the party leader can start TowerWars.",
                    NamedTextColor.RED));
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

    /**
     * Arena catalog for ArcadeCore's shared 54-slot map chest. All configured
     * arenas are listed (busy/disabled ones stay visible with a reason) so the
     * NPC opens the selector instead of dropping the player into the first free
     * arena blindly. Map order follows {@code config.yml -> arenas}.
     */
    @Override
    public List<GameMapOption> mapOptions(Player viewer) {
        String locale = viewerLocale(viewer);
        boolean zh = isChinese(locale);
        TWPlayer viewerSession = viewer == null ? null : sessionService.get(viewer.getUniqueId());
        boolean viewerBusy = viewerSession != null && !viewerSession.isIdle();
        boolean permitted = viewer != null && viewer.hasPermission(MatchPermissions.PLAY);

        List<GameMapOption> result = new ArrayList<>();
        for (String arena : gameManager.getAllArenas()) {
            if (arena == null || arena.isBlank()) continue;
            int lanes = laneCount(arena);
            List<Component> lore = new ArrayList<>();
            for (String line : arenaDescription(arena, zh)) {
                lore.add(Component.text(line, NamedTextColor.GRAY));
            }
            if (lanes > 0) {
                lore.add(Component.text(zh ? "车道数 " : "Lanes ", NamedTextColor.GRAY)
                        .append(Component.text(lanes, NamedTextColor.WHITE)));
            }
            GameQueue queue = gameManager.getQueueForArena(arena);
            if (queue != null) {
                int queued = gameManager.getPeopleQueuedForArena(arena);
                Component modeName = Lang.c(viewer, queue.getMode() == TeamMode.TEAM
                        ? "teams.mode_team" : "teams.mode_solo");
                lore.add(Component.text(zh ? "排队中 " : "In queue ", NamedTextColor.GRAY)
                        .append(Component.text(queued + "/" + queue.getMaxPlayers() + " ",
                                NamedTextColor.WHITE))
                        .append(modeName));
            }

            boolean enabled = gameManager.arenaExists(arena) && gameManager.isArenaEnabled(arena);
            boolean worldReady = worldReady(arena);
            boolean free = enabled && gameManager.isArenaFree(arena);
            boolean available = registered && enabled && free && worldReady && permitted && !viewerBusy;

            Component reason = null;
            if (!registered) {
                reason = localized(zh, "游戏正在关闭或尚未就绪", "Game is not ready to accept joins");
            } else if (!permitted) {
                reason = localized(zh, "你没有游玩 TowerWars 的权限",
                        "You do not have permission to play TowerWars");
            } else if (viewerBusy) {
                reason = localized(zh, "你已经在排队或对局中", "You are already in a queue or match");
            } else if (!enabled) {
                reason = localized(zh, "该地图当前未启用", "This arena is disabled");
            } else if (!worldReady) {
                reason = localized(zh, "竞技场世界未加载", "Arena world is not loaded");
            } else if (!free) {
                reason = localized(zh, "竞技场已被对局或编辑器占用",
                        "Arena is occupied by a game or editor");
            }

            result.add(new GameMapOption(arena,
                    Component.text(arenaDisplayName(arena), NamedTextColor.GREEN),
                    arenaIcon(arena), null, lore, available, reason, List.of(arena)));
        }
        return List.copyOf(result);
    }

    /** Solo/team buttons in Core's map menu; mode args are appended after arena name. */
    @Override
    public List<MapMenuMode> mapMenuModes(Player viewer) {
        boolean zh = isChinese(viewerLocale(viewer));
        List<MapMenuMode> modes = new ArrayList<>();
        modes.add(new MapMenuMode("solo", Lang.c(viewer, "teams.mode_solo"), Material.IRON_SWORD,
                List.of(Component.text(zh ? "每名玩家各自占据一条车道。" : "Each player gets their own lane.",
                        NamedTextColor.GRAY)),
                List.of("solo")));
        if (gameManager.isTeamModeEnabled()) {
            int teamSize = TeamRules.teamSize(TeamMode.TEAM, Settings.getInt("teams.team_size"));
            int minPlayers = TeamRules.minPlayers(TeamMode.TEAM, Settings.getInt("queue.min_players"),
                    Settings.getInt("teams.min_players"));
            modes.add(new MapMenuMode("team", Lang.c(viewer, "teams.mode_team"), Material.SHIELD,
                    List.of(Component.text(zh ? ("每 " + teamSize + " 人一队共享一条车道。")
                                    : ("Teams of " + teamSize + " players share a lane."), NamedTextColor.GRAY),
                            Component.text(zh ? ("至少 " + minPlayers + " 人开局，人数需为偶数。")
                                    : ("Starts at " + minPlayers + "+ players (even count)."), NamedTextColor.GRAY)),
                    List.of("team")));
        }
        return List.copyOf(modes);
    }

    /** Parties default to team mode (solo mode is rejected for stored parties by MatchService). */
    @Override
    public String defaultMapMenuModeId(Player viewer) {
        if (viewer != null && gameManager.isTeamModeEnabled()) {
            PluginContext context = PluginContext.currentOrNull();
            PartySnapshot party = context != null && context.arcade() != null
                    ? context.arcade().partyOf(viewer.getUniqueId()) : null;
            if (party != null && party.inParty()) {
                return "team";
            }
        }
        return gameManager.resolveDefaultMode().key();
    }

    private static boolean isChinese(String locale) {
        return locale != null && locale.toLowerCase(Locale.ROOT).startsWith("zh");
    }

    private static String viewerLocale(Player viewer) {
        return viewer == null ? Lang.defaultLocale() : Lang.localeOf(viewer);
    }

    private static Component localized(boolean zh, String zhText, String enText) {
        return Component.text(zh ? zhText : enText, NamedTextColor.RED);
    }

    private boolean worldReady(String arena) {
        try {
            for (ArenaSlot slot : gameManager.slotsFor(arena)) {
                if (slot != null && Bukkit.getWorld(slot.worldName()) != null) {
                    return true;
                }
            }
        } catch (RuntimeException ignored) {
            // Fall back to CustomConfig lookup below.
        }
        try {
            FileConfiguration cfg = CustomConfig.getFileConfiguration(arena);
            String worldName = cfg == null ? null : cfg.getString("worldName");
            return worldName != null && Bukkit.getWorld(worldName) != null;
        } catch (RuntimeException ignored) {
            return false;
        }
    }

    private static int laneCount(String arena) {
        try {
            FileConfiguration cfg = CustomConfig.getFileConfiguration(arena);
            List<?> spawns = cfg == null ? null : cfg.getList("trackSpawns");
            return spawns == null ? 0 : spawns.size();
        } catch (RuntimeException ignored) {
            return 0;
        }
    }

    static String arenaDisplayName(String arena) {
        String lower = arena.toLowerCase(Locale.ROOT);
        switch (lower) {
            case "arena_battlehold": return "Battlehold";
            case "arena_pretorium": return "Pretorium";
            case "arena_imperial": return "Imperial";
            default:
                String raw = lower.startsWith("arena_") ? arena.substring("arena_".length()) : arena;
                String[] parts = raw.replace('_', ' ').trim().split("\\s+");
                StringBuilder out = new StringBuilder();
                for (String part : parts) {
                    if (part.isEmpty()) continue;
                    if (out.length() > 0) out.append(' ');
                    out.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
                }
                return out.length() == 0 ? arena : out.toString();
        }
    }

    private static Material arenaIcon(String arena) {
        return switch (arena.toLowerCase(Locale.ROOT)) {
            case "arena_battlehold", "battlehold" -> Material.GRASS_BLOCK;
            case "arena_pretorium", "pretorium" -> Material.BRICKS;
            case "arena_imperial", "imperial" -> Material.GOLD_BLOCK;
            case "arena_flat", "flat" -> Material.GRASS_BLOCK;
            default -> Material.FILLED_MAP;
        };
    }

    private static List<String> arenaDescription(String arena, boolean zh) {
        return switch (arena.toLowerCase(Locale.ROOT)) {
            case "arena_battlehold", "battlehold" -> zh
                    ? List.of("最初的塔防战争地图：城墙草地竞技场。", "直线与转弯结合，拐角处是建塔黄金位置。")
                    : List.of("The original TowerWars map. Straight stretches",
                            "and corners reward smart tower placement.");
            case "arena_pretorium", "pretorium" -> zh
                    ? List.of("红瓦螺旋庭院，车道最长，适合经济运营。", "塔位仅单格宽，考验塔位选择与组合效率。")
                    : List.of("A long spiral track through red-roofed courtyards.",
                            "Plots are only one block wide!");
            case "arena_imperial", "imperial" -> zh
                    ? List.of("金顶双塔宫殿，双入口、双出口。", "路径中段分叉，召唤的怪物在红蓝支路间交替行进！")
                    : List.of("Two entrances and two exits with a split path.",
                            "Summons alternate between both branches!");
            default -> zh
                    ? List.of("TowerWars 竞技场地图。")
                    : List.of("TowerWars arena map.");
        };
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

    /**
     * Unified return-to-lobby hook used by ArcadeCore's /lobby, /zoo and /hub.
     * Runs the same voluntary-leave pipeline as /towerwars leave: queue
     * removal, preparation-room exit, match forfeit / team-member removal,
     * spectator exit, sidebar/inventory/effect cleanup and the Core lease
     * release (Core then restores the lobby baseline and returns the player
     * to the lab sub-lobby).
     */
    @Override
    public LeaveLobbyResult leaveToLobby(Player player, PlayerLease lease) {
        if (player == null || !player.isOnline()) {
            return LeaveLobbyResult.REFUSED;
        }
        TWPlayer twPlayer = sessionService.get(player.getUniqueId());
        if (twPlayer == null) {
            releaseLease(player.getUniqueId());
            return LeaveLobbyResult.HANDLED;
        }
        if (twPlayer.state() == SessionState.EDITING) {
            player.sendMessage(Lang.c(player, "command.in_editor"));
            return LeaveLobbyResult.REFUSED;
        }
        if (twPlayer.isIdle()) {
            releaseLease(player.getUniqueId());
            return LeaveLobbyResult.HANDLED;
        }
        gameManager.leaveQueue(twPlayer);
        if (!twPlayer.isIdle()) {
            // Defensive: any state leaveQueue did not settle is aborted so no
            // stale match/queue participation can survive the lobby return.
            try {
                twPlayer.abortGame();
            } catch (RuntimeException ex) {
                CustomConfig.getPlugin().getLogger().warning(
                        "Lobby leave cleanup failed for " + player.getUniqueId() + ": " + ex);
            }
        }
        releaseLease(player.getUniqueId());
        return LeaveLobbyResult.HANDLED;
    }

    /**
     * Unified /rejoin hook: restores a TowerWars participant whose match is
     * still inside the reconnect-grace window. Normal matchmaking and
     * voluntary /lobby forfeits do not leave rejoin state, so those players
     * are reported as not eligible and Core keeps asking other games.
     */
    @Override
    public RejoinResult requestRejoin(Player player) {
        if (player == null || !player.isOnline()) {
            return RejoinResult.notEligible();
        }
        TWPlayer existing = sessionService.get(player.getUniqueId());
        if (existing == null || existing.state() != SessionState.RECONNECT_GRACE) {
            return RejoinResult.notEligible();
        }
        return existing.restoreAfterReconnect(player)
                ? RejoinResult.rejoined()
                : RejoinResult.notEligible();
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
