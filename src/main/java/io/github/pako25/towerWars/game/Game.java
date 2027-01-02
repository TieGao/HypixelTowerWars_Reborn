package io.github.pako25.towerWars.game;

import io.github.pako25.towerWars.arena.MobType;
import io.github.pako25.towerWars.arena.Track;
import io.github.pako25.towerWars.domain.arena.ArenaSlot;
import io.github.pako25.towerWars.domain.session.SessionState;
import io.github.pako25.towerWars.audio.GameSounds;
import io.github.pako25.towerWars.audio.SoundCue;
import io.github.pako25.towerWars.config.CustomConfig;
import io.github.pako25.towerWars.config.Rulesets;
import io.github.pako25.towerWars.player.Sidebar;
import io.github.pako25.towerWars.player.TWPlayer;
import io.github.pako25.towerWars.config.Settings;
import io.github.pako25.towerWars.domain.mode.GameModeDefinition;
import io.github.pako25.towerWars.domain.mode.RoundPolicy;
import io.github.pako25.towerWars.domain.mode.RoundResetRules;
import io.github.pako25.towerWars.domain.mode.RoundScoreboard;
import io.github.pako25.towerWars.application.match.SpectatorService;
import io.github.pako25.towerWars.companion.CompanionManager;
import io.github.pako25.towerWars.prep.PrepRoom;
import io.github.pako25.towerWars.prep.PrepRoomMenu;
import io.github.pako25.towerWars.prep.PrepSelections;
import io.github.pako25.towerWars.api.event.TowerWarsGameEndEvent;
import io.github.pako25.towerWars.api.event.TowerWarsLaneEliminatedEvent;
import io.github.pako25.towerWars.application.api.ApiSnapshots;
import io.github.pako25.towerWars.application.event.GameEvents;
import io.github.pako25.towerWars.lang.Lang;
import io.github.pako25.towerWars.util.ItemIdentity;
import io.github.pako25.towerWars.team.TeamMode;
import io.github.pako25.towerWars.team.TeamRules;
import io.github.pako25.towerWars.team.TeamSelectionRules;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import net.kyori.adventure.text.format.NamedTextColor;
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
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class Game {
    private final UUID matchId = UUID.randomUUID();
    private final List<Track> trackList = new ArrayList<>();
    private final JavaPlugin plugin;
    private final String arenaName;
    private final ArenaSlot arenaSlot;
    private final GameManager gameManager;
    /** Solo or team; solo is the legacy one-player-per-track mode. */
    private final TeamMode mode;
    /** Players per track/team: 1 in solo, teams.team_size (validated) in team mode. */
    private final int teamSize;
    /** Queue, allocation, win-condition, round and ruleset policies for this match. */
    private final GameModeDefinition modeDefinition;
    /** Round-end / match-end policy of this match (single round or fixed rounds). */
    private final RoundPolicy roundPolicy;
    /** Round-win ledger; the match champion is derived from it at match end. */
    private final RoundScoreboard roundScoreboard = new RoundScoreboard();
    /** Number of rounds that ended so far (including a round nobody survived). */
    private int roundsCompleted = 0;
    /** 1-based number of the round currently being played. */
    private int currentRound = 1;
    /** Tick counter value at which the current round started (summon protection). */
    private int roundStartTick = 1;
    /** Bumped by every round reset so an in-flight tick snapshot stops ticking old lanes. */
    private int roundEpoch = 0;
    private Material towerPlaceMaterial;

    private BukkitTask gameTicker;
    /** Pending victory-settlement task (champion stay window); null when idle. */
    private BukkitTask settlementTask;
    /** Headless companion lanes of this match (empty when the feature is off). */
    private final CompanionManager companions = new CompanionManager(this, CustomConfig.getPlugin());
    /** Merged matchmaking + preparation room (lane/skill/companion picks). */
    private PrepRoom prepRoom;

    private final int incomeTimeout = Math.max(1, Settings.getInt("game.income_period_seconds"));
    private final int maxTime = Math.max(1, Settings.getInt("game.max_game_seconds"));
    private int incomeTimer = Math.max(0, Settings.getInt("game.first_income_delay_seconds"));
    private int gameTimer = maxTime;
    private int tickCounter = 1;
    /** Number of lanes eliminated so far; speeds up the shared stock refill. */
    private int eliminations = 0;
    /**
     * Eliminations in the current round only; resets with every round reset.
     * Single-round matches keep this equal to {@link #eliminations} forever.
     */
    private int roundEliminations = 0;
    private boolean cleanedUp = false;
    /** True when the game is being torn down by plugin disable, not by a normal result. */
    private boolean cancelled = false;
    /** True once the match-start event has been fired for this game. */
    private boolean started = false;
    /** Winning lane/player ids, captured when the last lane standing wins. */
    private UUID winnerLaneId;
    private List<UUID> winnerPlayerIds = List.of();
    /** Why this match ended; set before any track/player teardown runs. */
    private GameEndReason endReason = GameEndReason.LAST_LANE_STANDING;
    /** True once the match is being finished or torn down; no new spectators are accepted. */
    private boolean matchEnding = false;
    /**
     * Players whose lane was eliminated while the match continued. They stay
     * in vanilla spectator mode and are released back to the lobby when this
     * game ends, when they run /towerwars leave, or when they disconnect.
     */
    /** Bidirectional spectator registry owned by this match. */
    private final SpectatorService<TWPlayer> spectatorService = new SpectatorService<>();
    /** True during the pre-match preparation phase (select team + skill). */
    private boolean preparing = false;
    private final List<TWPlayer> preparingPlayers = new ArrayList<>();
    private final Map<UUID, Integer> selectedTeams = new HashMap<>();
    private int preparationLanes;
    /** Ticks inside the current second (the ticker fires every 5 ticks; 4 = 1 second). */
    private int prepSecondDivider = 0;
    /** Queue this match's preparation room was opened from, for start rules. */
    private GameQueue sourceQueue;

    /**
     * Mode-aware constructor used by {@link GameManager} with the values from
     * the {@link GameQueue} that started this game. When
     * {@code game.preparation_seconds} is positive, players first enter a
     * 30-second preparation lobby where they pick a team on coloured wool and
     * choose their skill. Tracks and the official match clock start only after
     * preparation ends.
     */
    public Game(List<TWPlayer> twPlayers, String arenaName, TeamMode mode, int teamSize, GameManager gameManager) {
        this(twPlayers, arenaName, gameManager.firstSlot(arenaName), mode, teamSize, gameManager);
    }

    /**
     * Slot-aware constructor. {@code arenaName} remains the template/config id;
     * {@code arenaSlot} selects the concrete world that hosts this match.
     */
    public Game(List<TWPlayer> twPlayers, String arenaName, ArenaSlot arenaSlot,
                TeamMode mode, int teamSize, GameManager gameManager) {
        this(twPlayers, arenaName, arenaSlot,
                GameModeDefinition.builtin(mode, teamSize, 0, Rulesets.current()), gameManager);
    }

    /** Fully policy-driven constructor used by {@link GameQueue}/{@link GameManager}. */
    public Game(List<TWPlayer> twPlayers, String arenaName, ArenaSlot arenaSlot,
                GameModeDefinition modeDefinition, GameManager gameManager) {
        if (arenaSlot == null) {
            throw new IllegalArgumentException("Arena '" + arenaName + "' has no configured slot");
        }
        if (modeDefinition == null) {
            throw new IllegalArgumentException("Arena '" + arenaName + "' has no game mode definition");
        }
        this.plugin = CustomConfig.getPlugin();
        this.arenaName = arenaName;
        this.arenaSlot = arenaSlot;
        this.gameManager = gameManager;
        this.modeDefinition = modeDefinition;
        this.roundPolicy = modeDefinition.roundPolicy();
        this.mode = modeDefinition.mode();
        this.teamSize = modeDefinition.teamSize();
        startGame(twPlayers);
    }

    /** Binds the queue that opened this room (start rules + countdown owner). */
    public void attachSourceQueue(GameQueue queue) {
        this.sourceQueue = queue;
    }

    /** Stable identity of this match, carried by every player's session scope. */
    public UUID getMatchId() {
        return matchId;
    }

    public String getArenaName() {
        return arenaName;
    }

    /** Queue/arena key this match was started from, used to find its live room. */
    public String getQueueKey() {
        return io.github.pako25.towerWars.game.GameQueue.queueKey(arenaName, mode);
    }

    /** Concrete world slot this match occupies; released on cleanup. */
    public ArenaSlot getArenaSlot() {
        return arenaSlot;
    }

    public String getSlotId() {
        return arenaSlot.slotId();
    }

    public String getWorldName() {
        return arenaSlot.worldName();
    }

    public GameModeDefinition getModeDefinition() {
        return modeDefinition;
    }

    /** Round-end / match-end policy for this match. */
    public RoundPolicy getRoundPolicy() {
        return roundPolicy;
    }

    /** 1-based round currently being played (1 for single-round matches). */
    public int getCurrentRound() {
        return currentRound;
    }

    /** Configured number of rounds (1 for the legacy single-round mode). */
    public int getTotalRounds() {
        return roundPolicy.totalRounds();
    }

    /** Number of rounds that have ended so far. */
    public int getRoundsCompleted() {
        return roundsCompleted;
    }

    /** Round-win ledger of this match (live, used for champion selection). */
    public RoundScoreboard getRoundScoreboard() {
        return roundScoreboard;
    }

    /**
     * Monotonic counter bumped whenever every lane is reset for a new round.
     * Tick loops compare it before/after a lane tick so a round reset triggered
     * by one mob cannot make another mob keep hitting freshly revived lanes in
     * the same game tick.
     */
    public int getRoundEpoch() {
        return roundEpoch;
    }

    /** True when this match has more than one round (game.rounds > 1). */
    public boolean isMultiRoundMatch() {
        return roundPolicy.totalRounds() > 1;
    }

    /**
     * True while a multi-round match is running a round and teardown has not
     * started. In this state a normal lane elimination only ends the round for
     * that lane: its players stay in the match (PLAYING) and are revived by
     * {@link #startNextRound()}. Forfeits and teardown paths are unaffected.
     */
    public boolean isRoundResetActive() {
        return isMultiRoundMatch() && !cleanedUp && !matchEnding && !cancelled;
    }

    public void startGame(List<TWPlayer> twPlayers) {
        try {
            int preparationSeconds = Math.max(0, Settings.getInt("game.preparation_seconds"));
            if (preparationSeconds > 0 && twPlayers != null && !twPlayers.isEmpty()) {
                startPreparation(twPlayers, preparationSeconds);
            } else {
                List<TWPlayer> ordered = gameManager.orderForTeams(twPlayers, this.mode, this.teamSize);
                initialiseTracks(modeDefinition.teamAllocator().allocate(ordered));
            }
            gameTicker = (new BukkitRunnable() {
                @Override
                public void run() {
                    tickGame();
                }
            }).runTaskTimer(plugin, 0L, 5L);
        } catch (IllegalArgumentException e) {
            plugin.getLogger().severe(e.getMessage());
            plugin.getLogger().info("The game can not proceed!");
            // Any track that already started in this constructor must be
            // released before the exception reaches GameManager.
            abortStart();
            // Rethrow so GameManager can release the queue and tell the players
            // (otherwise the arena would be marked as occupied by a game that
            // never started). Team mode can fail here e.g. on an odd player
            // count that slipped past the queue checks.
            throw e;
        } catch (RuntimeException e) {
            // Any other failure while tracks/players are being bound must not
            // leave half-started lanes behind: abort without recording a loss.
            plugin.getLogger().severe("Could not start game in '" + arenaName + "': " + e);
            abortStart();
            throw e;
        }
    }

    private void tickGame() {
        if (cleanedUp) return;
        try {
            tickGameInternal();
        } catch (RuntimeException ex) {
            plugin.getLogger().severe("Unhandled exception while ticking game in '" + arenaName + "': " + ex);
            ex.printStackTrace();
            try {
                finishAllTracks(GameEndReason.INTERNAL_ERROR, true);
            } catch (RuntimeException cleanupFailure) {
                plugin.getLogger().severe("Failed to close game after internal error: " + cleanupFailure);
                cleanup();
            }
        }
    }

    private void tickGameInternal() {
        if (preparing) {
            tickPreparation();
            return;
        }
        tickCounter++;
        // Companions act once per game-second (tickCounter advances 4x/second).
        if (tickCounter % 4 == 0) {
            try {
                companions.tick();
            } catch (RuntimeException ex) {
                plugin.getLogger().warning("Companion tick failed in '" + arenaName + "': " + ex);
            }
        }

        if (tickCounter % 4 == 0) { //vsako sekundo
            gameTimer--;
            incomeTimer--;
        }
        if (incomeTimer <= 0) { //doda income
            incomeTimer = incomeTimeout;
            for (Track track : new ArrayList<>(trackList)) {
                // Lanes eliminated for the current round of a multi-round match
                // stay in trackList but stop earning income until they revive.
                if (track.isAlive()) track.giveIncome();
            }
        }
        // 1 second = 4 game ticks (tickGame runs every 5 server ticks and
        // increments tickCounter once per run).
        int powerCreepIntervalTicks = Math.max(1, Settings.getInt("power_creep.interval_seconds")) * 4;
        if (modeDefinition.rulesetPolicy().powerCreepEnabled()
                && tickCounter % powerCreepIntervalTicks == 0) {
            for (Track track : new ArrayList<>(trackList)) {
                if (track.isAlive()) track.powerCreep();
            }
        }

        // Copy: tickTrack() can eliminate a lane (trackDied removes it from
        // trackList, ends the match or resets every lane for the next round),
        // and the forEach iterator would throw ConcurrentModificationException.
        // Breaking on a round reset avoids ticking freshly revived lanes twice
        // in the same game tick.
        int epochAtStart = roundEpoch;
        for (Track track : new ArrayList<>(trackList)) {
            track.tickTrack();
            if (cleanedUp || roundEpoch != epochAtStart) break;
        }

        if (!cleanedUp && io.github.pako25.towerWars.companion.CompanionMatchRules.shouldCloseMatch(
                hasHeadlessLanes(), hasOnlinePlayingHuman(), matchEnding, cancelled)) {
            closeCompanionOnlyMatch();
            return;
        }

        if (tickCounter >= maxTime * 4) {
            staleMate();
        }
    }

    /**
     * Releases every lane and player after the match could not be started.
     * Unranked: no win/loss is written, no result title is shown.
     */
    private void abortStart() {
        endReason = GameEndReason.START_FAILED;
        cancelled = true;
        matchEnding = true;
        for (Track track : new ArrayList<>(trackList)) {
            try {
                track.abort();
            } catch (RuntimeException ex) {
                plugin.getLogger().warning("Could not abort track in '" + arenaName + "': " + ex);
            }
        }
        cleanup();
    }

    /** Loads and validates the parts of an arena config needed before tracks exist. */
    private void loadTowerPlaceMaterial(FileConfiguration config) {
        String towerPlaceMaterialRaw = config.getString("towerPlaceMaterial");
        if (towerPlaceMaterialRaw != null) {
            towerPlaceMaterial = Material.matchMaterial(towerPlaceMaterialRaw, false);
        }
        if (towerPlaceMaterial == null) {
            throw new IllegalArgumentException("Tower place material field has an invalid value!");
        }
    }

    private World requireArenaWorld(FileConfiguration config) {
        String worldName = arenaSlot.worldName();
        // The arena's world is normally loaded at plugin startup by ArenaWorlds,
        // but a player can still join before that succeeded (missing folder, bad
        // worldName). Failing here with a readable message beats building
        // Locations on a null world and NPE-ing mid-game.
        World arenaWorld = plugin.getServer().getWorld(worldName);
        if (arenaWorld == null) {
            throw new IllegalArgumentException("Arena '" + arenaName + "' slot '" + arenaSlot.slotId()
                    + "' needs world '" + worldName
                    + "', which is not loaded. Put that world folder next to the server jar"
                    + " (it must contain level.dat) and restart.");
        }
        return arenaWorld;
    }

    private List<Location> loadTrackSpawns(FileConfiguration config, World arenaWorld) {
        List<Location> trackSpawns = new ArrayList<>();
        List<?> spawnsRaw = config.getList("trackSpawns");
        if (spawnsRaw == null)
            throw new IllegalArgumentException("Missing 'trackSpawns' section in " + arenaName + ".yml");

        for (Object spawnObj : spawnsRaw) {
            if (!(spawnObj instanceof List<?> coords) || coords.size() != 3) {
                throw new IllegalArgumentException("Invalid trackSpawn entry, skipping: " + spawnObj);
            }
            trackSpawns.add(new Location(arenaWorld, (int) coords.get(0), (int) coords.get(1), (int) coords.get(2)));
        }

        if (trackSpawns.size() > gameManager.getAllColors().size()) {
            throw new IllegalArgumentException("You can't have more than " + gameManager.getAllColors().size() + " track spawns!");
        }
        return trackSpawns;
    }

    // ------------------------------------------------------------------
    // Preparation phase (coloured-wool team selection + skill choice)
    // ------------------------------------------------------------------

    private void startPreparation(List<TWPlayer> twPlayers, int seconds) {
        FileConfiguration config = CustomConfig.getFileConfiguration(arenaName);
        loadTowerPlaceMaterial(config);
        World arenaWorld = requireArenaWorld(config);
        List<Location> spawns = loadTrackSpawns(config, arenaWorld);
        if (spawns.isEmpty()) {
            throw new IllegalArgumentException("Arena '" + arenaName + "' has no track spawns for preparation.");
        }
        this.preparationLanes = spawns.size();
        if (twPlayers.size() > preparationLanes * teamSize) {
            throw new IllegalArgumentException("Too many players for preparation: " + twPlayers.size()
                    + " > " + preparationLanes + " x " + teamSize);
        }
        // Normally closeTrack/gameEnd clean everything, but an error or a jar
        // from an older session may have left battle entities in the world.
        // Sweep the arena footprint before entering the preparation phase in
        // the map itself.
        // Skip the sweep when another live game shares this world.
        if (!anotherGameUsesWorld(arenaWorld)) {
            int removed = ArenaBattlefieldCleaner.cleanupArena(plugin, arenaWorld, spawns, arenaName);
            plugin.getLogger().info("Preparation battlefield sweep for '" + arenaName
                    + "' removed " + removed + " stale battle entities.");
        }

        Location waitingSpot = ArenaWaitingSpot.resolve(arenaName, arenaWorld);
        if (waitingSpot == null) {
            throw new IllegalArgumentException("Arena '" + arenaName + "' has no waiting spot for preparation.");
        }

        preparing = true;
        preparingPlayers.clear();
        selectedTeams.clear();
        for (TWPlayer twPlayer : twPlayers) {
            if (twPlayer != null && twPlayer.getPlayer() != null && twPlayer.getPlayer().isOnline()) {
                preparingPlayers.add(twPlayer);
            }
        }
        if (preparingPlayers.isEmpty()) {
            throw new IllegalArgumentException("No online players entered preparation for " + arenaName);
        }

        prepSecondDivider = 0;
        // One merged room: matchmaking and preparation are the same phase.
        this.prepRoom = new PrepRoom(preparationLanes, teamSize, seconds);
        this.prepRoom.setCompanions(io.github.pako25.towerWars.companion.CompanionSettings.count());
        for (TWPlayer twPlayer : preparingPlayers) {
            twPlayer.enterPreparation(this);
            twPlayer.getPlayer().teleport(waitingSpot);
            givePreparationItems(twPlayer);
            prepRoom.addPlayer(twPlayer.getPlayer().getUniqueId());
        }
        for (TWPlayer twPlayer : preparingPlayers) {
            twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "prep.started", seconds));
            sendPreparationActionBar(twPlayer, seconds);
        }
    }

    /**
     * Adds one more player to a preparation room that is already running.
     *
     * <p>This is what makes matchmaking and preparation run in parallel: the
     * room is created by the first player who queues, and everyone who joins the
     * queue afterwards lands straight in the same live room until its countdown
     * ends, instead of waiting for a separate "match found" step.</p>
     *
     * @return true when the player is now a preparation participant
     */
    public boolean joinPreparation(TWPlayer twPlayer) {
        if (!preparing || prepRoom == null || twPlayer == null || twPlayer.getPlayer() == null) return false;
        if (!twPlayer.getPlayer().isOnline()) return false;
        if (preparingPlayers.contains(twPlayer)) return true;
        if (preparingPlayers.size() >= preparationLanes * teamSize) return false;
        preparingPlayers.add(twPlayer);
        twPlayer.enterPreparation(this);
        Location waitingSpot = ArenaWaitingSpot.resolve(arenaName, requireArenaWorld(
                CustomConfig.getFileConfiguration(arenaName)));
        if (waitingSpot != null) twPlayer.getPlayer().teleport(waitingSpot);
        givePreparationItems(twPlayer);
        prepRoom.addPlayer(twPlayer.getPlayer().getUniqueId());
        twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "prep.room.joined",
                Math.max(0, prepRoom.secondsLeft())));
        sendPreparationActionBar(twPlayer, prepRoom == null ? 0 : Math.max(0, prepRoom.secondsLeft()));
        for (TWPlayer other : new ArrayList<>(preparingPlayers)) {
            if (other == twPlayer || other.getPlayer() == null || !other.getPlayer().isOnline()) continue;
            other.getPlayer().sendMessage(Lang.c(other.getPlayer(), "prep.room.player_joined",
                    twPlayer.getPlayer().displayName(), preparingPlayers.size()));
            refreshPrepRoom(other);
        }
        return true;
    }

    /** Number of real players currently in this match's preparation room. */
    public int getPreparingPlayerCount() {
        return preparingPlayers.size();
    }

    /** Hands out the skill book, coloured wool team selectors and the leave clock inside the map. */
    private void givePreparationItems(TWPlayer twPlayer) {
        Player player = twPlayer.getPlayer();
        JavaPlugin plugin = CustomConfig.getPlugin();
        if (player == null || plugin == null) return;
        player.getInventory().clear();
        GameQueue.giveLeaveItem(twPlayer);
        // Restored: the standalone skill-selector book (right-click opens the
        // skill menu) alongside the preparation-room item and the leave clock.
        GameQueue.givePreparationSkillItem(twPlayer);
        givePrepMenuItem(twPlayer);
    }

    /**
     * Hands out the right-click opener for the preparation GUI.
     *
     * <p>Deliberately an item instead of an auto-opened inventory: like the
     * ZombiesAA settings item, the player decides when to look at the room, can
     * close it with ESC and keep moving/watching, and is never locked in.</p>
     */
    private void givePrepMenuItem(TWPlayer twPlayer) {
        Player player = twPlayer.getPlayer();
        if (player == null) return;
        ItemStack item = new ItemStack(Material.COMPARATOR, 1);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(Lang.c(player, "prep.menu.item_name"));
            meta.lore(io.github.pako25.towerWars.util.ItemText.plainLore(Lang.list(player, "prep.menu.item_lore")));
            item.setItemMeta(meta);
        }
        ItemIdentity.mark(item, plugin, ItemIdentity.PREPARATION_MENU);
        // Slot 1: slot 0 belongs to the restored skill-selector book.
        player.getInventory().setItem(1, item);
    }

    /** Opens the 54-slot preparation container for one participant. */
    public void openPrepRoom(TWPlayer twPlayer) {
        if (prepRoom == null || twPlayer == null || twPlayer.getPlayer() == null) return;
        if (!twPlayer.getPlayer().isOnline()) return;
        twPlayer.getPlayer().openInventory(new PrepRoomMenu(plugin, twPlayer, prepRoom).getInventory());
    }

    /**
     * Re-renders the room only if the player already has it open.
     *
     * <p>Never opens it for them: the room is a normal container the player
     * opens and closes at will with the comparator item / ESC.</p>
     */
    public void refreshPrepRoom(TWPlayer twPlayer) {
        if (prepRoom == null || twPlayer == null || twPlayer.getPlayer() == null) return;
        Player player = twPlayer.getPlayer();
        if (!player.isOnline()) return;
        if (player.getOpenInventory().getTopInventory().getHolder(false) instanceof PrepRoomMenu menu
                && menu.getOwnerUuid().equals(player.getUniqueId())) {
            menu.loadInventory();
        }
    }

    /** The live preparation room, or null outside the preparation phase. */
    public PrepRoom getPrepRoom() {
        return prepRoom;
    }

    /** Confirm button: shorten the remaining countdown to a short grace. */
    public void requestEarlyStart() {
        if (!preparing || prepRoom == null) return;
        prepRoom.skipTo(1);
    }

    private void tickPreparation() {
        if (!preparing) return;
        if (preparingPlayers.isEmpty()) {
            cleanup();
            return;
        }
        // The preparation room's own clock is the ONLY countdown (ZombiesAA
        // style): matchmaking and preparation are one phase, so there is no
        // separate queue timer to bridge. The ticker fires every 5 ticks, so
        // four calls make one second.
        prepSecondDivider++;
        boolean roomReady = false;
        if (prepSecondDivider >= 4) {
            prepSecondDivider = 0;
            roomReady = prepRoom != null && prepRoom.tickSecond();
        }
        int secondsLeft = prepRoom == null ? 0 : Math.max(0, prepRoom.secondsLeft());

        if (roomReady || secondsLeft <= 0) {
            finishPreparation();
            return;
        }
        boolean announce = secondsLeft == 10 || (secondsLeft >= 1 && secondsLeft <= 5);
        for (TWPlayer twPlayer : new ArrayList<>(preparingPlayers)) {
            if (twPlayer.getPlayer() == null || !twPlayer.getPlayer().isOnline()) continue;
            sendPreparationActionBar(twPlayer, secondsLeft);
            // Refresh only an already-open container, in place: the room is never
            // forced on the player and a closed room stays closed.
            refreshPrepRoom(twPlayer);
            if (announce) {
                twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "prep.countdown", secondsLeft));
            }
        }
    }

    private void sendPreparationActionBar(TWPlayer twPlayer, int secondsLeft) {
        if (twPlayer == null || twPlayer.getPlayer() == null) return;
        Integer lane = selectedTeams.get(twPlayer.getPlayer().getUniqueId());
        Component team = lane == null
                ? Lang.c(twPlayer.getPlayer(), "prep.team_none")
                : teamLabel(twPlayer, lane);
        twPlayer.getPlayer().sendActionBar(Lang.c(twPlayer.getPlayer(), "prep.actionbar", secondsLeft, team));
    }

    private Component teamLabel(TWPlayer twPlayer, int lane) {
        List<NamedTextColor> colors = gameManager.getAllColors();
        if (lane < 0 || lane >= colors.size()) return Component.text(String.valueOf(lane));
        NamedTextColor color = colors.get(lane);
        return Sidebar.colorNameComponent(twPlayer.getPlayer(), color);
    }

    public boolean isPreparing() {
        return preparing;
    }

    /**
     * Right-click handler for a coloured wool block. In team mode the whole
     * party is moved together whenever it fits, so a party does not get split
     * merely because its second member clicked a moment later.
     */
    public boolean selectTeam(TWPlayer twPlayer, int lane) {
        if (!preparing || twPlayer == null || lane < 0 || lane >= preparationLanes) return false;
        if (!preparingPlayers.contains(twPlayer)) return false;

        List<TWPlayer> affected = new ArrayList<>();
        if (mode == TeamMode.TEAM) {
            for (UUID memberId : gameManager.partyMembersOf(twPlayer.getPlayer().getUniqueId())) {
                TWPlayer member = findPreparingPlayer(memberId);
                if (member != null) affected.add(member);
            }
        }
        if (!affected.contains(twPlayer)) affected.add(twPlayer);

        int occupiedByOthers = 0;
        for (TWPlayer other : preparingPlayers) {
            if (!affected.contains(other) && Integer.valueOf(lane).equals(selectedTeams.get(other.getPlayer().getUniqueId()))) {
                occupiedByOthers++;
            }
        }
        if (occupiedByOthers + affected.size() > teamSize) {
            twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "prep.team_full",
                    teamLabel(twPlayer, lane), teamSize));
            return false;
        }

        int total = occupiedByOthers + affected.size();
        for (TWPlayer member : affected) {
            selectedTeams.put(member.getPlayer().getUniqueId(), lane);
            member.getPlayer().sendMessage(Lang.c(member.getPlayer(), "prep.team_selected",
                    teamLabel(member, lane), total, teamSize));
            sendPreparationActionBar(member, prepRoom == null ? 0 : Math.max(0, prepRoom.secondsLeft()));
        }
        return true;
    }

    private TWPlayer findPreparingPlayer(UUID uuid) {
        for (TWPlayer candidate : preparingPlayers) {
            if (candidate.getPlayer() != null && candidate.getPlayer().getUniqueId().equals(uuid)) return candidate;
        }
        return null;
    }

    private boolean anotherGameUsesWorld(World world) {
        for (Game other : gameManager.getGames()) {
            if (other == this) continue;
            for (Track track : other.getTrackList()) {
                if (world.equals(track.getTrackSpawn().getWorld())) return true;
            }
        }
        return false;
    }

    /** Called by GameManager when a participant leaves or disconnects during preparation. */
    public void removePreparingPlayer(TWPlayer twPlayer, boolean restoreLocation) {
        if (!preparing || twPlayer == null) return;
        preparingPlayers.remove(twPlayer);
        selectedTeams.remove(twPlayer.getPlayer().getUniqueId());
        if (prepRoom != null) prepRoom.removePlayer(twPlayer.getPlayer().getUniqueId());
        twPlayer.exitPreparation(restoreLocation);
        if (preparingPlayers.isEmpty()) {
            cleanup();
            return;
        }
        for (TWPlayer remaining : preparingPlayers) {
            sendPreparationActionBar(remaining, prepRoom == null ? 0 : Math.max(0, prepRoom.secondsLeft()));
        }
    }

    /**
     * Countdown reached zero with too few players to satisfy the queue's start
     * rule: cancel the room, return everyone to the lobby with a clear message.
     */
    private void cancelPreparation() {
        if (prepRoom != null) prepRoom.close();
        for (TWPlayer twPlayer : new ArrayList<>(preparingPlayers)) {
            if (twPlayer.getPlayer() != null && twPlayer.getPlayer().isOnline()) {
                twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "prep.cancelled_min_players"));
            }
            twPlayer.exitPreparation(true);
        }
        preparingPlayers.clear();
        selectedTeams.clear();
        cleanup();
    }

    private void finishPreparation() {
        if (!preparing) return;
        preparing = false;
        if (prepRoom != null) prepRoom.close();
        List<TWPlayer> participants = new ArrayList<>();
        for (TWPlayer twPlayer : preparingPlayers) {
            if (twPlayer.getPlayer() != null && twPlayer.getPlayer().isOnline()) participants.add(twPlayer);
            else if (twPlayer.getPlayer() != null) selectedTeams.remove(twPlayer.getPlayer().getUniqueId());
        }
        if (participants.isEmpty()) {
            preparingPlayers.clear();
            selectedTeams.clear();
            cleanup();
            return;
        }
        // The room's countdown has run out: only start when the queue's start
        // rule is satisfied, otherwise cancel the room and return everyone to
        // the lobby (ZombiesAA style: the countdown can always resolve, it
        // never stalls at zero).
        if (sourceQueue != null && !sourceQueue.isStartable()) {
            cancelPreparation();
            return;
        }

        Map<UUID, Integer> explicitlyChosen = new HashMap<>(selectedTeams);
        if (prepRoom != null) {
            for (TWPlayer participant : participants) {
                PrepSelections selection = prepRoom.selections(participant.getPlayer().getUniqueId());
                if (selection != null && selection.lane() >= 0) {
                    explicitlyChosen.put(participant.getPlayer().getUniqueId(), selection.lane());
                }
            }
        }
        List<List<TWPlayer>> teams;
        try {
            teams = TeamSelectionRules.finalizeAssignments(preparationLanes, teamSize, participants,
                    p -> selectedTeams.get(p.getPlayer().getUniqueId()),
                    p -> {
                        List<TWPlayer> partyMembers = new ArrayList<>();
                        for (UUID uuid : gameManager.partyMembersOf(p.getPlayer().getUniqueId())) {
                            for (TWPlayer candidate : participants) {
                                if (candidate.getPlayer().getUniqueId().equals(uuid)) {
                                    partyMembers.add(candidate);
                                    break;
                                }
                            }
                        }
                        return partyMembers;
                    });
        } catch (RuntimeException ex) {
            plugin.getLogger().severe("Could not assign teams after preparation: " + ex.getMessage());
            ex.printStackTrace();
            for (TWPlayer twPlayer : participants) {
                twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "game.server_error"));
                twPlayer.exitPreparation(true);
            }
            preparingPlayers.clear();
            selectedTeams.clear();
            cleanup();
            return;
        }

        for (int lane = 0; lane < teams.size(); lane++) {
            for (TWPlayer twPlayer : teams.get(lane)) {
                if (!explicitlyChosen.containsKey(twPlayer.getPlayer().getUniqueId())) {
                    twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "prep.auto_assigned",
                            teamLabel(twPlayer, lane)));
                }
                if (twPlayer.getPlayer().isOnline()) twPlayer.getPlayer().sendActionBar(Component.empty());
            }
        }

        try {
            initialiseTracks(teams);
        } catch (RuntimeException ex) {
            plugin.getLogger().severe("Could not start match after preparation: " + ex);
            ex.printStackTrace();
            for (TWPlayer twPlayer : participants) {
                if (twPlayer.isPreparing()) {
                    twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "game.server_error"));
                    twPlayer.exitPreparation(true);
                }
            }
            cleanup();
            return;
        }
        // The match clock and every lane are now live: announce the start.
        gameManager.gameStarted(this);
        // The room is a live match now: drop the matchmaking queue so a later
        // join creates a fresh queue instead of reusing this player list.
        GameQueue finishedQueue = sourceQueue;
        sourceQueue = null;
        if (finishedQueue != null) gameManager.releaseQueue(finishedQueue);
        preparingPlayers.clear();
        selectedTeams.clear();
    }

    private void initialiseTracks(List<List<TWPlayer>> teams) throws IllegalArgumentException {
        FileConfiguration config = CustomConfig.getFileConfiguration(arenaName);
        loadTowerPlaceMaterial(config);
        World arenaWorld = requireArenaWorld(config);
        List<Location> trackSpawns = loadTrackSpawns(config, arenaWorld);
        if (teams.size() > trackSpawns.size()) {
            throw new IllegalArgumentException("You can't have more teams/players than track spawns! ("
                    + teams.size() + " > " + trackSpawns.size() + ")");
        }

        List<NamedTextColor> colors = gameManager.getAllColors();
        // The loop index doubles as the lane index: it is the position of this
        // lane's spawn inside the arena's trackSpawns list, which is exactly the
        // order trackBoundsPerLane is written in. Empty lanes simply get no Track.
        for (int laneIndex = 0; laneIndex < teams.size(); laneIndex++) {
            List<TWPlayer> team = teams.get(laneIndex);
            if (team == null || team.isEmpty()) continue;
            Track track = new Track(trackSpawns.get(laneIndex), plugin, team, this, arenaName,
                    colors.get(laneIndex), laneIndex);
            trackList.add(track);
        }
        // Fill remaining free lanes with headless companion lanes so a solo queue
        // becomes a full multi-lane match. Real lanes always win.
        int companionsWanted = 0;
        if (io.github.pako25.towerWars.companion.CompanionSettings.enabled()
                && io.github.pako25.towerWars.companion.CompanionSettings.supportsMode(mode)) {
            companionsWanted = prepRoom != null
                    ? prepRoom.companions()
                    : io.github.pako25.towerWars.companion.CompanionSettings.count();
        }
        for (int laneIndex = 0; laneIndex < trackSpawns.size() && companionsWanted > 0; laneIndex++) {
            boolean taken = false;
            for (Track existingTrack : trackList) {
                if (existingTrack.getTrackIndex() == laneIndex) {
                    taken = true;
                    break;
                }
            }
            if (taken) continue;
            Track track = new Track(trackSpawns.get(laneIndex), plugin, List.of(), this, arenaName,
                    colors.get(laneIndex), laneIndex);
            trackList.add(track);
            companionsWanted--;
        }
        companions.attachToEmptyLanes();
        trackList.forEach(Track::gameStart);
        for (Track track : trackList) {
            roundScoreboard.registerLane(track.getUUID());
        }
        // The legacy single-round match keeps its exact message sequence
        // ("game.started" only); multi-round matches announce round 1/ N too.
        if (isMultiRoundMatch()) {
            broadcastRoundStarted();
        }
    }

    public void sendMonstersFrom(UUID trackUUID, MobType mobType, io.github.pako25.towerWars.arena.MobSummoner summoner) {
        for (Track track : trackList) {
            if (!track.getUUID().equals(trackUUID) && track.isAlive()) {
                track.summonMob(mobType, summoner);
            }
        }
    }

    public void giveLiveToOthers(UUID trackUUID, NamedTextColor fromColor, MobType causeType) {
        for (Track track : trackList) {
            if (track.getUUID().equals(trackUUID) && track.isAlive()) {
                track.gainLive(fromColor, causeType);
            }
            //track.gainLive(); //ODSTRANI
        }
        trackList.forEach(Track::updateSidebar);
    }

    /** Legacy hook: treats the lane as leaving the match (single-round/forfeit path). */
    public void trackDied(Track deadTrack) {
        trackDied(deadTrack, false);
    }

    /**
     * Records one lane leaving the current round (or the whole match).
     *
     * <p>When the lane is a normal elimination in a multi-round match
     * ({@code keepInMatch=true}) it stays in {@link #trackList} with
     * {@code alive=false} so the next round can revive it together with its
     * members and economy. In every other case the lane is removed from
     * {@link #trackList} like the original single-round loop did.</p>
     *
     * <p>Round-end and match-end are decided exclusively by the configured
     * {@link RoundPolicy}: the round is over once
     * {@link RoundPolicy#isRoundOver(int)} says so for the surviving lane
     * count, and the whole match is over once
     * {@link RoundPolicy#isMatchOver(int, int)} agrees after the round has been
     * recorded.</p>
     */
    public void trackDied(Track deadTrack, boolean keepInMatch) {
        NamedTextColor deadColor = deadTrack.getColor();
        eliminations++;
        roundEliminations++;
        boolean genuineElimination = !cancelled && !matchEnding;
        List<UUID> eliminatedPlayerIds = new ArrayList<>();
        for (TWPlayer member : deadTrack.getMembers()) {
            if (member != null && member.id() != null) eliminatedPlayerIds.add(member.id());
        }
        // One thunder cue to the whole match; individual win/loss cues are
        // played per player from TWPlayer.gameEnd(), or deferred until the
        // match ends in a multi-round match.
        if (!cancelled) playSound(SoundCue.LANE_ELIMINATED);

        if (keepInMatch) {
            for (Track track : new ArrayList<>(trackList)) {
                if (track != deadTrack) notifyLaneLost(track, deadColor);
            }
        } else {
            Iterator<Track> iterator = trackList.iterator();
            while (iterator.hasNext()) {
                Track track = iterator.next();
                if (track.equals(deadTrack)) {
                    iterator.remove();
                } else {
                    notifyLaneLost(track, deadColor);
                }
            }
        }
        int remainingAlive = countAliveTracks();
        if (genuineElimination) {
            GameEvents.fire(new TowerWarsLaneEliminatedEvent(matchId, arenaName, deadTrack.getUUID(),
                    deadTrack.getTrackIndex(), ApiSnapshots.colorName(deadColor), eliminatedPlayerIds,
                    remainingAlive));
        }
        if (io.github.pako25.towerWars.companion.CompanionMatchRules.shouldCloseMatch(
                hasHeadlessLanes(), hasOnlinePlayingHuman(), matchEnding, cancelled)) {
            closeCompanionOnlyMatch();
            return;
        }
        // Only a genuine result may trigger the round/match end path. During a
        // timeout/shutdown/admin abort every track is closed by
        // finishAllTracks(), which has already set matchEnding/cancelled; a
        // second round-end pass here would overwrite the reason and award a
        // win on an unranked ending.
        if (matchEnding || cancelled) {
            // Keep the legacy teardown side effects of the original loop.
            if (!trackList.isEmpty()) {
                powerCreepSurvivors();
            } else if (!cleanedUp && tickCounter < maxTime * 4) {
                cleanup();
            }
            return;
        }
        if (roundPolicy.isRoundOver(remainingAlive) && tickCounter < maxTime * 4) {
            resolveRoundEnd();
            return;
        }
        if (!trackList.isEmpty()) {
            // 0.3.1/0.4: "The re-stock speed is increased over time as well as
            // with each team elimination from the game."
            powerCreepSurvivors();
        } else if (tickCounter < maxTime * 4) {
            // Single-player game (force-started with queue.min_players not
            // reached): the only lane just died, so there is no survivor to
            // call gameEnd() on. Without this the arena would stay marked as
            // in-use until maxTime expires.
            cleanup();
        }
    }

    /** Tells every member of a surviving lane (in their own locale) that a lane was eliminated. */
    private void notifyLaneLost(Track track, NamedTextColor deadColor) {
        if (track.getMembers().isEmpty()) return;
        for (TWPlayer member : track.getMembers()) {
            if (member == null || !member.isOnline() || member.getPlayer() == null) continue;
            Player player = member.getPlayer();
            player.sendMessage(Lang.c(player, "game.lane_lost",
                    Sidebar.colorNameComponent(player, deadColor)));
        }
    }

    /**
     * One-lane elimination, once {@link RoundPolicy#isRoundOver(int)} holds:
     * records the round result (winner and round score), then either ends the
     * whole match or resets every lane still in the match for the next round.
     */
    private void resolveRoundEnd() {
        int alive = countAliveTracks();
        Track roundWinner = alive == 1 ? firstAliveTrack() : null;
        roundsCompleted++;
        roundScoreboard.recordRound(roundWinner == null ? null : roundWinner.getUUID());
        if (!RoundResetRules.shouldStartNextRound(roundPolicy, roundsCompleted, alive)) {
            if (isMultiRoundMatch()) {
                finishMultiRoundMatch();
            } else {
                // Original single-round teardown (spectator/last-lane winner
                // settlement) stays exactly as it was.
                gameEnd();
            }
            return;
        }
        // Multi-round match, another round to play.
        try {
            broadcastRoundEnded(roundWinner);
            startNextRound();
        } catch (RuntimeException ex) {
            plugin.getLogger().severe("Could not start the next round in '" + arenaName + "': " + ex);
            ex.printStackTrace();
            finishAllTracks(GameEndReason.INTERNAL_ERROR, true);
        }
    }

    /**
     * Resets every lane that is still in the match and starts the next round.
     * Team membership, TeamState economy, stock, inventory and the players'
     * PLAYING sessions are preserved by {@link Track#resetForNextRound(int)}.
     */
    private void startNextRound() {
        roundEpoch++;
        roundEliminations = 0;
        currentRound = RoundResetRules.nextRoundNumber(currentRound, roundPolicy.totalRounds());
        // Summon protection restarts with every round (round 1 uses tick 1).
        roundStartTick = tickCounter;
        // Give the first passive income of the new round its configured delay.
        incomeTimer = RoundResetRules.firstIncomeDelaySeconds(
                Settings.getInt("game.first_income_delay_seconds"));
        int initialLives = RoundResetRules.initialLives(Settings.getInt("game.lives"));
        for (Track track : new ArrayList<>(trackList)) {
            track.resetForNextRound(initialLives);
        }
        broadcastRoundStarted();
    }

    /**
     * Ends a multi-round match after its last round (or when no lane is left).
     *
     * <p>Champion = lane with the most round wins among the lanes still in the
     * match; ties are broken by the most recent round winner, then remaining
     * lives, then arena lane order (see {@code RoundOutcomeRules}). Forfeited
     * lanes are no longer in {@link #trackList} and are not eligible. A match
     * without any round win has no champion. The champion lane is written to
     * the existing match result ({@link #getWinnerLaneId()} /
     * {@link #getWinnerPlayerIds()} / {@code TowerWarsGameEndEvent}); every
     * lane still in the match is settled exactly once: champion members win,
     * everyone else loses. The arena is released by {@link #cleanup()} only
     * after all lanes have been settled.</p>
     */
    private void finishMultiRoundMatch() {
        if (cleanedUp || matchEnding || cancelled) return;
        matchEnding = true;
        endReason = GameEndReason.LAST_LANE_STANDING;
        Track champion = null;
        try {
            List<UUID> eligible = new ArrayList<>();
            Map<UUID, Integer> livesByLane = new HashMap<>();
            for (Track track : trackList) {
                eligible.add(track.getUUID());
                livesByLane.put(track.getUUID(), track.getLives());
            }
            UUID championId = roundScoreboard.champion(eligible, laneId -> livesByLane.getOrDefault(laneId, 0));
            if (championId != null) {
                for (Track track : trackList) {
                    if (track.getUUID().equals(championId)) {
                        champion = track;
                        break;
                    }
                }
            }
            if (champion != null) {
                winnerLaneId = champion.getUUID();
                List<UUID> ids = new ArrayList<>();
                for (TWPlayer member : champion.getMembers()) {
                    if (member != null && member.id() != null) ids.add(member.id());
                }
                winnerPlayerIds = List.copyOf(ids);
                broadcastChampion(champion);
            }
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("Could not finish multi-round match in '" + arenaName + "': " + ex);
            champion = null;
        }
        if (champion != null) {
            // Victory settlement: show the final titles and keep the champion
            // inside the arena for the stay window, then settle every lane.
            beginVictorySettlement(champion);
            return;
        }
        // No champion (everyone died or forfeited): settle every lane as a
        // loser immediately, exactly like the old immediate teardown.
        settleVictory();
    }

    private int countAliveTracks() {
        int alive = 0;
        for (Track track : trackList) {
            if (track.isAlive()) alive++;
        }
        return alive;
    }

    private Track firstAliveTrack() {
        for (Track track : trackList) {
            if (track.isAlive()) return track;
        }
        return null;
    }

    /**
     * Permanently removes a lane that already left the current round from the
     * match (its last/only member forfeited while waiting for the next round).
     * The alive count does not change, so this never ends the round.
     */
    public void forgetRetiredTrack(Track track) {
        if (track == null || !trackList.remove(track)) return;
        for (Track other : new ArrayList<>(trackList)) {
            other.updateSidebar();
        }
    }

    /** Broadcasts the round-start message in each recipient's own locale. */
    private void broadcastRoundStarted() {
        if (!isMultiRoundMatch()) return;
        for (Track track : new ArrayList<>(trackList)) {
            for (TWPlayer member : track.getMembers()) {
                if (member == null || !member.isOnline() || member.getPlayer() == null) continue;
                Player player = member.getPlayer();
                player.sendMessage(Lang.c(player, "game.round_started",
                        currentRound, roundPolicy.totalRounds()));
            }
        }
    }

    /** Broadcasts the finished-round result and the round-win score to every participant. */
    private void broadcastRoundEnded(Track roundWinner) {
        for (Track track : new ArrayList<>(trackList)) {
            for (TWPlayer member : track.getMembers()) {
                if (member == null || !member.isOnline() || member.getPlayer() == null) continue;
                Player player = member.getPlayer();
                if (roundWinner != null) {
                    player.sendMessage(Lang.c(player, "game.round_ended", roundsCompleted,
                            Sidebar.colorNameComponent(player, roundWinner.getColor())));
                }
                player.sendMessage(Lang.c(player, "game.round_score", roundScoreLine(player)));
            }
        }
    }

    /** Renders all current lanes' round wins in lane order, localised for {@code viewer}. */
    private Component roundScoreLine(Player viewer) {
        Component line = Component.empty();
        boolean first = true;
        for (Track track : trackList) {
            if (!first) line = line.append(Component.text(", ", NamedTextColor.GRAY));
            first = false;
            int wins = roundScoreboard.winsOf(track.getUUID());
            Component laneLabel = track.getMembers().isEmpty()
                    ? Component.text(companionLabel(track), NamedTextColor.GRAY)
                    : Sidebar.colorNameComponent(viewer, track.getColor());
            line = line.append(laneLabel)
                    .append(Component.text(" " + wins, NamedTextColor.YELLOW));
        }
        return line;
    }

    /** Announces the overall champion before every lane is settled. */
    /** Display label of a player-less companion lane. */
    private String companionLabel(Track track) {
        io.github.pako25.towerWars.companion.CompanionLane lane = companions.get(track.getTrackIndex());
        return lane == null ? "Bot" : lane.getName();
    }

    private void broadcastChampion(Track champion) {
        int wins = roundScoreboard.winsOf(champion.getUUID());
        for (Track track : new ArrayList<>(trackList)) {
            for (TWPlayer member : track.getMembers()) {
                if (member == null || !member.isOnline() || member.getPlayer() == null) continue;
                Player player = member.getPlayer();
                player.sendMessage(Lang.c(player, "game.round_champion",
                        Sidebar.colorNameComponent(player, champion.getColor()), wins));
            }
        }
    }

    /**
     * Whether the members of {@code deadTrack} should watch the rest of this
     * game instead of returning to the lobby immediately. Only true while the
     * match genuinely continues without them: two or more other lanes must
     * still be alive. With just the winner left (or while the game is already
     * ending / cancelled) the old immediate-lobby behaviour is kept.
     *
     * <p>Multi-round matches never send eliminated lanes to spectator mode:
     * their players stay in the arena and are revived next round.</p>
     *
     * <p>Called by {@link Track#closeTrack()} while the dead lane is still in
     * {@link #trackList} but already marked not alive, so it is excluded by
     * identity.</p>
     */
    public boolean shouldSpectateAfterElimination(Track deadTrack) {
        if (cancelled || cleanedUp || matchEnding) return false;
        if (isMultiRoundMatch()) return false;
        int otherAliveTracks = 0;
        for (Track track : trackList) {
            if (track != deadTrack && track.isAlive()) otherAliveTracks++;
        }
        return SpectatorRules.shouldSpectate(otherAliveTracks, matchEnding, cancelled);
    }

    /**
     * Registers a player who just entered spectator mode for this match.
     * Rejects anyone not actually in {@link io.github.pako25.towerWars.domain.session.SessionState#SPECTATING}
     * or already bound to another match.
     */
    public boolean addSpectator(TWPlayer twPlayer) {
        if (twPlayer == null || twPlayer.state() != io.github.pako25.towerWars.domain.session.SessionState.SPECTATING) {
            return false;
        }
        return spectatorService.enter(matchId, twPlayer);
    }

    /** Removes a spectator who left on their own or disconnected. */
    public void removeSpectator(TWPlayer twPlayer) {
        spectatorService.leave(twPlayer);
    }

    /** Players currently watching this match after being eliminated. */
    public List<TWPlayer> getSpectators() {
        return spectatorService.spectatorsOf(matchId);
    }

    /** Bidirectional spectator registry for this match (read-only access). */
    public SpectatorService<TWPlayer> spectatorService() {
        return spectatorService;
    }

    /**
     * "Monsters are getting stronger" also fires when a player/team is
     * eliminated (0.3.1), not only on the 2.5 minute timer.
     */
    private void powerCreepSurvivors() {
        if (!modeDefinition.rulesetPolicy().powerCreepEnabled()) return;
        for (Track track : new ArrayList<>(trackList)) {
            // Lanes eliminated for the current round are still in trackList in a
            // multi-round match but must not be power-crept until revived.
            if (track.isAlive()) track.powerCreep();
        }
    }

    private void gameEnd() {
        if (cleanedUp || matchEnding || cancelled) return;
        endReason = GameEndReason.LAST_LANE_STANDING;
        Track winner = null;
        try {
            if (!trackList.isEmpty()) {
                Track last = trackList.getFirst();
                if (last.isAlive()) {
                    winner = last;
                    winnerLaneId = last.getUUID();
                    List<UUID> ids = new ArrayList<>();
                    for (TWPlayer member : last.getMembers()) {
                        if (member != null && member.id() != null) ids.add(member.id());
                    }
                    winnerPlayerIds = List.copyOf(ids);
                }
            }
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("Could not resolve the last lane in '" + arenaName + "': " + ex);
            winner = null;
        } finally {
            if (winner == null) {
                // Even if a lane or tower cleanup hook fails, the arena must
                // be released and the ticker stopped so it can host the next
                // game. A resolved winner goes through the settlement window
                // below instead of tearing down immediately.
                cleanup();
            }
        }
        if (winner != null) {
            beginVictorySettlement(winner);
        }
    }

    /** Seconds the winning lane stays inside the arena after the final victory. */
    private static final int VICTORY_SETTLEMENT_SECONDS = 6;

    /**
     * Opens the victory settlement window: the match result is already fixed
     * (winner recorded), gameplay is frozen and the final titles play. After
     * the window the normal per-lane settlement and arena release run via
     * {@link #settleVictory()}.
     */
    private void beginVictorySettlement(Track champion) {
        matchEnding = true;
        if (gameTicker != null) {
            gameTicker.cancel();
            gameTicker = null;
        }
        broadcastVictorySettlement(champion);
        settlementTask = plugin.getServer().getScheduler().runTaskLater(plugin, this::settleVictory,
                VICTORY_SETTLEMENT_SECONDS * 20L);
    }

    /** Green "you won" title for the champion lane; wait hint for still-seated losers. */
    private void broadcastVictorySettlement(Track champion) {
        for (Track track : new ArrayList<>(trackList)) {
            boolean winnerLane = track == champion;
            for (TWPlayer member : track.getMembers()) {
                if (member == null || !member.isOnline() || member.getPlayer() == null) continue;
                Player player = member.getPlayer();
                if (winnerLane) {
                    player.showTitle(Title.title(
                            Lang.c(player, track.isTeam() ? "teams.won" : "game.won"),
                            Lang.c(player, "game.won_subtitle"),
                            Title.DEFAULT_TIMES));
                    GameSounds.play(player, SoundCue.VICTORY);
                } else if (isMultiRoundMatch()) {
                    // Round-eliminated lanes are still seated in the arena and
                    // only learn the match is over now; spectators already saw
                    // their loss when they were eliminated.
                    player.showTitle(Title.title(
                            Lang.c(player, track.isTeam() ? "teams.lost" : "game.lost"),
                            Lang.c(player, "game.lost_subtitle"),
                            Title.DEFAULT_TIMES));
                }
            }
        }
    }

    /**
     * Settles every lane after the victory window (or immediately when no
     * champion exists): champion members win, everyone else loses, then the
     * arena is released via {@link #cleanup()}.
     */
    private void settleVictory() {
        settlementTask = null;
        if (cleanedUp) return;
        try {
            Track champion = null;
            if (winnerLaneId != null) {
                for (Track track : trackList) {
                    if (track.getUUID().equals(winnerLaneId)) {
                        champion = track;
                        break;
                    }
                }
            }
            for (Track track : new ArrayList<>(trackList)) {
                try {
                    if (isMultiRoundMatch()) {
                        track.finishMatch(track == champion);
                    } else if (track.isAlive()) {
                        track.closeTrack();
                    } else {
                        track.finishMatch(false);
                    }
                } catch (RuntimeException ex) {
                    plugin.getLogger().warning("Could not settle lane in '" + arenaName + "': " + ex);
                }
            }
        } finally {
            // Even if a lane settlement hook fails, the arena must be released
            // and the ticker stopped so it can host the next match.
            cleanup();
        }
    }

    /** True while this match can still accept a forcejoin (prep room or running match). */
    public boolean acceptsForceJoin() {
        return !cleanedUp && !matchEnding && !cancelled;
    }

    /** True when at least one lane is a headless companion lane. */
    private boolean hasHeadlessLanes() {
        for (Track track : trackList) {
            if (track != null && track.getMembers().isEmpty()) return true;
        }
        return false;
    }

    /** True while at least one real player is online and still PLAYING a lane. */
    private boolean hasOnlinePlayingHuman() {
        for (Track track : trackList) {
            if (track == null) continue;
            for (TWPlayer member : track.getMembers()) {
                if (member == null) continue;
                if (member.state() == SessionState.PLAYING && member.isOnline()) return true;
            }
        }
        return false;
    }

    /**
     * No real player is left playing: companions must not keep the arena, its
     * slot or any lease alive for a headless match. Tear the match down now,
     * releasing spectators/leases and freeing the slot for the next start.
     */
    private void closeCompanionOnlyMatch() {
        if (cleanedUp || matchEnding || cancelled) return;
        endReason = GameEndReason.FORFEIT;
        cancelled = false;
        matchEnding = true;
        plugin.getLogger().info("No human players remain in '" + arenaName
                + "'; closing companion lanes and releasing the match.");
        cleanup();
    }

    private void staleMate() {
        finishAllTracks(GameEndReason.TIMEOUT, false);
    }

    private void finishAllTracks(GameEndReason reason, boolean cancel) {
        if (cleanedUp) return;
        endReason = reason;
        cancelled = cancel;
        matchEnding = true;
        List<Track> snapshot = new ArrayList<>(trackList);
        for (Track track : snapshot) {
            track.setLives(0);
        }
        try {
            for (Track track : snapshot) {
                try {
                    if (track.isAlive()) {
                        track.closeTrack();
                    } else {
                        // Multi-round lane already out of the current round
                        // while its players were still in the match: settle
                        // them as losers now (no-op when already settled).
                        track.finishMatch(false);
                    }
                } catch (RuntimeException ex) {
                    plugin.getLogger().warning("Could not close lane in '" + arenaName + "': " + ex);
                }
            }
        } finally {
            cleanup();
        }
    }

    public void cancelGame() {
        if (cleanedUp) return;
        endReason = GameEndReason.SERVER_SHUTDOWN;
        cancelled = true;
        if (preparing) {
            for (TWPlayer twPlayer : new ArrayList<>(preparingPlayers)) {
                if (twPlayer.getPlayer() != null && twPlayer.getPlayer().isOnline()) {
                    twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "prep.left"));
                }
                twPlayer.exitPreparation(true);
            }
            preparing = false;
            preparingPlayers.clear();
            selectedTeams.clear();
            cleanup();
            return;
        }
        finishAllTracks(GameEndReason.SERVER_SHUTDOWN, true);
    }

    /** Admin escape hatch: release a stuck arena without recording a result. */
    public void endByAdmin() {
        if (cleanedUp) return;
        endReason = GameEndReason.ADMIN_ABORT;
        finishAllTracks(GameEndReason.ADMIN_ABORT, true);
    }

    /** True while/after {@link #cancelGame()} tore this game down on plugin disable. */
    public boolean isCancelled() {
        return cancelled;
    }

    /** Why this match ended (defaults to LAST_LANE_STANDING before teardown). */
    public GameEndReason getEndReason() {
        return endReason;
    }

    /** True when this match's result should be written to win/loss statistics. */
    public boolean isRankedMatch() {
        return endReason.countsForStats();
    }

    private void cleanup() {
        if (cleanedUp) return;
        cleanedUp = true;
        matchEnding = true;
        // A cancelled/failed preparation room must never leave its queue in
        // matchmaking, otherwise the next join sees a stale "already in queue".
        GameQueue staleQueue = sourceQueue;
        sourceQueue = null;
        if (staleQueue != null) gameManager.releaseQueue(staleQueue);
        if (settlementTask != null) {
            settlementTask.cancel();
            settlementTask = null;
        }
        companions.clear();
        if (gameTicker != null) gameTicker.cancel();
        // Release anyone still in the preparation lobby before dropping the
        // list; otherwise a start failure can leave isPreparing()==true with no
        // game object to ever clear it.
        for (TWPlayer preparingPlayer : new ArrayList<>(preparingPlayers)) {
            try {
                preparingPlayer.exitPreparation(true);
            } catch (RuntimeException ex) {
                plugin.getLogger().warning("Preparation cleanup failed in '" + arenaName + "': " + ex);
            }
        }
        preparing = false;
        preparingPlayers.clear();
        selectedTeams.clear();
        // Tracks that never reached their normal close path (partial start,
        // internal error, or a lane eliminated only for the current round of a
        // multi-round match) must still release any unsettled players and
        // remove their entities. Track.abort() is idempotent: already settled
        // lanes only clean their battlefield again.
        for (Track track : new ArrayList<>(trackList)) {
            try {
                track.abort();
            } catch (RuntimeException ex) {
                plugin.getLogger().warning("Track abort during cleanup failed in '" + arenaName + "': " + ex);
            }
        }
        trackList.clear();
        try {
            releaseSpectators();
        } finally {
            try {
                io.github.pako25.towerWars.bootstrap.PluginContext.currentOrNull()
                        .mapEventManager().closeGame(this);
            } catch (RuntimeException ignored) {
                // Map-event cleanup must never prevent releasing the arena.
            }
            // Even if a spectator could not be restored, free the arena so the
            // next match can start.
            gameManager.gameEnd(arenaName, this);
            // Notification after the state change: every lane is closed, the
            // arena is released and the match is no longer visible as running.
            if (started) {
                GameEvents.fire(new TowerWarsGameEndEvent(matchId, arenaName,
                        ApiSnapshots.mode(mode), ApiSnapshots.endReason(endReason),
                        endReason.countsForStats(), winnerLaneId, winnerPlayerIds, eliminations));
            }
        }
    }

    /** True once the match has actually started (its start event was fired). */
    public boolean hasStarted() {
        return started;
    }

    /**
     * Marks the match as started. Returns {@code false} when it was already
     * marked or when the game is already being cleaned up, so the start event
     * can never fire twice.
     */
    public boolean markStarted() {
        if (started || cleanedUp) return false;
        started = true;
        return true;
    }

    /**
     * Winning lane id of the match result: the last lane standing in a
     * single-round match, or the round-wins champion in a multi-round match, or
     * {@code null} when no lane won.
     */
    public UUID getWinnerLaneId() {
        return winnerLaneId;
    }

    /** Unmodifiable ids of the winning lane's players; empty when no lane won. */
    public List<UUID> getWinnerPlayerIds() {
        return winnerPlayerIds;
    }

    /**
     * Returns every remaining spectator of this match to the lobby. Used on
     * normal match end, stalemate and cancellation. Spectators who already
     * left or disconnected are no longer in the list.
     */
    private void releaseSpectators() {
        List<TWPlayer> snapshot = spectatorService.releaseAll(matchId);
        if (snapshot.isEmpty()) return;
        for (TWPlayer spectator : snapshot) {
            try {
                if (spectator != null && spectator.getSpectatingGame() == this) {
                    spectator.leaveSpectator(true);
                }
            } catch (RuntimeException ex) {
                plugin.getLogger().warning("Spectator cleanup failed in '" + arenaName + "': " + ex);
            }
        }
    }

    public int getIncomeTimer() {
        return incomeTimer;
    }

    public int getGameTimer() {
        return gameTimer;
    }

    public int getTickCounter() {
        return tickCounter;
    }

    /**
     * True during the opening summon-protection window
     * ({@code game.summon_protection_seconds}, 1 second = 4 ticks; 0 disables it).
     */
    public boolean isSummonProtected() {
        int protectionSeconds = Settings.getInt("game.summon_protection_seconds");
        if (protectionSeconds <= 0) return false;
        // roundStartTick is 1 for round 1 (identical to the old tickCounter - 1
        // window) and is reset to the current tick at every multi-round reset.
        return tickCounter - roundStartTick < protectionSeconds * 4;
    }

    /**
     * Whole seconds left in the summon-protection window (rounded up), or 0
     * when the window is disabled or already over.
     */
    public int getSummonProtectionSecondsLeft() {
        int protectionSeconds = Settings.getInt("game.summon_protection_seconds");
        if (protectionSeconds <= 0) return 0;
        int remainingTicks = protectionSeconds * 4 - (tickCounter - roundStartTick);
        if (remainingTicks <= 0) return 0;
        return (remainingTicks + 3) / 4;
    }

    /** Lane eliminations across the whole match (cumulative across rounds). */
    public int getEliminations() {
        return eliminations;
    }

    /**
     * Lane eliminations in the current round only, used for the in-round stock
     * refill speedup. Restarts at zero after every between-round reset;
     * identical to {@link #getEliminations()} in a single-round match.
     */
    public int getRoundEliminations() {
        return roundEliminations;
    }

    public List<Track> getTrackList() {
        return trackList;
    }

    /** The owning manager (also used by tracks for shared lookups). */
    public GameManager getGameManager() {
        return gameManager;
    }

    /** Companion lanes of this match (never null; empty when the feature is off). */
    public CompanionManager getCompanions() {
        return companions;
    }

    /** Plays a cue to every player in every lane of this match. */
    public void playSound(SoundCue cue) {
        for (Track track : trackList) {
            track.playSound(cue);
        }
    }

    public Material getTowerPlaceMaterial() {
        return towerPlaceMaterial;
    }

    public TeamMode getMode() {
        return mode;
    }

    public int getTeamSize() {
        return teamSize;
    }
}
