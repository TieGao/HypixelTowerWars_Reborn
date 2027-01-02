package io.github.pako25.towerWars.game;

import io.github.pako25.towerWars.config.CustomConfig;
import io.github.pako25.towerWars.config.Rulesets;
import io.github.pako25.towerWars.domain.arena.ArenaSlot;
import io.github.pako25.towerWars.domain.mode.GameModeDefinition;
import io.github.pako25.towerWars.domain.session.SessionScope;
import io.github.pako25.towerWars.domain.session.SessionState;
import io.github.pako25.towerWars.audio.GameSounds;
import io.github.pako25.towerWars.audio.SoundCue;
import io.github.pako25.towerWars.player.TWPlayer;
import io.github.pako25.towerWars.config.Settings;
import io.github.pako25.towerWars.lang.Lang;
import io.github.pako25.towerWars.team.TeamMode;
import io.github.pako25.towerWars.companion.CompanionSettings;
import io.github.pako25.towerWars.team.TeamRules;
import io.github.pako25.towerWars.util.ItemIdentity;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.List;

/**
 * One lobby queue for one arena and one mode (solo or team).
 *
 * <p>Team mode is the same queue with {@code maxPlayers = lanes * team_size}
 * (6 lanes x 2 = 12), {@code teams.min_players} as its minimum and an
 * additional "even number of players" rule: players are paired in join order,
 * so an odd player has no lane to play on. The countdown only runs while the
 * queue is startable and is cancelled (with a message) when the count becomes
 * odd again.</p>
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
    private final int startWaitTime = Math.max(1, Settings.getInt("queue.countdown_seconds"));
    private final GameManager gameManager;
    /** Where queued players wait inside the selected map; null keeps the legacy shared-lobby queue behaviour. */
    private final Location waitingSpawn;
    /** Slot chosen for the waiting spot so the match starts in the same world. */
    private final ArenaSlot matchmakingSlot;

    private final ArrayList<TWPlayer> players = new ArrayList<>();
    private BukkitTask countdownTimer;
    private int countdown = 0;
    /**
     * The match whose preparation room is already hosting this queue.
     *
     * <p>Matchmaking and preparation are parallel: the first queued player
     * makes GameManager create the match, and every later player joins that
     * same live room instead of waiting for a separate "match found" step.</p>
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
        this.waitingSpawn = resolveWaitingSpawn(arenaName, cfg, this.matchmakingSlot);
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

    /**
     * Starts the lobby countdown when the queue is startable and no countdown
     * is running yet. Public so GameManager can start it when a player leaving
     * a team queue makes the remaining count even again.
     */
    public void startCountdown() {
        if (countdownTimer != null && !countdownTimer.isCancelled()) return;
        if (!isStartable()) return;

        // Matchmaking and preparation are ONE phase: as soon as the queue is
        // startable the match is created and every player lands directly in the
        // preparation room, whose own countdown (game.preparation_seconds) is the
        // only wait there is. This timer therefore only bridges the hand-off.
        countdown = 0;
        countdownTimer = (new BukkitRunnable() {
            @Override
            public void run() {
                if (!isStartable()) {
                    cancel();
                    return;
                }
                countdown--;
                updateBossBars();

                if (countdown < 1) {
                    cancel();
                    gameManager.startGameByCountdown(getQueueKey());
                }
            }
        }).runTaskTimer(CustomConfig.getPlugin(), 20L, 20L);
        for (TWPlayer twPlayer : players) {
            twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "prep.room.opening"));
        }
    }

    private void sendCountDownMessage() {
        for (TWPlayer twPlayer : players) {
            twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "queue.countdown_message", countdown));
            GameSounds.play(twPlayer.getPlayer(), SoundCue.COUNTDOWN);
        }
    }

    public boolean removePlayer(TWPlayer twPlayer) {
        if (containsPlayer(twPlayer)) {
            players.remove(twPlayer);
            // Leaving the queue also leaves the shared preparation room.
            if (liveGame != null && liveGame.isPreparing()) {
                liveGame.removePreparingPlayer(twPlayer, true);
                if (!liveGame.isPreparing()) liveGame = null;
            }
            twPlayer.setInLobby(false);
            twPlayer.clearBossBar();
            // The player left the queue voluntarily: release TowerWars' lease so
            // ArcadeCore restores the lobby baseline and returns them to the lobby.
            twPlayer.releaseLeaseForQueueExit();
            if (twPlayer.getPlayer() != null && twPlayer.getPlayer().isOnline()) {
                twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "queue.left"));
            }
            for (TWPlayer p1 : players) {
                if (!p1.equals(twPlayer)) {
                    if (p1.getPlayer() != null && p1.getPlayer().isOnline()) {
                        p1.getPlayer().sendMessage(Lang.c(p1.getPlayer(), "queue.player_left",
                                twPlayer.getPlayer().displayName(), players.size(), maxPlayers));
                    }
                }
            }
            // The last player in a team queue is the one without a partner
            // whenever the count is odd again.
            if (mode == TeamMode.TEAM && !players.isEmpty() && players.size() % teamSize != 0) {
                TWPlayer waiting = players.get(players.size() - 1);
                waiting.getPlayer().sendMessage(Lang.c(waiting.getPlayer(), "teams.waiting_for_partner"));
            }
            updateBossBars();
            if (gameManager.getSignManager() != null) gameManager.getSignManager().updateSigns();
            return true;
        }
        return false;
    }

    public boolean containsPlayer(TWPlayer twPlayer) {
        return players.contains(twPlayer);
    }

    public boolean isFull() {
        return modeDefinition.queuePolicy().isFull(players.size(), lanes);
    }

    public void addPlayer(TWPlayer twPlayer) {
        if (isFull()) return;
        players.add(twPlayer);
        sendPlayerJoinMessage(twPlayer);

        // A room whose match already started can no longer accept arrivals.
        if (liveGame != null && !liveGame.isPreparing()) liveGame = null;

        // Matchmaking and preparation run in parallel: the queue itself is the
        // preparation room. The first arrival opens the match; later arrivals
        // are added to the same live room while its 30s countdown runs.
        if (liveGame != null) {
            if (liveGame.joinPreparation(twPlayer)) {
                twPlayer.transitionTo(SessionState.PREPARING, SessionScope.forMatch(
                        liveGame.getMatchId(), null, arenaName));
                twPlayer.clearBossBar();
                return;
            }
            // Room full or already closing: fall through to a fresh queue slot.
        }
        // First arrival: open the room with this player as its founder. The
        // match constructor performs the QUEUED -> PREPARING transition itself.
        if (liveGame == null) {
            // A preparation participant must come from QUEUED, so the founder is
            // placed in the queue state before the room is created.
            twPlayer.getPlayer().setGameMode(GameMode.ADVENTURE);
            if (twPlayer.isIdle()) {
                twPlayer.transitionTo(SessionState.QUEUED, SessionScope.forQueue(arenaName));
            }
            liveGame = gameManager.openPreparationRoom(this);
            if (liveGame != null) {
                twPlayer.clearBossBar();
                return;
            }
        }
        // No slot available (or room creation failed): fall back to a plain
        // queue row so the player is not silently stranded.
        twPlayer.getPlayer().setGameMode(GameMode.ADVENTURE);
        if (twPlayer.isIdle()) {
            twPlayer.transitionTo(SessionState.QUEUED, SessionScope.forQueue(arenaName));
        }
        enterMapWaitingArea(twPlayer);
        twPlayer.clearBossBar();
    }

    /**
     * Cancels the countdown and releases every queued player without starting
     * a match (plugin disable/reload). Restores lobby snapshots so nobody is
     * left in queue state.
     */
    public void cancelAndClear() {
        cancelCountdown(false);
        for (TWPlayer twPlayer : new ArrayList<>(players)) {
            twPlayer.setInLobby(false);
            twPlayer.clearBossBar();
            twPlayer.releaseLeaseForQueueExit();
        }
        players.clear();
    }

    // ------------------------------------------------------------------
    // In-map waiting area (no sky platform)
    // ------------------------------------------------------------------

    /** Picks the free arena slot whose world will host both the waiting room and the match. */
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

    /** Resolves the waiting spot inside the selected arena map (lobbyLocation / playerSpawn / first lane spawn). */
    private Location resolveWaitingSpawn(String arenaName, FileConfiguration cfg, ArenaSlot slot) {
        JavaPlugin plugin = CustomConfig.getPlugin();
        if (plugin == null) return null;
        World world = null;
        if (slot != null && slot.worldName() != null) {
            world = plugin.getServer().getWorld(slot.worldName());
        }
        if (world == null && cfg != null) {
            String worldName = cfg.getString("worldName");
            if (worldName != null) world = plugin.getServer().getWorld(worldName);
        }
        if (world == null) {
            plugin.getLogger().warning("Could not find an arena world for the waiting area of '" + arenaName + "'.");
            return null;
        }
        return ArenaWaitingSpot.resolve(arenaName, world);
    }

    /** Teleports a newly queued player straight into the selected arena map. */
    private void enterMapWaitingArea(TWPlayer twPlayer) {
        Player player = twPlayer == null ? null : twPlayer.getPlayer();
        if (player == null || !player.isOnline() || waitingSpawn == null) return;
        player.closeInventory();
        player.setGameMode(GameMode.ADVENTURE);
        if (!player.teleport(waitingSpawn)) {
            JavaPlugin plugin = CustomConfig.getPlugin();
            if (plugin != null) {
                plugin.getLogger().warning("Could not teleport " + player.getName()
                        + " into the map waiting area for '" + arenaName + "'.");
            }
            return;
        }
        protectInWaitingArea(player);
        player.sendMessage(Lang.c(player, "queue.room_entered"));
    }

    /**
     * Core clears its lobby buffs when a leased player leaves a lobby world, so
     * the in-map waiting area restores the safe waiting state itself.
     */
    private static void protectInWaitingArea(Player player) {
        player.setFallDistance(0F);
        player.setFireTicks(0);
        player.setHealth(20.0);
        player.setFoodLevel(20);
        player.setSaturation(20F);
        player.setAllowFlight(true);
        player.setFlying(true);
        player.setInvulnerable(true);
    }

    /** Slot chosen for the waiting spot; the match should start in that same world. */
    public ArenaSlot getMatchmakingSlot() {
        return matchmakingSlot;
    }

    private void giveLobbyItems(TWPlayer twPlayer) {
        Player player = twPlayer.getPlayer();
        JavaPlugin plugin = CustomConfig.getPlugin();

        giveLeaveItem(twPlayer);

        ItemStack statsItem = new ItemStack(Material.DARK_OAK_SIGN);
        ItemMeta statsItemMeta = statsItem.getItemMeta();
        statsItemMeta.displayName(Lang.c(player, "queue.item.stats.name"));
        statsItemMeta.lore(Lang.list(player, "queue.item.stats.lore"));
        statsItem.setItemMeta(statsItemMeta);
        ItemIdentity.mark(statsItem, plugin, ItemIdentity.LOBBY_STATS);
        player.getInventory().setItem(7, statsItem);

        givePreparationSkillItem(twPlayer);
    }

    /** Leave-queue clock shared by the queue lobby and the in-map preparation phase. */
    public static void giveLeaveItem(TWPlayer twPlayer) {
        if (twPlayer == null || twPlayer.getPlayer() == null) return;
        Player player = twPlayer.getPlayer();
        JavaPlugin plugin = CustomConfig.getPlugin();
        ItemStack leaveItem = new ItemStack(Material.CLOCK);
        ItemMeta leaveItemMeta = leaveItem.getItemMeta();
        leaveItemMeta.displayName(Lang.c(player, "queue.item.leave.name"));
        leaveItemMeta.lore(Lang.list(player, "queue.item.leave.lore"));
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
            meta.lore(Lang.list(player, "queue.item.skill.lore"));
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

    /** True while the lobby start countdown task is running. */
    public boolean isCountingDown() {
        return countdownTimer != null && !countdownTimer.isCancelled();
    }

    /** Whole seconds left on the lobby start countdown, 0 when no countdown is running. */
    public int getCountdownSeconds() {
        return isCountingDown() ? countdown : 0;
    }

    public void cancelCountdown(boolean announce) {
        if (countdownTimer != null && !countdownTimer.isCancelled()) {
            countdownTimer.cancel();
        }
        if (announce) {
            for (TWPlayer twPlayer : players) {
                twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "queue.countdown_canceled"));
            }
            updateBossBars();
        }
    }

    private void setBossBar(TWPlayer twPlayer) {
        float progress = 1;
        if (countdownTimer != null && !countdownTimer.isCancelled()) progress = (float) countdown / startWaitTime;
        BossBar bossBar = BossBar.bossBar(bossBarName(twPlayer.getPlayer(), progress), progress, BossBar.Color.BLUE, BossBar.Overlay.PROGRESS);

        twPlayer.setBossBar(bossBar);
    }

    private Component bossBarName(Player player, float progress) {
        Component name = Component.text(arenaName + "   ", NamedTextColor.RED);
        if (mode == TeamMode.TEAM) {
            name = name.append(Lang.c(player, "teams.bossbar.mode", Lang.c(player, "teams.mode_team")));
        }
        name = name.append(Lang.c(player, "queue.bossbar.players", players.size(), maxPlayers));
        if (mode == TeamMode.TEAM) {
            int pairedTeams = players.size() / teamSize;
            int maxTeams = maxPlayers / teamSize;
            name = name.append(Lang.c(player, "teams.bossbar.teams", pairedTeams, maxTeams));
        }
        if (progress != 1) {
            name = name.append(Lang.c(player, "queue.bossbar.starting", countdown));
        }
        return name;
    }

    private void updateBossBars() {
        float progress = 1;
        if (countdownTimer != null && !countdownTimer.isCancelled()) progress = (float) countdown / startWaitTime;

        for (TWPlayer twPlayer : players) {
            if (twPlayer.getBossBar() == null) {
                setBossBar(twPlayer);
                continue;
            }

            BossBar bossBar = twPlayer.getBossBar();
            // A player may already have left or disconnected while the queue
            // still holds the row for one more tick; never touch a null Player.
            Player online = twPlayer.getPlayer();
            if (online == null || !online.isOnline()) continue;
            bossBar.name(bossBarName(online, progress));
            bossBar.progress(progress);
        }
    }
}
