package io.github.pako25.towerWars.game;

import io.github.pako25.towerWars.arena.Track;
import io.github.pako25.towerWars.arena.ArenaWorlds;
import io.github.pako25.towerWars.api.event.TowerWarsGameStartEvent;
import io.github.pako25.towerWars.application.api.ApiSnapshots;
import io.github.pako25.towerWars.application.event.GameEvents;
import io.github.pako25.towerWars.config.CustomConfig;
import io.github.pako25.towerWars.domain.arena.ArenaSlot;
import io.github.pako25.towerWars.domain.arena.ArenaSlotAllocator;
import io.github.pako25.towerWars.player.TWPlayer;
import io.github.pako25.towerWars.config.Settings;
import io.github.pako25.towerWars.domain.session.SessionState;
import io.github.pako25.towerWars.lang.Lang;
import io.github.pako25.towerWars.team.TeamMode;
import io.github.pako25.towerWars.team.TeamRules;
import io.github.pako25.towerWars.application.lobby.ArcadeGateway;
import io.github.pako25.towerWars.tower.ProjectileDespawnListener;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.*;

public class GameManager {
    private static GameManager gameManager;

    private final List<NamedTextColor> allColors;
    /** Running matches keyed by stable match id; arena templates may have several slots. */
    private final Map<UUID, Game> gamesById = new HashMap<>();
    /** Slot occupancy table (template + slot id -> match id), pure domain logic. */
    private final ArenaSlotAllocator slotAllocator;
    private final List<String> allArenas;
    /**
     * Lobby queues keyed by {@code arena + "#" + mode} (see
     * {@link GameQueue#queueKey}). Only one mode may have a queue for an arena
     * at a time; the arena itself is occupied from the moment a game starts.
     */
    private final Map<String, GameQueue> queue = new HashMap<>();
    private final JavaPlugin plugin;
    private SignManager signManager;
    private ArcadeGateway arcade;
    private ProjectileDespawnListener projectileDespawnListener;
    /** Arenas currently owned by an open editor session. */
    private final Set<String> editingArenas = new HashSet<>();

    private GameManager() {
        this.plugin = CustomConfig.getPlugin();
        FileConfiguration config = CustomConfig.getFileConfiguration("config");
        allArenas = config.getStringList("arenas");
        for (String arenaName : allArenas) {
            CustomConfig.setup(arenaName);
        }
        List<ArenaSlot> configuredSlots = new ArrayList<>();
        Set<String> usedWorlds = new HashSet<>();
        for (String arenaName : allArenas) {
            for (ArenaSlot slot : ArenaWorlds.slotsFor(plugin, arenaName)) {
                if (!usedWorlds.add(slot.worldName().toLowerCase(Locale.ROOT))) {
                    plugin.getLogger().warning("Arena '" + arenaName + "' slot '" + slot.slotId()
                            + "' reuses world '" + slot.worldName() + "'; skipping this slot.");
                    continue;
                }
                configuredSlots.add(slot);
            }
        }
        this.slotAllocator = new ArenaSlotAllocator(configuredSlots);
        allColors = List.of(NamedTextColor.RED, NamedTextColor.BLUE, NamedTextColor.GREEN, NamedTextColor.YELLOW, NamedTextColor.GOLD, NamedTextColor.AQUA);
    }

    /** Slots configured for an arena template, in configuration order. */
    public List<ArenaSlot> slotsFor(String arenaName) {
        return slotAllocator.slotsFor(arenaName);
    }

    /** Legacy single-slot callers use the first configured slot. */
    public ArenaSlot firstSlot(String arenaName) {
        List<ArenaSlot> slots = slotAllocator.slotsFor(arenaName);
        return slots.isEmpty() ? null : slots.get(0);
    }

    /** First free slot for a template; used to place a matchmaking room in the match's world. */
    public ArenaSlot freeSlotFor(String arenaName) {
        return slotAllocator.allocate(arenaName);
    }

    /** Wired once by the composition root after all instances exist. */
    public void bindCollaborators(SignManager signManager, ArcadeGateway arcade,
                                  ProjectileDespawnListener projectileDespawnListener) {
        this.signManager = signManager;
        this.arcade = arcade;
        this.projectileDespawnListener = projectileDespawnListener;
    }

    public SignManager getSignManager() {
        return signManager;
    }

    /** Shared ArcadeCore gateway (party snapshot, leases). */
    public ArcadeGateway getArcade() {
        return arcade;
    }

    /** Shared Core party members of a player (singleton list when solo). */
    public List<UUID> partyMembersOf(UUID playerId) {
        return arcade == null ? List.of() : arcade.partyMembers(playerId);
    }

    /**
     * Orders the queue for team assignment using the shared ArcadeCore party
     * membership. Full Core parties are moved to the front so
     * {@code TeamRules.partition} keeps each of them on one lane.
     */
    public List<TWPlayer> orderForTeams(List<TWPlayer> queueOrder, TeamMode mode, int teamSize) {
        if (queueOrder == null) return new ArrayList<>();
        if (mode != TeamMode.TEAM || teamSize < 2) return new ArrayList<>(queueOrder);
        return io.github.pako25.towerWars.team.PartyRules.orderForTeams(queueOrder, twPlayer -> {
            if (twPlayer == null || twPlayer.getPlayer() == null || arcade == null) return null;
            return arcade.partyIdOf(twPlayer.getPlayer().getUniqueId());
        }, teamSize);
    }

    public ProjectileDespawnListener getProjectileDespawnListener() {
        return projectileDespawnListener;
    }

    // ------------------------------------------------------------------
    // Mode helpers
    // ------------------------------------------------------------------

    /** {@code teams.enabled}: when false, explicit team joins are rejected. */
    public boolean isTeamModeEnabled() {
        return Settings.getBoolean("teams.enabled");
    }

    /**
     * Mode used when no mode is given: {@code teams.default_mode}, falling back
     * to solo for unknown values and while team mode is disabled.
     */
    public TeamMode resolveDefaultMode() {
        TeamMode configured = TeamMode.fromConfig(Settings.getString("teams.default_mode"));
        if (configured == TeamMode.TEAM && !isTeamModeEnabled()) return TeamMode.SOLO;
        return configured;
    }

    /** Queue currently waiting for this arena, or null (at most one mode at a time). */
    public GameQueue getQueueForArena(String arenaName) {
        for (GameQueue q : queue.values()) {
            if (q.getArenaName().equals(arenaName)) return q;
        }
        return null;
    }

    // ------------------------------------------------------------------
    // Joining / leaving
    // ------------------------------------------------------------------

    // Queue entry always goes through MatchService: it validates the shared
    // ArcadeCore party snapshot, atomically acquires the core lease and then
    // appends the whole batch below. There is no lease-less single joinQueue.

    public void leaveQueue(TWPlayer twPlayer) {
        SessionState state = twPlayer.state();
        if (state == SessionState.PLAYING || state == SessionState.RECONNECT_GRACE) {
            leaveGame(twPlayer);
            return;
        }
        if (state == SessionState.PREPARING) {
            leavePreparation(twPlayer);
            return;
        }
        if (state == SessionState.SPECTATING) {
            leaveSpectating(twPlayer);
            return;
        }
        if (state != SessionState.QUEUED) {
            twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "queue.not_in_queue"));
            return;
        }

        Iterator<Map.Entry<String, GameQueue>> iterator = queue.entrySet().iterator();
        boolean removed = false;
        while (iterator.hasNext()) {
            Map.Entry<String, GameQueue> entry = iterator.next();
            GameQueue q = entry.getValue();
            boolean wasStartable = q.isStartable();
            if (q.removePlayer(twPlayer)) removed = true;

            // The room countdown is owned by the preparation room itself; a
            // team queue that drops below its pair rule is resolved by the
            // room's zero-second path (cancelPreparation), not by a timer.
            if (q.isEmpty()) {
                iterator.remove();
            }
        }
        if (!removed) twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "queue.not_in_queue"));
    }

    /**
     * Appends a validated batch whose ArcadeCore QUEUED leases have already
     * been acquired by {@link io.github.pako25.towerWars.application.match.MatchService}.
     * All members are validated before the first one is touched, so a partial
     * failure can never split a party between the lobby and the queue.
     *
     * @return null on success, otherwise the UUID of the first member that
     *         cannot join (or a synthetic UUID of the leader when the arena
     *         itself became unavailable)
     */
    public UUID joinQueueBatch(List<TWPlayer> members, String arenaName, TeamMode mode, UUID ticketId) {
        if (members == null || members.isEmpty()) return null;
        for (TWPlayer member : members) {
            if (member == null) {
                TWPlayer first = members.get(0);
                return first == null || first.getPlayer() == null ? UUID.randomUUID() : first.getPlayer().getUniqueId();
            }
            if (!member.isIdle()) return member.getPlayer().getUniqueId();
        }
        if (mode == TeamMode.TEAM && !isTeamModeEnabled()) {
            return members.get(0).getPlayer().getUniqueId();
        }
        if (!arenaExists(arenaName) || !isArenaFree(arenaName)) {
            return members.get(0).getPlayer().getUniqueId();
        }
        GameQueue existing = getQueueForArena(arenaName);
        if (existing != null && existing.getMaxPlayers() - existing.getPlayers().size() < members.size()) {
            return members.get(0).getPlayer().getUniqueId();
        }
        List<TWPlayer> joined = new ArrayList<>();
        for (TWPlayer member : members) {
            if (!appendToQueue(member, arenaName, mode)) {
                for (TWPlayer prior : joined) {
                    try {
                        removeFromQueueOnly(prior);
                    } catch (RuntimeException ignored) {
                    }
                }
                return member.getPlayer() == null ? UUID.randomUUID() : member.getPlayer().getUniqueId();
            }
            joined.add(member);
        }
        // A full queue can synchronously start (or fail to start) a game. Treat
        // anyone who ended up idle as a failed batch rather than reporting a
        // false success to the party.
        for (TWPlayer member : members) {
            if (member.isIdle()) {
                for (TWPlayer prior : joined) {
                    try {
                        removeFromQueueOnly(prior);
                    } catch (RuntimeException ignored) {
                    }
                }
                return member.getPlayer() == null ? UUID.randomUUID() : member.getPlayer().getUniqueId();
            }
        }
        if (signManager != null) signManager.updateSigns();
        return null;
    }

    /**
     * Adds one member to its queue (creating it when needed) and starts a full
     * queue. The caller has already validated everything and holds the Core
     * lease; this method never releases leases itself.
     */
    private boolean appendToQueue(TWPlayer twPlayer, String arenaName, TeamMode mode) {
        if (twPlayer == null || !twPlayer.isIdle() || mode == null) return false;
        if (mode == TeamMode.TEAM && !isTeamModeEnabled()) {
            twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "teams.disabled"));
            return false;
        }
        if (!(arenaExists(arenaName) && isArenaFree(arenaName))) {
            twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "queue.arena_unavailable"));
            return false;
        }
        if (isPlayerInQueue(twPlayer)) {
            twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "queue.already_in_queue"));
            return false;
        }
        GameQueue otherModeQueue = getQueueForArena(arenaName);
        if (otherModeQueue != null && otherModeQueue.getMode() != mode) {
            Component modeName = Lang.c(twPlayer.getPlayer(),
                    otherModeQueue.getMode() == TeamMode.TEAM ? "teams.mode_team" : "teams.mode_solo");
            twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "teams.arena_other_mode", modeName));
            return false;
        }
        String key = GameQueue.queueKey(arenaName, mode);
        if (!queue.containsKey(key)) {
            queue.put(key, new GameQueue(arenaName, mode, twPlayer, this));
        } else {
            GameQueue q = queue.get(key);
            if (q.isFull()) {
                twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "queue.arena_unavailable"));
                return false;
            }
            q.addPlayer(twPlayer);
            // Legacy no-preparation configuration: a full queue without a live
            // preparation room starts immediately. A queue whose room is
            // already counting down must NEVER start a second match here.
            if (q.isFull() && q.getLiveGame() == null) {
                startGame(key);
                queue.remove(key);
            }
        }
        return true;
    }

    /** Removes a queued member without releasing its Core lease (batch rollback). */
    private void removeFromQueueOnly(TWPlayer twPlayer) {
        if (twPlayer == null) return;
        Iterator<Map.Entry<String, GameQueue>> iterator = queue.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<String, GameQueue> entry = iterator.next();
            GameQueue q = entry.getValue();
            GameQueue.class.getName(); // keep import usage stable
            if (q.getPlayers().remove(twPlayer)) {
                twPlayer.setInLobby(false);
                twPlayer.clearBossBar();
                if (q.isEmpty()) iterator.remove();
            }
        }
    }

    private void leavePreparation(TWPlayer twPlayer) {
        removeQueuedPlayerOnly(twPlayer);
        Game game = twPlayer.getGame();
        if (game != null) {
            game.removePreparingPlayer(twPlayer, true);
        } else {
            twPlayer.exitPreparation(true);
        }
    }

    /** Removes a player from the queue list while the preparation room handles the rest. */
    private void removeQueuedPlayerOnly(TWPlayer twPlayer) {
        if (twPlayer == null) return;
        Iterator<Map.Entry<String, GameQueue>> iterator = queue.entrySet().iterator();
        while (iterator.hasNext()) {
            GameQueue q = iterator.next().getValue();
            if (!q.removeQueuedOnly(twPlayer)) continue;
            if (q.isEmpty() && (q.getLiveGame() == null || !q.getLiveGame().isPreparing())) {
                iterator.remove();
            }
        }
    }

    /**
     * Detaches a queue from matchmaking once its preparation room has become a
     * live match or has ended, so the next join always starts from a fresh queue.
     */
    public void releaseQueue(GameQueue finishedQueue) {
        if (finishedQueue == null) return;
        queue.remove(finishedQueue.getQueueKey(), finishedQueue);
        finishedQueue.clearForMatchStart();
    }

    /**
     * Voluntary leave while watching a match: stop spectating immediately and
     * return to the lobby location. The match and the remaining players are
     * unaffected, and the loss was already recorded when the lane died.
     */
    private void leaveSpectating(TWPlayer twPlayer) {
        Game watched = twPlayer.getSpectatingGame();
        if (watched != null) watched.removeSpectator(twPlayer);
        twPlayer.leaveSpectator(false);
    }

    /**
     * Mid-game leave/disconnect.
     *
     * <ul>
     *   <li>Team still has another member: only the leaving player is removed.
     *       Towers, shared gold/income and lane lives stay with the team; the
     *       teammate is told and keeps playing.</li>
     *   <li>Last/only member: the whole lane/team is eliminated
     *       (lives -> 0, closeTrack).</li>
     * </ul>
     */
    private void leaveGame(TWPlayer twPlayer) {
        Track track = twPlayer.getTrack();
        if (track == null) {
            twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "queue.not_in_queue"));
            return;
        }

        if (track.isTeam() && track.teamSize() > 1) {
            List<TWPlayer> mates = new ArrayList<>(track.getMembers());
            mates.remove(twPlayer);
            track.removeMember(twPlayer);
            // Leaving the team counts as a forfeit for the leaver, but the
            // teammate continues: clean up this player's game state without
            // the "team lost" title.
            twPlayer.gameEnd(true, false);
            if (twPlayer.isOnline())
                twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "teams.you_left_team"));
            for (TWPlayer mate : mates) {
                if (!mate.isOnline()) continue;
                mate.getPlayer().sendMessage(Lang.c(mate.getPlayer(), "teams.mate_left",
                        twPlayer.getPlayer().displayName()));
            }
            return;
        }

        track.setLives(0);
        // The leaving player is not eliminated by the match: close the lane
        // for the others, but send this player straight back to the lobby
        // instead of into spectator mode.
        track.closeTrack(twPlayer);
        if (twPlayer.isOnline())
            twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "game.left_forfeit"));
    }

    private void startGame(String queueKey) {
        GameQueue q = queue.get(queueKey);
        if (q == null) return;
        // Prefer the slot whose world already hosts the queue's waiting area
        // so players do not have to change worlds again when the match starts;
        // fall back to a fresh allocation when that slot was taken.
        ArenaSlot slot = q.getMatchmakingSlot();
        if (slot == null || slotAllocator.isOccupied(slot)) {
            slot = slotAllocator.allocate(q.getArenaName());
        }
        if (slot == null) {
            plugin.getLogger().warning("Could not start a game in '" + q.getArenaName()
                    + "': every configured arena slot is occupied or unavailable.");
            queue.remove(queueKey);
            for (TWPlayer twPlayer : new ArrayList<>(q.getPlayers())) {
                twPlayer.clearBossBar();
                try {
                    twPlayer.abortGame();
                } catch (RuntimeException abortFailure) {
                    plugin.getLogger().warning("Abort cleanup failed for " + twPlayer.getPlayer().getName()
                            + ": " + abortFailure);
                }
                if (twPlayer.getPlayer() != null && twPlayer.getPlayer().isOnline()) {
                    twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "queue.arena_unavailable"));
                }
            }
            return;
        }
        Game game = null;
        try {
            game = new Game(q.getPlayers(), q.getArenaName(), slot, q.getModeDefinition(), this);
            slotAllocator.assign(slot, game.getMatchId());
            gamesById.put(game.getMatchId(), game);
            // Matches with a preparation lobby announce their start when the
            // preparation phase finishes (Game#finishPreparation).
            if (!game.isPreparing()) gameStarted(game);
            if (signManager != null) signManager.updateSigns();
        } catch (Exception e) {
            plugin.getLogger().severe("Could not initialise a new game inside " + q.getArenaName() + " for the following reason: ");
            plugin.getLogger().severe(e.toString());
            e.printStackTrace();
            // The constructor may have succeeded and the failure come from the
            // bookkeeping after it (sign refresh). Never leave a half-registered
            // game ticking and holding the arena.
            if (game != null) {
                try {
                    game.cancelGame();
                } catch (RuntimeException cancelFailure) {
                    plugin.getLogger().severe("Could not cancel failed game in '" + q.getArenaName() + "': " + cancelFailure);
                }
                gamesById.remove(game.getMatchId(), game);
                slotAllocator.release(slot, game.getMatchId());
            }
            for (TWPlayer twPlayer : new ArrayList<>(q.getPlayers())) {
                twPlayer.clearBossBar();
                try {
                    twPlayer.abortGame();
                } catch (RuntimeException abortFailure) {
                    plugin.getLogger().warning("Abort cleanup failed for " + twPlayer.getPlayer().getName()
                            + ": " + abortFailure);
                }
                if (twPlayer.getPlayer().isOnline()) {
                    twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "game.server_error"));
                }
            }
            queue.remove(queueKey);
        }
    }

    /**
     * Marks a game as started and fires {@code TowerWarsGameStartEvent} once.
     * Called by {@link #startGame(String)} for matches without a preparation
     * phase and by {@code Game#finishPreparation()} for matches with one.
     */
    public void gameStarted(Game game) {
        if (game == null || !game.markStarted()) return;
        GameEvents.fire(new TowerWarsGameStartEvent(game.getMatchId(), game.getArenaName(),
                ApiSnapshots.mode(game.getMode()), game.getTeamSize(), ApiSnapshots.lanes(game)));
    }

    public void forceStart(TWPlayer twPlayer) {
        if (!isPlayerInQueue(twPlayer)) {
            twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "queue.not_in_queue"));
            return;
        }

        // Default (false): an operator may force-start with any non-empty solo
        // queue (>= 1 player). true keeps the old rule that force-start still
        // needs queue.min_players. Team mode additionally always needs an even
        // number of players forming at least one full team.
        boolean requiresMinPlayers = Settings.getBoolean("queue.force_start_requires_min_players");
        for (Map.Entry<String, GameQueue> entry : new ArrayList<>(queue.entrySet())) {
            GameQueue q = entry.getValue();
            if (!q.containsPlayer(twPlayer)) continue;
            if (q.getModeDefinition().queuePolicy().canForceStart(q.getPlayers().size(),
                    q.getEffectiveMinPlayers(), requiresMinPlayers)) {
                String key = entry.getKey();
                startGame(key);
                queue.remove(key);
            } else if (q.getMode() == TeamMode.TEAM) {
                int count = q.getPlayers().size();
                int size = q.getTeamSize();
                if (count < size || count % size != 0) {
                    twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "teams.force_start_needs_pair"));
                } else {
                    twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "teams.force_start_not_enough", q.getEffectiveMinPlayers()));
                }
            } else {
                twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "queue.force_start_not_enough"));
            }
            break;
        }
    }

    /**
     * Creates the match for a queue that is already gathering players, so its
     * preparation room can run while matchmaking continues.
     *
     * <p>The returned match starts in its preparation phase; the queue keeps
     * accepting players and adds them with {@code Game#joinPreparation}.</p>
     *
     * @return the live match, or null when no arena slot is available
     */
    public Game openPreparationRoom(GameQueue queue) {
        if (queue == null) return gamesForQueue(queue);
        Game existing = gamesForQueue(queue);
        if (existing != null) return existing;
        // The room is created from the FIRST player only; every other member is
        // added afterwards through Game#joinPreparation so a player is never
        // entered into the preparation phase twice.
        java.util.List<TWPlayer> founder = new java.util.ArrayList<>(1);
        for (TWPlayer candidate : queue.getPlayers()) {
            // The founder is queued by GameQueue.addPlayer right before this
            // call, so QUEUED is the normal state here; IDLE keeps older
            // callers working. Both are legal sources for enterPreparation.
            if (candidate != null && candidate.getPlayer() != null
                    && candidate.getPlayer().isOnline()
                    && (candidate.isIdle() || candidate.state() == SessionState.QUEUED)) {
                founder.add(candidate);
                break;
            }
        }
        if (founder.isEmpty()) return null;
        ArenaSlot slot = queue.getMatchmakingSlot();
        if (slot == null || slotAllocator.isOccupied(slot)) {
            slot = slotAllocator.allocate(queue.getArenaName());
        }
        if (slot == null) return null;
        try {
            Game game = new Game(founder, queue.getArenaName(), slot,
                    queue.getModeDefinition(), this);
            game.attachSourceQueue(queue);
            slotAllocator.assign(slot, game.getMatchId());
            gamesById.put(game.getMatchId(), game);
            if (!game.isPreparing()) gameStarted(game);
            if (signManager != null) signManager.updateSigns();
            return game;
        } catch (RuntimeException ex) {
            plugin.getLogger().severe("Could not open preparation room in '"
                    + queue.getArenaName() + "': " + ex);
            return null;
        }
    }

    /** Running match whose preparation room belongs to this queue, or null. */
    private Game gamesForQueue(GameQueue queue) {
        for (Game game : gamesById.values()) {
            if (game.isPreparing() && game.getQueueKey() != null
                    && game.getQueueKey().equals(queue.getQueueKey())) return game;
        }
        return null;
    }

    public boolean isPlayerInQueue(TWPlayer twPlayer) {
        for (GameQueue q : queue.values()) {
            if (q.containsPlayer(twPlayer)) return true;
        }
        return false;
    }

    public void gameEnd(String arenaName) {
        for (Game game : getGamesForArena(arenaName)) {
            gameEnd(game);
        }
    }

    /**
     * Expected-value removal: only clears the match entry and frees its slot
     * when both still belong to this exact game, so a late cleanup from an
     * aborted match cannot evict a newer match that took over the slot.
     */
    public void gameEnd(String arenaName, Game expected) {
        gameEnd(expected);
    }

    public void gameEnd(Game expected) {
        if (expected == null) return;
        boolean removedMatch = gamesById.remove(expected.getMatchId(), expected);
        boolean releasedSlot = slotAllocator.release(expected.getArenaSlot(), expected.getMatchId());
        if (arcade != null) {
            // Safety net: any end path (normal, timeout, admin abort, shutdown)
            // releases leases still bound to this match. Players already
            // released individually are unaffected.
            arcade.releaseMatch(expected.getMatchId());
        }
        if (removedMatch || releasedSlot) {
            if (signManager != null) signManager.updateSigns();
        }
    }

    public boolean isArenaFree(String arenaName) {
        return !editingArenas.contains(arenaName) && slotAllocator.isFree(arenaName);
    }

    /** Registers an arena as editor-owned so no match can start there. */
    public boolean beginEditing(String arenaName) {
        if (!getGamesForArena(arenaName).isEmpty()) return false;
        return editingArenas.add(arenaName);
    }

    public void endEditing(String arenaName) {
        editingArenas.remove(arenaName);
    }

    public boolean isArenaBeingEdited(String arenaName) {
        return editingArenas.contains(arenaName);
    }

    /** Snapshot of all running games (used by the optional map-event scheduler). */
    public List<Game> getGames() {
        return new ArrayList<>(gamesById.values());
    }

    /** Running match with this id, or null. */
    public Game getGame(UUID matchId) {
        return matchId == null ? null : gamesById.get(matchId);
    }

    /** All running matches of one arena template (one per occupied slot). */
    public List<Game> getGamesForArena(String arenaName) {
        List<Game> result = new ArrayList<>();
        for (Game game : gamesById.values()) {
            if (game.getArenaName().equals(arenaName)) result.add(game);
        }
        return result;
    }

    /**
     * Legacy command view: first running match in this arena template, or null
     * when no slot is occupied. Multi-slot callers should use
     * {@link #getGamesForArena(String)} or {@link #getGame(UUID)}.
     */
    public Game getGame(String arenaName) {
        List<Game> games = getGamesForArena(arenaName);
        return games.isEmpty() ? null : games.get(0);
    }

    public List<NamedTextColor> getAllColors() {
        return allColors;
    }

    public boolean arenaExists(String arenaName) {
        return allArenas.contains(arenaName);
    }

    public static GameManager getInstance() {
        if (gameManager == null) {
            gameManager = new GameManager();
        }
        return gameManager;
    }

    public static synchronized void resetInstance() {
        gameManager = null;
    }

    public void cancelAllGames() {
        // Cancel countdowns and release queued players first: a shutdown must
        // never leave players flagged inLobby after the plugin is disabled.
        for (GameQueue gameQueue : new ArrayList<>(queue.values())) {
            gameQueue.cancelAndClear();
        }
        queue.clear();
        // Copy: cancelGame() -> gameEnd() removes the match from gamesById, which
        // would throw ConcurrentModificationException while iterating values().
        for (Game game : new ArrayList<>(gamesById.values())) {
            game.cancelGame();
        }
        gamesById.clear();
        slotAllocator.clear();
        if (signManager != null) signManager.updateSigns();
    }

    public List<String> getAllArenas() {
        return allArenas;
    }

    public void addArenaToAllArenas(String arenaName) {
        allArenas.add(arenaName);

        CustomConfig mainConfig = CustomConfig.getCustomConfig("config");
        mainConfig.getCustomFile().set("arenas", allArenas);
        mainConfig.save();
    }

    public List<String> getAvailableArenas() {
        List<String> availableArenas = new ArrayList<>();
        for (String arenaName : allArenas) {
            if (!isArenaFree(arenaName)) continue;

            FileConfiguration cfg = CustomConfig.getFileConfiguration(arenaName);
            boolean enabled = cfg.getBoolean("enabled");
            if (enabled) availableArenas.add(arenaName);
        }
        return availableArenas;
    }

    /** Players queued for the arena, regardless of which mode its queue is in. */
    public int getPeopleQueuedForArena(String arenaName) {
        int total = 0;
        for (GameQueue q : queue.values()) {
            if (q.getArenaName().equals(arenaName)) {
                total += q.getPlayers().size();
            }
        }
        return total;
    }

    /**
     * Capacity to show on signs: the waiting queue's own capacity when there is
     * one (12 for a team queue), otherwise the solo capacity (number of lanes).
     */
    public int getMaxPlayersForArena(String arenaName) {
        GameQueue q = getQueueForArena(arenaName);
        if (q != null) return q.getMaxPlayers();
        List<?> spawnsRaw = CustomConfig.getFileConfiguration(arenaName).getList("trackSpawns");
        return spawnsRaw == null ? 0 : spawnsRaw.size();
    }

    public boolean isArenaEnabled(String arenaName) {
        if (!allArenas.contains(arenaName)) return false;
        FileConfiguration cfg = CustomConfig.getFileConfiguration(arenaName);
        return cfg.getBoolean("enabled");
    }
}
