package io.github.pako25.towerWars.player;

import io.github.pako25.towerWars.arena.MobType;
import io.github.pako25.towerWars.arena.Track;
import io.github.pako25.towerWars.audio.GameSounds;
import io.github.pako25.towerWars.audio.SoundCue;
import io.github.pako25.towerWars.editor.ArenaEditor;
import io.github.pako25.towerWars.editor.EditorOptionsInventory;
import io.github.pako25.towerWars.game.Game;
import io.github.pako25.towerWars.game.GameManager;
import io.github.pako25.towerWars.game.AutoSummonManager;
import io.github.pako25.towerWars.game.PlayerStats;
import io.github.pako25.towerWars.player.Inventories.PlaceTowerInventory;
import io.github.pako25.towerWars.player.Inventories.SummonMobInventory;
import io.github.pako25.towerWars.player.Inventories.UpgradeTowerInventory;
import io.github.pako25.towerWars.config.Settings;
import io.github.pako25.towerWars.skill.SkillManager;
import io.github.pako25.towerWars.skill.SkillType;
import io.github.pako25.towerWars.tower.Tower;
import io.github.pako25.towerWars.tower.TowerType;
import io.github.pako25.towerWars.api.event.TowerWarsMobSummonEvent;
import io.github.pako25.towerWars.api.event.TowerWarsReconnectExpireEvent;
import io.github.pako25.towerWars.api.event.TowerWarsReconnectRestoreEvent;
import io.github.pako25.towerWars.api.event.TowerWarsReconnectStartEvent;
import io.github.pako25.towerWars.api.event.TowerWarsTowerPlaceEvent;
import io.github.pako25.towerWars.application.event.GameEvents;
import io.github.pako25.towerWars.application.session.PlayerSessionService;
import io.github.pako25.towerWars.application.session.SessionParticipant;
import io.github.pako25.towerWars.application.lobby.ArcadeGateway;
import io.github.pako25.towerWars.application.match.ReconnectGraceService;
import io.github.pako25.towerWars.domain.session.SessionScope;
import io.github.pako25.towerWars.domain.match.ReconnectRules;
import io.github.pako25.towerWars.domain.session.SessionState;
import io.github.pako25.towerWars.domain.session.SessionTransitionRules;
import io.github.pako25.towerWars.lang.Lang;
import io.github.pako25.towerWars.team.TeamRules;
import io.github.pako25.towerWars.team.TeamState;
import io.github.pako25.towerWars.util.ItemIdentity;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.title.Title;
import org.bukkit.GameMode;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.*;

public class TWPlayer implements SessionParticipant, io.github.pako25.towerWars.arena.MobSummoner {
    /** Bound once by the composition root; keeps static bridges instance-owned. */
    private static volatile PlayerSessionService<TWPlayer, Object> sharedSessions;

    private PlaceTowerInventory placeTowerInventory;
    private SummonMobInventory summonMobInventory;
    private ArenaEditor activeArenaEditor;
    private Player player;
    private final JavaPlugin plugin;
    private final GameManager gameManager;
    private final SkillManager skillManager;
    private final AutoSummonManager autoSummonManager;
    private final ReconnectGraceService reconnectGraceService;
    private final ArcadeGateway arcade;
    private Track track;
    private Game game;
    /**
     * Shared gold/income pool of this player's lane/team. Null outside a game;
     * solo games use a one-person team so behaviour is unchanged. Monster stock
     * stays in the per-player {@link #stock} field unless the selected ruleset
     * enables the shared {@code TeamState} pool (0.4 preset).
     */
    private TeamState team;
    private Location placeTowerClickLocation;
    private Sidebar sidebar;
    /** The single owned session state; replaces six independent booleans. */
    private SessionState state = SessionState.IDLE;
    /** Match / arena / lane identity of the current session. */
    private SessionScope scope = SessionScope.EMPTY;
    /** Match being watched while {@link SessionState#SPECTATING}; null otherwise. */
    private Game spectatingGame;
    /** Inventory held in memory while disconnected; the saved player data stays empty. */
    private ItemStack[] savedReconnectContents;
    private ItemStack[] savedReconnectArmor;
    private ItemStack savedReconnectOffhand;
    private BossBar bossBar;

    private int coin = 0;
    private int income = 0;
    private int stock = 30;
    /** Selected player skill (persisted in skills-data.yml by SkillManager). */
    private SkillType skillType;
    /** Game tick at which the current skill cooldown ends; 0 means ready. */
    private int skillReadyTick = 0;
    /** ArcadeCore lease ticket of the queue/match this session belongs to, or null. */
    private UUID leaseTicket;

    private TWPlayer(Player player, JavaPlugin plugin, GameManager gameManager, SkillManager skillManager,
                     AutoSummonManager autoSummonManager, ReconnectGraceService reconnectGraceService,
                     ArcadeGateway arcade) {
        this.player = player;
        this.plugin = plugin;
        this.gameManager = gameManager;
        this.skillManager = skillManager;
        this.autoSummonManager = autoSummonManager;
        this.reconnectGraceService = reconnectGraceService;
        this.arcade = arcade;
    }

    public static TWPlayer newTWPlayer(Player player, JavaPlugin plugin, GameManager gameManager,
                                       SkillManager skillManager, AutoSummonManager autoSummonManager,
                                       ReconnectGraceService reconnectGraceService) {
        TWPlayer TWPlayer = new TWPlayer(player, plugin, gameManager, skillManager, autoSummonManager,
                reconnectGraceService, arcadeGateway());
        PlayerSessionService<TWPlayer, Object> service = sessionService();
        TWPlayer existing = service.get(player.getUniqueId());
        if (existing != null) {
            if (existing.isReconnecting() && !reconnectGraceService.isReconnecting(existing.id())) {
                // Stale grace state with no live record/task: force a clean detach
                // so the newly joined Player is not bound to the old offline object.
                existing.abortGame();
                service.remove(player.getUniqueId(), existing);
            }
            if (!existing.isIdle()) return existing;
            // A stale idle entry survived a quit: evict it before registering
            // the fresh session. ArcadeCore owns the lobby baseline.
            service.remove(player.getUniqueId(), existing);
        }
        service.register(TWPlayer);
        PlayerStats.getStats(player.getUniqueId());
        return TWPlayer;
    }

    /**
     * Returns the live session for {@code player}, creating the lobby session on
     * demand when ArcadeCore has already released the player back to the lobby
     * (for example after an ABANDON reconnect or an admin lease release). Every
     * {@code /towerwars} command path uses this instead of failing with
     * {@code common.error} when no session exists yet.
     */
    public static TWPlayer getOrCreate(Player player) {
        if (player == null) return null;
        TWPlayer existing = sessionService().get(player.getUniqueId());
        if (existing != null) {
            if (!existing.isIdle() || existing.getPlayer() == player) return existing;
            // A stale idle entry still points at an old Player object (relog):
            // evict it so the online Player gets a fresh session.
            sessionService().remove(player.getUniqueId(), existing);
        }
        var context = io.github.pako25.towerWars.bootstrap.PluginContext.get();
        return newTWPlayer(player, context.plugin(), context.gameManager(), context.skillManager(),
                context.autoSummonManager(), context.reconnectGraceService());
    }

    private static ArcadeGateway arcadeGateway() {
        var context = io.github.pako25.towerWars.bootstrap.PluginContext.currentOrNull();
        if (context == null || context.arcade() == null) {
            throw new IllegalStateException("ArcadeGateway is not bound (ArcadeCore missing?)");
        }
        return context.arcade();
    }

    private static PlayerSessionService<TWPlayer, Object> sessionService() {
        PlayerSessionService<TWPlayer, Object> service = sharedSessions;
        if (service == null) throw new IllegalStateException("PlayerSessionService is not bound");
        return service;
    }

    /** Called once by the composition root; passing null clears the bridge on shutdown. */
    public static void bindSessionService(PlayerSessionService<TWPlayer, Object> service) {
        sharedSessions = service;
    }

    @Override
    public UUID id() {
        return player == null ? null : player.getUniqueId();
    }

    // ------------------------------------------------------------------
    // MobSummoner (a real player is the normal monster owner)
    // ------------------------------------------------------------------

    @Override
    public UUID summonerId() {
        return id();
    }

    @Override
    public String summonerName() {
        return player == null ? "?" : player.getName();
    }

    @Override
    public net.kyori.adventure.text.format.NamedTextColor summonerColor() {
        return track == null ? null : track.getColor();
    }

    @Override
    public Track summonerTrack() {
        return track;
    }

    @Override
    public int summonerIncome() {
        return getIncome();
    }

    @Override
    public io.github.pako25.towerWars.arena.MobData.MobStates summonerMobStates() {
        return track == null ? null : track.getMobStates();
    }

    @Override
    public TWPlayer asPlayer() {
        return this;
    }

    /** Current session state; all writes go through {@link #transitionTo}. */
    public SessionState state() {
        return state;
    }

    /** Match / lane / arena identity of the current session. */
    public SessionScope scope() {
        return scope;
    }

    /** Atomically validates and applies a session state transition. */
    public void transitionTo(SessionState target, SessionScope nextScope) {
        SessionScope validated = SessionTransitionRules.requireTransition(state, target, scope, nextScope);
        this.state = target;
        this.scope = validated;
        // ArcadeCore owns lobby Tab names only; while a player is in a TowerWars
        // session (queued/preparing/playing/spectating/grace/editor) TowerWars
        // owns the Tab row and keeps the rank prefix/color applied.
        if (target != SessionState.IDLE && player != null && player.isOnline()) {
            PlayerNameTags.applyTabName(player);
        }
    }

    /** Convenience transition keeping the current scope (for match-bound states). */
    public void transitionTo(SessionState target) {
        transitionTo(target, scope);
    }

    /** @deprecated use {@code PluginContext.sessionService()} directly. */
    @Deprecated
    public static Collection<TWPlayer> getTWPlayerCollection() {
        return sessionService().all();
    }

    /** @deprecated use {@code PluginContext.sessionService()} directly. */
    @Deprecated
    public static void removePlayer(UUID uuid) {
        sessionService().remove(uuid);
    }

    /** Removes only when the map still points at {@code expected} (guards stale objects). */
    /** @deprecated use {@code PluginContext.sessionService()} directly. */
    @Deprecated
    public static void removePlayer(UUID uuid, TWPlayer expected) {
        sessionService().remove(uuid, expected);
    }

    /** @deprecated use {@code PluginContext.sessionService()} directly. */
    @Deprecated
    public static TWPlayer getTWPlayer(UUID uuid) {
        return sessionService().get(uuid);
    }

    public Player getPlayer() {
        return player;
    }

    public void openSummonMobInventory() {
        if (state != SessionState.PLAYING) return;
        if (summonMobInventory == null) {
            summonMobInventory = new SummonMobInventory(plugin, this, autoSummonManager);
        }
        player.openInventory(summonMobInventory.getInventory());
    }

    public void clickOnBlock(Location targetBlock) {
        if (state != SessionState.PLAYING || track == null || targetBlock == null) return;
        if (track.isBlockOccupiedByTower(targetBlock)) {
            openTowerMenu(targetBlock);
        } else {
            openPlaceTowerInventory(targetBlock);
        }
    }

    public void openPlaceTowerInventory(Location targetBlock) {
        if (state != SessionState.PLAYING || track == null) return;
        if (targetBlock == null) {
            openPlaceTowerInventory();
            return;
        }
        boolean onTrack = track.isLocationInsideTrackBounds(targetBlock);
        if (!onTrack) return;

        placeTowerClickLocation = targetBlock;
        openPlaceTowerMenu();
    }

    /**
     * Opens the tower shop without a pre-selected placement block (for example when
     * right-clicking the place-tower armor stand into the air). Clears
     * {@link #placeTowerClickLocation} so a left-click on a tower icon can never place
     * onto a block remembered from an earlier click or an earlier match; right-clicking
     * a tower icon still gives the reusable shortcut item as usual.
     */
    public void openPlaceTowerInventory() {
        if (state != SessionState.PLAYING || track == null) return;
        placeTowerClickLocation = null;
        openPlaceTowerMenu();
    }

    private void openPlaceTowerMenu() {
        if (placeTowerInventory == null) {
            placeTowerInventory = new PlaceTowerInventory(plugin, this);
        }
        placeTowerInventory.loadInventory();
        player.openInventory(placeTowerInventory.getInventory());
    }

    public void openTowerMenu(Location location) {
        if (state != SessionState.PLAYING) return;
        if (track == null) return;
        Tower tower = track.getTowers().get(location);
        if (tower == null) {
            // The tower was sold/replaced while the menu was open: fall back
            // to the placement menu instead of NPE-ing on a dead reference.
            openPlaceTowerInventory(location);
            return;
        }
        player.openInventory(new UpgradeTowerInventory(plugin, this, tower, location).getInventory());
    }

    public Track getTrack() {
        return track;
    }

    /** Result of a mob summon attempt, so callers can show the right message. */
    public enum SummonResult {
        SUCCESS,
        NOT_IN_GAME,
        PROTECTED,
        NOT_ENOUGH_GOLD,
        NO_STOCK,
        NOT_UNLOCKED,
        /** A third-party plugin cancelled the summon through TowerWarsMobSummonEvent. */
        CANCELLED
    }

    public boolean summonMob(MobType mobType, int cost, int income) {
        return summonMob(mobType, cost, income, true);
    }

    /**
     * @param playSound false for auto-summon (one silent summon per second);
     *                  manual menu / shortcut uses keep the audible click
     */
    public boolean summonMob(MobType mobType, int cost, int income, boolean playSound) {
        return summonMobResult(mobType, cost, income, playSound) == SummonResult.SUCCESS;
    }

    /**
     * Domain-level summon transaction: every failure reason is returned
     * explicitly (instead of a bare false that menus translate to the wrong
     * "not enough gold" message).
     */
    public SummonResult summonMobResult(MobType mobType, int cost, int income, boolean playSound) {
        if (state != SessionState.PLAYING || track == null || game == null) return SummonResult.NOT_IN_GAME;
        if (!track.isAlive()) {
            // Multi-round elimination: the player is still in the match waiting
            // for the next round, but may not send monsters until revived.
            player.sendMessage(Lang.c(player, "track.dead"));
            return SummonResult.NOT_IN_GAME;
        }
        if (game.isSummonProtected()) {
            player.sendMessage(Lang.c(player, "game.summon_protection", game.getSummonProtectionSecondsLeft()));
            return SummonResult.PROTECTED;
        }
        if (cost > getCoin()) {
            return SummonResult.NOT_ENOUGH_GOLD;
        }
        // Death Rider has "Infinite Stocks": it never consumes or requires the
        // shared stock pool (Full Guide tooltip; namu: "Stock 무제한").
        if (mobType != MobType.DEATH_RIDER) {
            if (usesSharedStock()) {
                if (team == null || team.getStock() < 1) return SummonResult.NO_STOCK;
            } else if (stock < 1) {
                return SummonResult.NO_STOCK;
            }
        }
        // Cancellable API event: fired after every validation passed and before
        // stock, gold, income or any lane state is touched.
        if (!GameEvents.fireCancellable(new TowerWarsMobSummonEvent(
                id(), track.getGame().getMatchId(), track.getArenaName(), track.getUUID(),
                mobType.name(), cost, income))) {
            return SummonResult.CANCELLED;
        }
        if (mobType != MobType.DEATH_RIDER) {
            if (usesSharedStock()) team.spendStock(1);
            else stock--;
        }
        deductCoin(cost);
        if (PlayerStats.trackingEnabled) PlayerStats.getStats(player.getUniqueId()).increaseGold_spent(cost);
        if (PlayerStats.trackingEnabled) PlayerStats.getStats(player.getUniqueId()).increaseMobs_sent();
        increaseIncome(income);
        updateSidebar(false);
        track.getMobStates().getMobState(mobType).incrementSummon();
        game.sendMonstersFrom(track.getUUID(), mobType, this);
        if (playSound) GameSounds.play(player, SoundCue.SUMMON_SENT);
        return SummonResult.SUCCESS;
    }

    public boolean placeTower(TowerType towerType, int level, int prestige, Component towerName) {
        if (state != SessionState.PLAYING || track == null) return false;
        if (!track.isAlive()) {
            player.sendMessage(Lang.c(player, "track.dead"));
            return false;
        }
        int cost = Tower.getTowerBuyCost(towerType, level, prestige);
        Location location = placeTowerClickLocation;
        if (location == null) {
            // Opened from the air with no target block: tell the player to aim at a
            // lane spot (or right-click the menu entry for a shortcut item) instead of failing silently.
            player.sendMessage(Lang.c(player, "inv.place.shortcut_invalid"));
            return false;
        }
        if (!track.canPlaceTower(location)) {
            // Keep the legacy message for the tower-limit case; everything
            // else is a rejected placement that must not charge anything.
            if (!track.hasSpaceLeft()) {
                player.sendMessage(Lang.c(player, "player.max_towers"));
            } else {
                player.sendMessage(Lang.c(player, "player.invalid_tower_spot"));
            }
            return false;
        }
        if (!track.hasSpaceLeft()) {
            player.sendMessage(Lang.c(player, "player.max_towers"));
            return false;
        }
        // Cancellable API event: fired before gold is charged or any tower
        // entity is created. A cancelled event returns false with no side effect.
        String worldName = location.getWorld() == null ? "" : location.getWorld().getName();
        if (!GameEvents.fireCancellable(new TowerWarsTowerPlaceEvent(
                id(), track.getGame().getMatchId(), track.getArenaName(), track.getUUID(),
                towerType.name(), level, prestige, cost, worldName,
                location.getBlockX(), location.getBlockY(), location.getBlockZ(),
                track.getTowers().size(), track.getMaxTowers()))) {
            return false;
        }
        if (!buyForCoin(cost)) return false;
        if (!track.placeTower(towerType, location, level, prestige)) {
            // Refund in full: the tower was never registered.
            increaseCoin(cost);
            return false;
        }
        if (PlayerStats.trackingEnabled) PlayerStats.getStats(player.getUniqueId()).increaseTowers_placed();
        player.sendMessage(Lang.c(player, "player.tower_placed",
                towerName,
                Component.text(cost, NamedTextColor.GOLD),
                Component.text("(" + track.getTowers().size() + "/" + track.getMaxTowers() + ")", NamedTextColor.GRAY)));
        return true;
    }

    /**
     * Places a tower at an explicit location instead of the block remembered by
     * {@link #openPlaceTowerInventory(Location)}. Used by tower shortcut items so
     * a right-click can place the configured tower directly. All existing checks
     * (tower limit, gold, stats and messages) still run in
     * {@link #placeTower(TowerType, int, int, Component)}.
     */
    public boolean placeTowerAt(TowerType towerType, int level, int prestige, Component towerName, Location location) {
        placeTowerClickLocation = location;
        return placeTower(towerType, level, prestige, towerName);
    }

    public void gameStart(Track track, Game game) {
        this.track = track;
        this.game = game;
        transitionTo(SessionState.PLAYING,
                SessionScope.forMatch(game.getMatchId(), track.getUUID().toString(), game.getArenaName()));
        // First member's ticket advance binds the match id and moves the whole
        // ticket PREPARING/QUEUED -> PLAYING; later members are idempotent.
        advanceLease(game.getMatchId(), io.github.arcadecore.api.LeaseState.PLAYING);
        // Shared gold/income live on the team state, initialised once per team
        // by Track before it calls gameStart for each member.
        this.team = track.getTeamState();

        // 0.4 shared stock was initialised once on the team state by Track.
        // Legacy/0.3 keeps a personal stock per player.
        if (!usesSharedStock()) {
            stock = TeamRules.startingStock(track.getMode(),
                    Settings.getInt("game.starting_stock"), Settings.getInt("teams.starting_stock"));
        }

        // Sidebar is built after the team state is attached so it starts from
        // the team's actual starting gold/income (solo or team values).
        this.sidebar = new Sidebar(game, this);

        clearBossBar();
        player.sendMessage(Lang.c(player, "game.started"));
        if (track.isTeam()) player.sendMessage(Lang.c(player, "teams.started"));
        // Optional arena `playerSpawn: [x, y, z]` wins; otherwise keep the
        // legacy teleport two blocks above the lane spawn.
        Location spawnLocation = track.getPlayerSpawn() != null
                ? track.getPlayerSpawn().clone()
                : track.getTrackSpawn().clone().add(0, 2, 0);
        player.teleport(spawnLocation);
        player.setGameMode(GameMode.ADVENTURE);
        player.setAllowFlight(true);
        player.setFlying(true);
        player.getInventory().clear();
        player.setInvulnerable(true);
        player.setFoodLevel(20);
        player.setSaturation(20F);
        player.setHealth(20);

        ItemStack placeTowerItem = new ItemStack(Material.ARMOR_STAND, 1);
        ItemMeta placeTowerItemMeta = placeTowerItem.getItemMeta();
        placeTowerItemMeta.displayName(Lang.c(player, "player.item.place_tower"));
        placeTowerItem.setItemMeta(placeTowerItemMeta);
        ItemIdentity.mark(placeTowerItem, plugin, ItemIdentity.PLACE_TOWER);

        ItemStack summonMobItem = new ItemStack(Material.NETHER_STAR, 1);
        ItemMeta summonMobItemMeta = summonMobItem.getItemMeta();
        summonMobItemMeta.displayName(Lang.c(player, "player.item.summon_mob"));
        summonMobItem.setItemMeta(summonMobItemMeta);
        ItemIdentity.mark(summonMobItem, plugin, ItemIdentity.SUMMON_MOB);

        ItemStack upgradeTowerItem = new ItemStack(Material.EXPERIENCE_BOTTLE, 1);
        ItemMeta upgradeTowerItemMeta = upgradeTowerItem.getItemMeta();
        upgradeTowerItemMeta.displayName(Lang.c(player, "player.item.upgrade_tower"));
        upgradeTowerItem.setItemMeta(upgradeTowerItemMeta);
        ItemIdentity.mark(upgradeTowerItem, plugin, ItemIdentity.UPGRADE_TOWER);

        player.getInventory().addItem(placeTowerItem);
        player.getInventory().addItem(summonMobItem);
        player.getInventory().addItem(upgradeTowerItem);
        // Resets the skill cooldown, resolves the saved/default skill and gives
        // the skill item (a BLAZE_ROD identified by the tw_item PDC tag).
        skillManager.onGameStart(this);
        GameSounds.play(player, SoundCue.GAME_START);
    }

    /**
     * Restores the in-arena player state at the start of the next round of a
     * multi-round match.
     *
     * <p>This deliberately does NOT end the session: state stays
     * {@link SessionState#PLAYING}, and the track/team/team-economy references,
     * the player's session snapshot, inventory (tower/summon/upgrade/skill
     * items), selected skill and shared resources are all preserved. Only the
     * round-scoped physical state is restored: teleport to the lane spawn,
     * adventure mode + flight, full health/hunger/saturation, no fire/fall
     * damage. Offline reconnect-grace members are skipped here; their normal
     * {@link #restoreAfterReconnect(Player)} path handles the same state.</p>
     */
    public void beginNextRound(Track expectedTrack) {
        if (state != SessionState.PLAYING || track == null || game == null || track != expectedTrack) return;
        if (!player.isOnline()) return;
        // A player still on the death screen is restored by PlayerDeathListener
        // on respawn; touching health/teleport now would race the respawn.
        if (player.isDead()) return;
        player.closeInventory();
        Location spawn = track.getPlayerSpawn() != null
                ? track.getPlayerSpawn().clone()
                : track.getTrackSpawn().clone().add(0, 2, 0);
        player.teleport(spawn);
        player.setGameMode(GameMode.ADVENTURE);
        player.setAllowFlight(true);
        player.setFlying(true);
        player.setInvulnerable(true);
        player.setFireTicks(0);
        player.setFallDistance(0F);
        player.setHealth(20.0);
        player.setFoodLevel(20);
        player.setSaturation(20F);
    }

    public void gameEnd(boolean lost) {
        gameEnd(lost, true);
    }

    /**
     * @param showTitle false when the player left their team mid-game: their
     *                  game state is cleaned up and counted as a loss, but the
     *                  "team lost" title would be wrong because the teammate
     *                  keeps playing.
     */
    public void gameEnd(boolean lost, boolean showTitle) {
        boolean wasTeam = track != null && track.isTeam();
        boolean ranked = game == null || game.isRankedMatch();
        detachFromSession(SessionState.IDLE, SessionScope.EMPTY);
        finishGame(lost, wasTeam, ranked, showTitle, Component.empty());
        releaseLease();
        if (!player.isOnline()) {
            // Offline participation settled (grace expired, lane died while
            // away, or team won while away): drop the retained TWPlayer so the
            // next login starts fresh as a normal lobby player.
            UUID id = player.getUniqueId();
            sessionService().remove(id, this);
            PlayerStats.closePlayerInstance(id);
        }
    }

    /**
     * Switches an eliminated player into vanilla spectator mode while the rest
     * of the match continues. Active-game state (skills, sidebar, inventory,
     * protection) is released exactly like a normal game end, but instead of
     * teleporting back to the lobby the player stays where they are and can
     * fly around to watch. The loss stat, title and sound are still recorded.
     */
    public void enterSpectator(Game game) {
        if (game == null || spectatingGame != null) return;
        boolean wasTeam = track != null && track.isTeam();
        boolean ranked = game.isRankedMatch();
        SessionScope spectatorScope = SessionScope.forMatch(game.getMatchId(),
                track == null ? null : track.getUUID().toString(), game.getArenaName());
        detachFromSession(SessionState.SPECTATING, spectatorScope);
        spectatingGame = game;
        if (!game.addSpectator(this)) {
            spectatingGame = null;
            detachFromSession(SessionState.IDLE, SessionScope.EMPTY);
            releaseLease();
            return;
        }
        player.setGameMode(GameMode.SPECTATOR);
        player.setInvulnerable(true);
        player.setFireTicks(0);
        player.setFallDistance(0F);
        player.setHealth(20.0);
        player.setFoodLevel(20);
        player.setSaturation(20F);
        advancePlayerLease(io.github.arcadecore.api.LeaseState.SPECTATING);
        player.sendMessage(Lang.c(player, "spectator.entered"));
        // The eliminated player keeps watching: pair the loss title with the
        // wait hint so they know the match continues without them.
        finishGame(true, wasTeam, ranked, true, Lang.c(player, "game.lost_subtitle"));
    }

    /**
     * Leaves spectator mode and returns to the lobby location.
     *
     * @param matchEnded true when the match just finished (different message),
     *                   false when the spectator chose to stop watching
     */
    public void leaveSpectator(boolean matchEnded) {
        if (state != SessionState.SPECTATING) return;
        transitionTo(SessionState.IDLE, SessionScope.EMPTY);
        spectatingGame = null;
        player.setFireTicks(0);
        player.setFallDistance(0F);
        player.setHealth(20.0);
        player.setFoodLevel(20);
        player.setSaturation(20F);
        if (!player.isOnline()) return;
        player.setGameMode(GameMode.ADVENTURE);
        player.setAllowFlight(false);
        player.setFlying(false);
        player.setInvulnerable(false);
        releaseLease();
        player.sendMessage(Lang.c(player, matchEnded ? "spectator.match_over" : "spectator.left"));
    }

    /**
     * Clears spectator state on disconnect without teleporting or messaging.
     * The game mode is reset while the quitting player is still online so the
     * saved player data does not keep SPECTATOR for the next login.
     */
    public void clearSpectatorOnQuit() {
        if (state != SessionState.SPECTATING) return;
        transitionTo(SessionState.IDLE, SessionScope.EMPTY);
        spectatingGame = null;
        if (player.isOnline()) {
            player.setGameMode(GameMode.ADVENTURE);
            player.setAllowFlight(false);
            player.setFlying(false);
            player.setInvulnerable(false);
        }
        releaseLease();
    }

    public boolean isSpectating() {
        return state == SessionState.SPECTATING;
    }

    /** Match being watched after elimination, or null when not spectating. */
    public Game getSpectatingGame() {
        return spectatingGame;
    }

    // ------------------------------------------------------------------
    // Mid-match disconnect grace / reconnect
    // ------------------------------------------------------------------

    /** True after an active-match disconnect while the grace timer is pending. */
    public boolean isReconnecting() {
        return state == SessionState.RECONNECT_GRACE;
    }

    /** False while this object holds the offline Player during the grace window. */
    public boolean isOnline() {
        return player != null && player.isOnline();
    }

    /**
     * Shared lane deadline in server ticks, or 0 when not in reconnect grace.
     * @deprecated the old millisecond clock was replaced by a single server-tick clock;
     *             use {@link ReconnectGraceService#expiresAtTick(UUID)} instead.
     */
    @Deprecated
    public long getReconnectExpiresAtMillis() {
        return reconnectGraceService.expiresAtTick(id());
    }

    /**
     * Holds an active participant's lane/team slot after a disconnect.
     * The inventory is snapshotted in memory and cleared from the outgoing
     * Player so the saved player data stays clean; the expiry task applies
     * the old disconnect-forfeit path if the player does not return in time.
     *
     * @return false when the grace is disabled or could not be scheduled, in
     *         which case the caller falls back to immediate leave handling
     */
    private boolean beginReconnectGrace() {
        int configuredSeconds = Settings.getInt("game.reconnect_grace_seconds");
        if (!ReconnectRules.isEnabled(configuredSeconds) || track == null || game == null) return false;
        int seconds = ReconnectRules.effectiveGraceSeconds(configuredSeconds);
        discardSavedReconnectInventory();
        snapshotAndClearReconnectInventory();
        // The lobby baseline (inventory, scoreboard, position) belongs to
        // ArcadeCore. TowerWars only clears its own game effects here; if the
        // grace expires the lease is released and Core restores the baseline
        // (or keeps it pending until the next join).
        player.setAllowFlight(false);
        player.setFlying(false);
        player.setInvulnerable(false);
        player.setFireTicks(0);
        ReconnectGraceService.LaneKey lane = new ReconnectGraceService.LaneKey(
                game.getMatchId(), track.getUUID());
        boolean graceStarted;
        try {
            graceStarted = reconnectGraceService.begin(id(), lane, configuredSeconds, this::expireReconnectGrace);
        } catch (RuntimeException ex) {
            graceStarted = false;
        }
        if (!graceStarted) {
            // Scheduler unavailable or grace disabled: fall back to immediate forfeit.
            discardSavedReconnectInventory();
            return false;
        }
        transitionTo(SessionState.RECONNECT_GRACE);
        advancePlayerLease(io.github.arcadecore.api.LeaseState.RECONNECT_GRACE);
        try {
            if (sidebar != null) sidebar.delete();
        } catch (Exception ignored) {
            // Sidebar cleanup on quit is best-effort.
        }
        sidebar = null;
        try {
            player.closeInventory();
        } catch (RuntimeException ignored) {
            // Player may already be in the middle of disconnecting.
        }
        // Tell online lane/team mates why this member is (temporarily) gone.
        for (TWPlayer member : new ArrayList<>(track.getMembers())) {
            if (member == this || !member.isOnline()) continue;
            Player mate = member.getPlayer();
            mate.sendMessage(Lang.c(mate, "reconnect.track_held", player.displayName(), seconds));
        }
        GameEvents.fire(new TowerWarsReconnectStartEvent(id(), game.getMatchId(), track.getUUID(),
                seconds, reconnectGraceService.expiresAtTick(id())));
        return true;
    }

    private void snapshotAndClearReconnectInventory() {
        PlayerInventory inventory = player.getInventory();
        ItemStack[] contents = inventory.getContents();
        savedReconnectContents = new ItemStack[contents.length];
        for (int i = 0; i < contents.length; i++) {
            savedReconnectContents[i] = contents[i] == null ? null : contents[i].clone();
        }
        ItemStack[] armor = inventory.getArmorContents();
        savedReconnectArmor = new ItemStack[armor.length];
        for (int i = 0; i < armor.length; i++) {
            savedReconnectArmor[i] = armor[i] == null ? null : armor[i].clone();
        }
        ItemStack offhand = inventory.getItemInOffHand();
        savedReconnectOffhand = offhand == null ? null : offhand.clone();
        inventory.clear();
        inventory.setArmorContents(new ItemStack[armor.length]);
        inventory.setItemInOffHand(null);
        player.setItemOnCursor(null);
    }

    private void restoreReconnectInventory(Player target) {
        if (target == null) return;
        PlayerInventory inventory = target.getInventory();
        inventory.clear();
        target.setItemOnCursor(null);
        if (savedReconnectContents != null) inventory.setContents(savedReconnectContents);
        if (savedReconnectArmor != null) inventory.setArmorContents(savedReconnectArmor);
        if (savedReconnectOffhand != null) inventory.setItemInOffHand(savedReconnectOffhand);
        discardSavedReconnectInventory();
    }

    private void discardSavedReconnectInventory() {
        savedReconnectContents = null;
        savedReconnectArmor = null;
        savedReconnectOffhand = null;
    }

    /**
     * Shared lane deadline reached: the player did not reconnect in time, so
     * apply the offline disconnect-forfeit handling (offline-safe).
     */
    private void expireReconnectGrace() {
        if (state != SessionState.RECONNECT_GRACE) return;
        UUID expiredMatchId = game == null ? null : game.getMatchId();
        UUID expiredLaneId = track == null ? null : track.getUUID();
        discardSavedReconnectInventory();
        UUID id = player.getUniqueId();
        try {
            // leaveQueue sees RECONNECT_GRACE and applies the offline forfeit path,
            // which transitions this session back to IDLE through gameEnd().
            gameManager.leaveQueue(this);
            if (state == SessionState.RECONNECT_GRACE || state == SessionState.PLAYING) {
                detachFromSession(SessionState.IDLE, SessionScope.EMPTY);
            }
            skillManager.onPlayerLeave(this);
        } finally {
            if (state != SessionState.IDLE) {
                detachFromSession(SessionState.IDLE, SessionScope.EMPTY);
            }
            reconnectGraceService.restore(id);
            PlayerStats.closePlayerInstance(id);
            sessionService().remove(id, this);
            // Offline and no longer owned by TowerWars: release the Core lease.
            // Core removes the party seat for an offline player and keeps the
            // lobby baseline pending for the next join.
            releaseLease();
            // Notification after the offline forfeit has been fully applied.
            if (expiredMatchId != null && expiredLaneId != null) {
                GameEvents.fire(new TowerWarsReconnectExpireEvent(id, expiredMatchId, expiredLaneId));
            }
        }
    }

    /**
     * Called from {@code PlayerJoinEvent} before creating a fresh TWPlayer.
     * If this UUID has a live grace record and the window has not elapsed,
     * reattach the new Player object and restore inventory, position, flight,
     * sidebar and lane membership. Returns false when a fresh lobby TWPlayer
     * should be created instead.
     */
    public boolean restoreAfterReconnect(Player newPlayer) {
        if (state != SessionState.RECONNECT_GRACE || newPlayer == null || player == null
                || !newPlayer.getUniqueId().equals(player.getUniqueId())) {
            return false;
        }
        long now = Bukkit.getCurrentTick();
        long expiresAtTick = reconnectGraceService.expiresAtTick(id());
        if (!ReconnectRules.canRestore(true, game != null && track != null,
                now, expiresAtTick)) {
            // Expired on the server tick clock, or state was already torn down: finish the
            // old participation and let the caller create a fresh lobby entry.
            expireReconnectGrace();
            return false;
        }
        int secondsLeft = ReconnectRules.remainingSeconds(now, expiresAtTick);
        reconnectGraceService.restore(id());
        transitionTo(SessionState.PLAYING);
        advancePlayerLease(io.github.arcadecore.api.LeaseState.PLAYING);
        this.player = newPlayer;
        restoreReconnectInventory(newPlayer);
        newPlayer.closeInventory();
        newPlayer.setGameMode(GameMode.ADVENTURE);
        Location spawnLocation = track.getPlayerSpawn() != null
                ? track.getPlayerSpawn().clone()
                : track.getTrackSpawn().clone().add(0, 2, 0);
        newPlayer.teleport(spawnLocation);
        newPlayer.setAllowFlight(true);
        newPlayer.setFlying(true);
        newPlayer.setInvulnerable(true);
        newPlayer.setFireTicks(0);
        newPlayer.setFallDistance(0F);
        newPlayer.setHealth(20.0);
        newPlayer.setFoodLevel(20);
        newPlayer.setSaturation(20F);
        // Rebuild the sidebar against the new Player object (the old
        // scoreboard was deleted on disconnect).
        this.sidebar = new Sidebar(game, this);
        updateSidebar(true);
        newPlayer.sendMessage(Lang.c(newPlayer, "reconnect.restored", secondsLeft));
        if (track.isTeam()) {
            for (TWPlayer member : new ArrayList<>(track.getMembers())) {
                if (member == this || !member.isOnline()) continue;
                Player mate = member.getPlayer();
                mate.sendMessage(Lang.c(mate, "reconnect.teammate_returned", newPlayer.displayName()));
            }
        }
        GameEvents.fire(new TowerWarsReconnectRestoreEvent(id(), game.getMatchId(), track.getUUID(), secondsLeft));
        return true;
    }

    /**
     * Single idempotent teardown shared by {@code gameEnd}, {@code leaveServer},
     * {@code expireReconnectGrace} and {@code abortGame}. Clears skill state,
     * sidebar, reconnect grace, inventory and protection while the old
     * track/game references are still set, then applies the controlled state
     * transition. Restoring the lobby baseline and teleporting back to the
     * lobby is ArcadeCore's job when the lease is released.
     */
    private void detachFromSession(SessionState nextState, SessionScope nextScope) {
        if (state == SessionState.SPECTATING) {
            Game watched = spectatingGame;
            spectatingGame = null;
            if (watched != null) watched.removeSpectator(this);
        }
        if (state == SessionState.IDLE && track == null && game == null
                && sidebar == null && !reconnectGraceService.isReconnecting(id())) {
            transitionTo(nextState, nextScope);
            return;
        }
        // Clean up cooldowns, portals and fireballs owned by this lane while
        // the track reference is still available.
        skillManager.onGameEnd(this, track);
        track = null;
        game = null;
        team = null;
        try {
            if (sidebar != null) sidebar.delete();
        } catch (Exception e) {
            System.out.println("Sidebar couldn't be deleted.");
        }
        sidebar = null;
        UUID id = id();
        if (id != null) {
            reconnectGraceService.restore(id);
        }
        discardSavedReconnectInventory();
        if (player != null && player.isOnline()) {
            player.getInventory().clear();
            player.closeInventory();
            player.setInvulnerable(false);
        }
        transitionTo(nextState, nextScope);
    }

    /**
     * Records the result and shows the winner/loser title and sound. Shared
     * by normal lobby return and by elimination into spectator mode.
     */
    private void finishGame(boolean lost, boolean wasTeam, boolean ranked, boolean showTitle,
                            Component lostSubtitle) {
        // Unranked endings (server shutdown, admin abort, failed start,
        // internal error) must never affect win/loss statistics or show a
        // misleading result title.
        if (ranked) {
            if (lost) {
                if (PlayerStats.trackingEnabled) PlayerStats.getStats(player.getUniqueId()).increaseGames_lost();
                if (showTitle && player.isOnline())
                    player.showTitle(Title.title(Lang.c(player, wasTeam ? "teams.lost" : "game.lost"),
                            lostSubtitle, Title.DEFAULT_TIMES));
            } else {
                if (PlayerStats.trackingEnabled) PlayerStats.getStats(player.getUniqueId()).increaseGames_won();
                if (showTitle && player.isOnline())
                    player.showTitle(Title.title(Lang.c(player, wasTeam ? "teams.won" : "game.won"),
                            Lang.c(player, "game.won_subtitle"), Title.DEFAULT_TIMES));
            }
            if (showTitle && player.isOnline())
                GameSounds.play(player, lost ? SoundCue.DEFEAT : SoundCue.VICTORY);
            if (PlayerStats.trackingEnabled) PlayerStats.getStats(player.getUniqueId()).saveToDatabase();
        }
    }

    public void openArenaEditorInventory(ArenaEditor arenaEditor) {
        player.openInventory(new EditorOptionsInventory(plugin, this, arenaEditor).getInventory());
    }

    /** True when no session currently owns this player. */
    public boolean isIdle() {
        return state == SessionState.IDLE;
    }

    /**
     * Advances the lease owned by this player inside its ticket. When
     * {@code matchId} is non-null the whole ticket is advanced and the match id
     * is bound (required for PLAYING/SPECTATING/RECONNECT_GRACE).
     */
    private void advanceLease(UUID matchId, io.github.arcadecore.api.LeaseState state) {
        if (arcade == null || player == null) return;
        UUID ticket = ticketId();
        if (ticket == null) return;
        try {
            if (matchId != null) {
                arcade.advance(player.getUniqueId(), ticket, matchId, state);
            } else {
                arcade.advancePlayer(player.getUniqueId(), ticket, state);
            }
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("Could not advance ArcadeCore lease for "
                    + player.getName() + " to " + state + ": " + ex);
        }
    }

    /**
     * Advances only this player's lease inside its ticket. Used for
     * per-player states (spectating, reconnect grace and reconnect restore)
     * where the rest of a shared party ticket must keep its current state.
     */
    private void advancePlayerLease(io.github.arcadecore.api.LeaseState state) {
        if (arcade == null || player == null) return;
        UUID ticket = ticketId();
        if (ticket == null) return;
        try {
            if (!arcade.advancePlayer(player.getUniqueId(), ticket, state)) {
                plugin.getLogger().warning("Could not advance ArcadeCore lease for "
                        + player.getName() + " to " + state + ": rejected");
            }
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("Could not advance ArcadeCore lease for "
                    + player.getName() + " to " + state + ": " + ex);
        }
    }

    /** @return this session's Core ticket, falling back to the live lease's ticket */
    private UUID ticketId() {
        if (leaseTicket != null) return leaseTicket;
        if (arcade == null || player == null) return null;
        return arcade.leaseOf(player.getUniqueId())
                .filter(lease -> io.github.pako25.towerWars.application.lobby.ArcadeGateway.GAME_ID
                        .equals(lease.gameId()))
                .map(io.github.arcadecore.api.PlayerLease::ticketId)
                .orElse(null);
    }

    /** Associates this session with the Core ticket acquired for its queue join. */
    public void setLeaseTicket(UUID ticketId) {
        this.leaseTicket = ticketId;
    }

    /** Clears the ticket association when the ticket has been released elsewhere. */
    public void clearLeaseTicket(UUID ticketId) {
        if (ticketId != null && ticketId.equals(leaseTicket)) leaseTicket = null;
    }

    /** Releases this player's Core lease with expected game + ticket checks. */
    private void releaseLease() {
        if (arcade == null || player == null) return;
        UUID ticket = ticketId();
        try {
            if (ticket != null) {
                arcade.releasePlayer(player.getUniqueId(), ticket);
            }
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("Could not release ArcadeCore lease for "
                    + player.getName() + ": " + ex);
        } finally {
            leaseTicket = null;
        }
    }

    /** Voluntary queue exit: releases this player's Core lease so Core returns them to the lobby. */
    public void releaseLeaseForQueueExit() {
        releaseLease();
    }

    /**
     * Aborts match participation without win/loss accounting (failed start or
     * internal error): releases active game state and the Core lease.
     */
    public void abortGame() {
        if (state == SessionState.PLAYING || state == SessionState.PREPARING
                || state == SessionState.SPECTATING || state == SessionState.RECONNECT_GRACE) {
            detachFromSession(SessionState.IDLE, SessionScope.EMPTY);
        } else if (state == SessionState.QUEUED) {
            transitionTo(SessionState.IDLE, SessionScope.EMPTY);
        }
        releaseLease();
    }

    /**
     * Quit path driven by ArcadeCore's {@code onPlayerQuit}. A live in-match
     * player keeps the Core lease during TowerWars' reconnect grace; everyone
     * else has the lease released so Core can restore the lobby baseline.
     */
    public void leaveServer() {
        clearBossBar();
        if (state == SessionState.SPECTATING) {
            Game watched = spectatingGame;
            clearSpectatorOnQuit();
            if (watched != null) watched.removeSpectator(this);
        }
        if (state == SessionState.PREPARING) {
            gameManager.leaveQueue(this);
            track = null;
            game = null;
            team = null;
        }
        if (state == SessionState.PLAYING) {
            // Mid-match disconnect: hold lane/team state for the configured
            // grace window so an accidental disconnect can reconnect. When
            // the grace is disabled/zero we fall through to the old immediate
            // forfeit path below.
            if (beginReconnectGrace()) return;
            gameManager.leaveQueue(this);
            track = null;
            game = null;
            team = null;
            sidebar = null;
        }
        if (state == SessionState.EDITING) {
            ArenaEditor.discardOnQuit(this);
        }
        if (state == SessionState.QUEUED) {
            gameManager.leaveQueue(this);
        }
        // Idempotent safety net: any leftover active-game reference or grace
        // handle is released through the same teardown used by gameEnd/abort.
        detachFromSession(SessionState.IDLE, SessionScope.EMPTY);
        skillManager.onPlayerLeave(this);
        PlayerStats.closePlayerInstance(player.getUniqueId());
        if (!isReconnecting()) releaseLease();
    }

    public void updateSidebar(boolean tracksChanged) {
        if (sidebar == null || game == null || !player.isOnline()) return;
        sidebar.updateSidebar(getCoin(), getIncome(), game.getIncomeTimer(), game.getGameTimer(), tracksChanged);
    }

    public void clearBossBar() {
        if (bossBar != null) {
            player.hideBossBar(bossBar);
            bossBar = null;
        }
    }

    public void setBossBar(BossBar bossBar) {
        if (this.bossBar != null) clearBossBar();
        this.bossBar = bossBar;
        player.showBossBar(bossBar);
    }

    /**
     * Adds one income payment to the shared team pool and tells this player
     * about it. {@code Track.giveIncome()} uses the once-per-team path instead
     * (adds the pool once, then calls {@link #sendIncomeMessage(int)} on every
     * member), so a two-player team never gets paid twice.
     */
    public void receiveIncome() {
        if (team != null) {
            int amount = team.getIncome();
            team.addCoin(amount);
            sendIncomeMessage(amount);
        } else {
            coin += income;
            sendIncomeMessage(income);
        }
    }

    /** Sends the "+X gold" passive-income line to this player only. */
    public void sendIncomeMessage(int amount) {
        if (!player.isOnline()) return;
        player.sendMessage(Lang.c(player, "player.income_received",
                Component.text("+" + amount, NamedTextColor.GOLD)));
    }

    public void increaseCoin(int amount) {
        if (team != null) team.addCoin(amount);
        else coin += amount;
    }

    public void increaseIncome(int amount) {
        if (team != null) team.addIncome(amount);
        else income += amount;
    }

    public boolean buyForCoin(int amount) {
        boolean success;
        if (team != null) {
            success = team.spend(amount);
        } else {
            success = amount >= 0 && amount <= coin;
            if (success) coin = coin - amount;
        }
        if (success) {
            if (PlayerStats.trackingEnabled) PlayerStats.getStats(player.getUniqueId()).increaseGold_spent(amount);
            return true;
        }
        player.sendMessage(Lang.c(player, "player.not_enough_gold"));
        return false;
    }

    /** Deducts gold that was already checked against {@link #getCoin()}. */
    private void deductCoin(int amount) {
        if (team != null) team.spend(amount);
        else coin -= amount;
    }

    public void increaseStock() {
        if (game == null) return;
        // 0.4: shared stock refills +1 per second up to 30; "The re-stock speed
        // is increased over time as well as with each team elimination".
        int cap = Settings.getInt("stock.cap");
        int perSecond = Settings.getInt("stock.refill_per_second");
        // tickCounter advances 4 times per second (see Game.tickGame).
        int speedupEverySeconds = Math.max(1, Settings.getInt("stock.refill_speedup_every_seconds"));
        int eliminationBonus = Settings.getInt("stock.refill_elimination_bonus");
        int maxPerTick = Settings.getInt("stock.refill_max_per_tick");
        int amount = perSecond
                + (game.getTickCounter() / (speedupEverySeconds * 4))
                + game.getRoundEliminations() * eliminationBonus;
        amount = Math.min(amount, maxPerTick);
        if (usesSharedStock()) {
            if (team != null) team.addStock(amount, cap);
        } else {
            if (stock < cap) stock += amount;
            if (stock > cap) stock = cap;
        }
        if (summonMobInventory != null && !summonMobInventory.getInventory().getViewers().isEmpty())
            summonMobInventory.loadInventory();
    }

    public void freeze() {
        player.setInvulnerable(true);
        List<PotionEffect> effects = List.of(
                new PotionEffect(PotionEffectType.SLOWNESS, PotionEffect.INFINITE_DURATION, 255, false, false, false),
                new PotionEffect(PotionEffectType.BLINDNESS, PotionEffect.INFINITE_DURATION, 1, false, false, false),
                new PotionEffect(PotionEffectType.JUMP_BOOST, PotionEffect.INFINITE_DURATION, 255, false, false, false)
        );
        player.addPotionEffects(effects);
        player.setGameMode(GameMode.ADVENTURE);
    }

    public void unfreeze() {
        player.setInvulnerable(false);
        player.removePotionEffect(PotionEffectType.SLOWNESS);
        player.removePotionEffect(PotionEffectType.BLINDNESS);
        player.removePotionEffect(PotionEffectType.JUMP_BOOST);
        // Only the temporary freeze state is undone here; the lobby baseline
        // (game mode, inventory, scoreboard) stays owned by ArcadeCore until the
        // editing lease is released.
        if (player.getPreviousGameMode() != null) {
            player.setGameMode(player.getPreviousGameMode());
        } else {
            player.setGameMode(GameMode.ADVENTURE);
        }
    }

    public int getIncome() {
        return team != null ? team.getIncome() : income;
    }

    public int getStock() {
        if (usesSharedStock() && team != null) return team.getStock();
        return stock;
    }

    private boolean usesSharedStock() {
        return game != null && game.getModeDefinition() != null
                && game.getModeDefinition().rulesetPolicy().sharedStock();
    }

    public boolean isInGame() {
        return state == SessionState.PLAYING;
    }

    public boolean isPreparing() {
        return state == SessionState.PREPARING;
    }

    /**
     * Moves the player into the in-map pre-match preparation phase. The Game
     * owns teleporting and item creation (wool selectors, skill book) so every
     * participant follows one path.
     */
    public void enterPreparation(Game game) {
        this.track = null;
        this.team = null;
        this.game = game;
        transitionTo(SessionState.PREPARING,
                SessionScope.forMatch(game.getMatchId(), null, game.getArenaName()));
        // Bind the match id and move the whole shared ticket QUEUED -> PREPARING.
        advanceLease(game.getMatchId(), io.github.arcadecore.api.LeaseState.PREPARING);
        clearBossBar();
        player.closeInventory();
        player.setGameMode(GameMode.ADVENTURE);
        player.setAllowFlight(true);
        player.setFlying(true);
        player.setInvulnerable(true);
        player.setFallDistance(0F);
        player.setFoodLevel(20);
        player.setSaturation(20F);
        player.setHealth(20);
        player.setFireTicks(0);
        player.getInventory().clear();
    }

    /** Leaves the in-map preparation phase, either back to the queue area or on disconnect. */
    public void exitPreparation(boolean restoreLocation) {
        if (state != SessionState.PREPARING) return;
        transitionTo(SessionState.IDLE, SessionScope.EMPTY);
        game = null;
        track = null;
        team = null;
        clearBossBar();
        if (player.isOnline()) {
            player.sendActionBar(Component.empty());
            player.closeInventory();
            player.getInventory().clear();
            player.setAllowFlight(false);
            player.setFlying(false);
            player.setInvulnerable(false);
        }
        // Leaving the preparation lobby drops TowerWars' ownership: Core
        // restores the lobby baseline and returns the player to the lobby.
        releaseLease();
    }

    public int getCoin() {
        return team != null ? team.getCoin() : coin;
    }

    /** Shared pool of this player's current team, or null outside a game. */
    public TeamState getTeamState() {
        return team;
    }

    public boolean isInEditor() {
        return state == SessionState.EDITING;
    }

    /** @deprecated use {@link #transitionTo(SessionState, SessionScope)}. */
    @Deprecated
    public void setInEditor(boolean inEditor) {
        if (inEditor) {
            transitionTo(SessionState.EDITING, SessionScope.EMPTY);
        } else {
            transitionTo(SessionState.IDLE, SessionScope.EMPTY);
        }
    }

    public ArenaEditor getActiveArenaEditor() {
        return activeArenaEditor;
    }

    public void setActiveArenaEditor(ArenaEditor arenaEditor) {
        activeArenaEditor = arenaEditor;
    }

    /** @deprecated use {@code PluginContext.sessionService()} directly. */
    @Deprecated
    public static Map<UUID, TWPlayer> debugGetTWPlayerMap() {
        return sessionService().asMap();
    }

    /** @deprecated use {@link #transitionTo(SessionState, SessionScope)}. */
    @Deprecated
    public void setInLobby(boolean inLobby) {
        if (inLobby) {
            transitionTo(SessionState.QUEUED, SessionScope.EMPTY);
        } else {
            transitionTo(SessionState.IDLE, SessionScope.EMPTY);
        }
    }

    public boolean isInLobby() {
        return state == SessionState.QUEUED;
    }

    public Game getGame() {
        return game;
    }

    public BossBar getBossBar() {
        return bossBar;
    }

    // ------------------------------------------------------------------
    // Player skill state (managed by SkillManager)
    // ------------------------------------------------------------------

    public SkillType getSkillType() {
        return skillType;
    }

    public SkillManager getSkillManager() {
        return skillManager;
    }

    public AutoSummonManager getAutoSummonManager() {
        return autoSummonManager;
    }

    /** @return the Core ticket of this session's queue/match, or null when unset */
    public UUID getLeaseTicket() {
        return leaseTicket;
    }

    public void setSkillType(SkillType skillType) {
        this.skillType = skillType;
    }

    public int getSkillReadyTick() {
        return skillReadyTick;
    }

    public void setSkillReadyTick(int skillReadyTick) {
        this.skillReadyTick = skillReadyTick;
    }

    /** Called on game start/end/leave; a new game always starts with the skill ready. */
    public void resetSkillCooldown() {
        this.skillReadyTick = 0;
    }
}
