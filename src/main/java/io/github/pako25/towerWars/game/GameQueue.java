package io.github.pako25.towerWars.game;

import io.github.pako25.towerWars.config.CustomConfig;
import io.github.pako25.towerWars.config.Rulesets;
import io.github.pako25.towerWars.domain.arena.ArenaSlot;
import io.github.pako25.towerWars.domain.mode.GameModeDefinition;
import io.github.pako25.towerWars.domain.session.SessionScope;
import io.github.pako25.towerWars.domain.session.SessionState;
import io.github.pako25.towerWars.player.TWPlayer;
import io.github.pako25.towerWars.config.Settings;
import io.github.pako25.towerWars.lang.Lang;
import io.github.pako25.towerWars.team.TeamMode;
import io.github.pako25.towerWars.companion.CompanionSettings;
import io.github.pako25.towerWars.team.TeamRules;
import io.github.pako25.towerWars.util.ItemIdentity;
import io.github.pako25.towerWars.util.ItemText;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.List;

/**
 * One merged matchmaking + preparation room for one arena and one mode.
 *
 * <p>ZombiesAA-style single phase: joining this queue <em>is</em> entering the
 * preparation room. The first queued player opens the match, every later
 * player lands straight in the same live room, the hotbar carries the
 * skill / settings / leave items from the moment a player arrives, and the
 * room's own countdown ({@code game.preparation_seconds}) is the only clock.
 * There is no separate waiting-area phase and no queue boss-bar timer.</p>
 */
public class GameQueue {
    private final String arenaName;
    private final TeamMode mode;
    /** Queue, allocation, win-condition and ruleset policies for this match. */
    private final GameModeDefinition modeDefinition;
    /** Effective players per lane: 1 for solo, teams.team_size (validated) for team. */
    private final int teamSize;
    private final int lanes;
    private final int maxPlayers;
    private final int minPlayers;
    private final GameManager gameManager;
    /** Slot chosen for the room so the match starts in that same world. */
    private final ArenaSlot matchmakingSlot;

    private final ArrayList<TWPlayer> players = new ArrayList<>();
    /**
     * The match whose preparation room is already hosting this queue.
     *
     * <p>Matchmaking and preparation are one phase: the first queued player
     * makes GameManager create the match, and every later player joins that
     * same live room instead of waiting for a separate \"match found\" step.</p>
     */
    private Game liveGame;

    public GameQueue(String arenaName, TeamMode mode, TWPlayer player, GameManager gameManager) {
        this.arenaName = arenaName;
        this.mode = mode == null ? TeamMode.SOLO : mode;
        this.gameManager = gameManager;

        FileConfiguration cfg = CustomConfig.getFileConfiguration(arenaName);

        List<?> spawnsRaw = cfg.getList("trackSpawns");
        if (spawnsRaw == null)
            throw new IllegalArgumentException("Missing 'trackSpawns' section in " + arenaName + ".yml");
        lanes = spawnsRaw.size();
        modeDefinition = GameModeDefinition.builtin(this.mode, Settings.getInt("teams.team_size"),
                lanes, Settings.getInt("game.rounds"), Rulesets.current());
        teamSize = modeDefinition.teamSize();
        maxPlayers = lanes * teamSize;
        minPlayers = TeamRules.minPlayers(this.mode,
                Settings.getInt("queue.min_players"), Settings.getInt("teams.min_players"));

        this.matchmakingSlot = resolveMatchmakingSlot(arenaName);
        addPlayer(player);
    }

    /** Queue map key: the arena plus the mode, so solo and team never share a queue. */
    public String getQueueKey() {
        return queueKey(arenaName, mode);
    }

    public static String queueKey(String arenaName, TeamMode mode) {
        return arenaName + "#" + (mode == null ? TeamMode.SOLO : mode).key();
    }

    public TeamMode getMode() {
        return mode;
    }

    public GameModeDefinition getModeDefinition() {
        return modeDefinition;
    }

    public int getTeamSize() {
        return teamSize;
    }

    public int getMaxPlayers() {
        return maxPlayers;
    }

    public int getMinPlayers() {
        return minPlayers;
    }

    /** Startability minimum adjusted for companion-filled solo queues. */
    public int getEffectiveMinPlayers() {
        return effectiveMinPlayers();
    }

    public int getLanes() {
        return lanes;
    }

    public boolean removePlayer(TWPlayer twPlayer) {
        if (!containsPlayer(twPlayer)) return false;
        players.remove(twPlayer);
        // Leaving the queue also leaves the shared preparation room.
        if (liveGame != null && liveGame.isPreparing()) {
            liveGame.removePreparingPlayer(twPlayer, true);
            if (!liveGame.isPreparing()) liveGame = null;
        }
        twPlayer.setInLobby(false);
        twPlayer.clearBossBar();
        // The player left voluntarily: release TowerWars' lease so ArcadeCore
        // restores the lobby baseline and returns them to the lobby.
        twPlayer.releaseLeaseForQueueExit();
        if (twPlayer.getPlayer() != null && twPlayer.getPlayer().isOnline()) {
            twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "queue.left"));
        }
        broadcastPlayerLeft(twPlayer);
        // The last player in a team queue is the one without a partner
        // whenever the count is odd again.
        if (mode == TeamMode.TEAM && !players.isEmpty() && players.size() % teamSize != 0) {
            TWPlayer waiting = players.get(players.size() - 1);
            waiting.getPlayer().sendMessage(Lang.c(waiting.getPlayer(), "teams.waiting_for_partner"));
        }
        if (gameManager.getSignManager() != null) gameManager.getSignManager().updateSigns();
        return true;
    }

    /**
     * Drops matchmaking bookkeeping once the match actually started (or ended).
     * Players now belong to the live match, not to this queue; keeping the old
     * player list would make a later join fail as "already in queue" and could
     * let a stale queue 'founder' open a phantom preparation room.
     */
    public void clearForMatchStart() {
        players.clear();
        liveGame = null;
    }

    /** Removes one player from the queue list without touching the room or lease. */
    public boolean removeQueuedOnly(TWPlayer twPlayer) {
        return twPlayer != null && players.remove(twPlayer);
    }

    public boolean containsPlayer(TWPlayer twPlayer) {
        return players.contains(twPlayer);
    }

    public boolean isFull() {
        return modeDefinition.queuePolicy().isFull(players.size(), lanes);
    }

    /**
     * ZombiesAA-style single-phase join: the queue row, the preparation room,
     * the hotbar items and the countdown are ONE step.
     *
     * <p>The player is queued and immediately handed to the live preparation
     * room (founding it when this is the first arrival). {@link Game#joinPreparation}
     * teleports them to the room, fills the hotbar with the skill book, the
     * preparation-room item and the leave clock, and the room countdown
     * ({@code game.preparation_seconds}) is already running. There is no
     * intermediate waiting area and no second countdown.</p>
     */
    public void addPlayer(TWPlayer twPlayer) {
        if (twPlayer == null || twPlayer.getPlayer() == null) return;
        if (players.contains(twPlayer)) return;
        if (isFull()) {
            twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "queue.room_full"));
            return;
        }
        players.add(twPlayer);
        sendPlayerJoinMessage(twPlayer);

        Player player = twPlayer.getPlayer();
        player.setGameMode(GameMode.ADVENTURE);
        // A preparation participant must come from QUEUED; the room's
        // enterPreparation then performs QUEUED -> PREPARING itself.
        if (twPlayer.isIdle()) {
            twPlayer.transitionTo(SessionState.QUEUED, SessionScope.forQueue(arenaName));
        }

        // A room whose match already started can no longer accept arrivals.
        if (liveGame != null && !liveGame.isPreparing()) liveGame = null;

        // First arrival opens the room with this player as its founder. A
        // re-opened queue that still finds the live room reuses it; both paths
        // converge on joinPreparation, which is idempotent for the founder.
        if (liveGame == null) {
            liveGame = gameManager.openPreparationRoom(this);
        }
        if (liveGame == null || !liveGame.joinPreparation(twPlayer)) {
            // No slot, room closing or room full: undo the join completely so
            // nobody is stranded in a queue row without a room. Back to IDLE,
            // otherwise the batch caller would treat the player as a failed
            // member and later joins as "already in queue".
            players.remove(twPlayer);
            broadcastPlayerLeft(twPlayer);
            twPlayer.clearBossBar();
            if (twPlayer.state() == SessionState.QUEUED) {
                twPlayer.transitionTo(SessionState.IDLE, SessionScope.EMPTY);
            }
            twPlayer.releaseLeaseForQueueExit();
            player.sendMessage(Lang.c(player, "queue.room_full"));
            return;
        }
        twPlayer.clearBossBar();
    }

    /** Tells the remaining room members that one queued player is gone. */
    private void broadcastPlayerLeft(TWPlayer twPlayer) {
        for (TWPlayer p1 : players) {
            if (p1.equals(twPlayer)) continue;
            if (p1.getPlayer() != null && p1.getPlayer().isOnline()) {
                p1.getPlayer().sendMessage(Lang.c(p1.getPlayer(), "queue.player_left",
                        twPlayer.getPlayer().displayName(), players.size(), maxPlayers));
            }
        }
    }

    /**
     * Releases every queued player without starting a match (plugin
     * disable/reload). Restores lobby snapshots so nobody is left in queue state.
     */
    public void cancelAndClear() {
        for (TWPlayer twPlayer : new ArrayList<>(players)) {
            twPlayer.setInLobby(false);
            twPlayer.clearBossBar();
            twPlayer.releaseLeaseForQueueExit();
        }
        players.clear();
        liveGame = null;
    }

    // ------------------------------------------------------------------
    // Room slot selection
    // ------------------------------------------------------------------

    /** Picks the free arena slot whose world will host the preparation room and the match. */
    private ArenaSlot resolveMatchmakingSlot(String arenaName) {
        if (gameManager == null) return null;
        try {
            ArenaSlot free = gameManager.freeSlotFor(arenaName);
            if (free != null) return free;
        } catch (RuntimeException ignored) {
            // Fall through to the first configured slot below.
        }
        try {
            return gameManager.firstSlot(arenaName);
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    /** Slot chosen for the room; the match should start in that same world. */
    public ArenaSlot getMatchmakingSlot() {
        return matchmakingSlot;
    }

    /** The live match whose preparation room hosts this queue, or null. */
    public Game getLiveGame() {
        return liveGame;
    }

    /** Leave-queue clock shared by the queue lobby and the in-map preparation phase. */
    public static void giveLeaveItem(TWPlayer twPlayer) {
        if (twPlayer == null || twPlayer.getPlayer() == null) return;
        Player player = twPlayer.getPlayer();
        JavaPlugin plugin = CustomConfig.getPlugin();
        ItemStack leaveItem = new ItemStack(Material.CLOCK);
        ItemMeta leaveItemMeta = leaveItem.getItemMeta();
        leaveItemMeta.displayName(Lang.c(player, "queue.item.leave.name"));
        leaveItemMeta.lore(ItemText.plainLore(Lang.list(player, "queue.item.leave.lore")));
        leaveItem.setItemMeta(leaveItemMeta);
        ItemIdentity.mark(leaveItem, plugin, ItemIdentity.LOBBY_LEAVE);
        player.getInventory().setItem(8, leaveItem);
    }

    /** Skill selector shared by the queue lobby and the in-arena preparation lobby. */
    public static void givePreparationSkillItem(TWPlayer twPlayer) {
        if (twPlayer == null || twPlayer.getPlayer() == null) return;
        Player player = twPlayer.getPlayer();
        JavaPlugin plugin = CustomConfig.getPlugin();
        ItemStack skillItem = new ItemStack(Material.ENCHANTED_BOOK);
        ItemMeta meta = skillItem.getItemMeta();
        if (meta != null) {
            meta.displayName(Lang.c(player, "queue.item.skill.name"));
            meta.lore(ItemText.plainLore(Lang.list(player, "queue.item.skill.lore")));
            skillItem.setItemMeta(meta);
        }
        ItemIdentity.mark(skillItem, plugin, ItemIdentity.PREPARATION_SKILL);
        player.getInventory().setItem(0, skillItem);
    }

    public String getArenaName() {
        return arenaName;
    }

    public ArrayList<TWPlayer> getPlayers() {
        return players;
    }

    public boolean isEmpty() {
        return players.isEmpty();
    }

    private void sendPlayerJoinMessage(TWPlayer twPlayer) {
        twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "queue.joined", players.size(), maxPlayers));
        for (TWPlayer p1 : players) {
            if (!p1.equals(twPlayer)) {
                p1.getPlayer().sendMessage(Lang.c(p1.getPlayer(), "queue.player_joined",
                        twPlayer.getPlayer().displayName(), players.size(), maxPlayers));
            }
        }
    }

    public boolean isStartable() {
        return modeDefinition.queuePolicy().isStartable(players.size(), effectiveMinPlayers());
    }

    /**
     * Companion lanes make a single-player solo queue a complete match, so the
     * configured {@code queue.min_players} no longer has to be reached: one real
     * player + the configured companions already fill multiple lanes.
     *
     * <p>Only solo mode is affected, and only while companions are enabled and
     * at least one lane would actually be filled. Team queues keep their pair
     * rule unchanged.</p>
     */
    private int effectiveMinPlayers() {
        if (mode != TeamMode.SOLO) return minPlayers;
        if (!CompanionSettings.enabled()) return minPlayers;
        if (CompanionSettings.count() <= 0) return minPlayers;
        return 1;
    }

    /** True while the merged preparation room is counting down to the match. */
    public boolean isCountingDown() {
        return liveGame != null && liveGame.isPreparing() && liveGame.getPrepRoom() != null;
    }

    /** Whole seconds left on the preparation-room countdown, 0 when idle. */
    public int getCountdownSeconds() {
        return liveGame != null && liveGame.getPrepRoom() != null
                ? Math.max(0, liveGame.getPrepRoom().secondsLeft())
                : 0;
    }

}
