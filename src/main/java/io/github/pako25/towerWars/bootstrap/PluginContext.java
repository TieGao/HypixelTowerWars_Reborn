package io.github.pako25.towerWars.bootstrap;

import io.github.pako25.towerWars.game.AutoSummonManager;
import io.github.pako25.towerWars.game.GameManager;
import io.github.pako25.towerWars.game.MapEventManager;
import io.github.pako25.towerWars.game.SignManager;
import io.github.pako25.towerWars.player.TWPlayer;
import io.github.pako25.towerWars.player.RankTabNameService;
import io.github.pako25.towerWars.skill.SkillManager;
import io.github.pako25.towerWars.api.TowerWarsService;
import io.github.pako25.towerWars.application.api.TowerWarsServiceAdapter;
import io.github.pako25.towerWars.application.event.GameEvents;
import io.github.pako25.towerWars.application.session.PlayerSessionService;
import io.github.pako25.towerWars.tower.ProjectileDespawnListener;
import io.github.pako25.towerWars.tower.Tower;
import io.github.pako25.towerWars.config.CustomConfig;
import io.github.pako25.towerWars.content.mob.AbilityDispatcher;
import io.github.pako25.towerWars.content.mob.AbilityRegistry;
import io.github.pako25.towerWars.domain.mob.MobCatalog;
import io.github.pako25.towerWars.content.tower.TowerCatalog;
import io.github.pako25.towerWars.content.tower.TowerFactory;
import io.github.pako25.towerWars.application.status.StatusEffectService;
import io.github.pako25.towerWars.application.match.MatchService;
import io.github.pako25.towerWars.application.match.ReconnectGraceService;
import io.github.pako25.towerWars.application.lobby.ArcadeGateway;
import io.github.pako25.towerWars.application.lobby.CoreArcadeGateway;
import io.github.pako25.towerWars.application.lobby.TowerWarsArcadeGame;
import io.github.pako25.towerWars.domain.mob.MobRegistry;
import io.github.pako25.towerWars.domain.tower.TowerRegistry;
import io.github.arcadecore.api.ArcadeApi;
import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * The single composition root of the plugin.
 *
 * <p>Owns the plugin instance and every long-lived manager/service. Business
 * code obtains collaborators through this context instead of calling each
 * class's own static singleton locator. Individual {@code getInstance()}
 * methods remain as deprecated bridges during the migration window and delegate
 * to the instances held here.</p>
 *
 * <p>{@link #close()} clears every held reference and resets the singleton
 * fields, so a disable/enable cycle never reuses objects from the previous
 * plugin instance.</p>
 */
public final class PluginContext implements AutoCloseable {

    private static volatile PluginContext current;

    private final JavaPlugin plugin;
    private final BukkitEventBridge eventBridge;
    private final PlayerSessionService<TWPlayer, Object> sessionService = new PlayerSessionService<>();
    private final ReconnectGraceService reconnectGraceService;
    private final AbilityRegistry abilityRegistry = AbilityRegistry.builtin();
    private final AbilityDispatcher abilityDispatcher = new AbilityDispatcher(abilityRegistry);
    private final StatusEffectService statusEffectService = new StatusEffectService();
    private MobRegistry mobRegistry;
    private TowerFactory towerFactory;
    private GameManager gameManager;
    private MatchService matchService;
    private SkillManager skillManager;
    private AutoSummonManager autoSummonManager;
    private MapEventManager mapEventManager;
    private SignManager signManager;
    private RankTabNameService rankTabNameService;
    private ArcadeApi arcadeApi;
    private ArcadeGateway arcade;
    private TowerWarsArcadeGame arcadeGame;
    private ProjectileDespawnListener projectileDespawnListener;
    private TowerWarsServiceAdapter towerWarsService;
    private boolean servicesRegistered;

    private PluginContext(JavaPlugin plugin) {
        this.plugin = plugin;
        // Bind the custom-event sink before any manager exists: events are a
        // no-op until a listener can actually receive them, and every business
        // path below only ever talks to the GameEvents facade.
        this.eventBridge = new BukkitEventBridge(plugin);
        GameEvents.bind(eventBridge);
        this.reconnectGraceService = new ReconnectGraceService(Bukkit::getCurrentTick,
                (delayTicks, task) -> {
                    org.bukkit.scheduler.BukkitTask bukkitTask = plugin.getServer().getScheduler()
                            .runTaskLater(plugin, task, Math.max(0L, delayTicks));
                    return bukkitTask::cancel;
                });
    }

    /** Creates the context for this plugin enable. */
    public static synchronized PluginContext initialise(JavaPlugin plugin) {
        if (current == null) {
            current = new PluginContext(plugin);
            TWPlayer.bindSessionService(current.sessionService());
        }
        return current;
    }

    public static PluginContext get() {
        PluginContext context = current;
        if (context == null) {
            throw new IllegalStateException("PluginContext is not initialised");
        }
        return context;
    }

    /** Null-safe access for shutdown paths. */
    public static PluginContext currentOrNull() {
        return current;
    }

    public JavaPlugin plugin() {
        return plugin;
    }

    /** Instance-owned registry of player sessions (lobby snapshots live in ArcadeCore). */
    public PlayerSessionService<TWPlayer, Object> sessionService() {
        return sessionService;
    }

    /** Shared-tick coordinator for team reconnect grace windows. */
    public ReconnectGraceService reconnectGraceService() {
        return reconnectGraceService;
    }

    /** Registry-backed ability multicast dispatcher (P2-02/P2-03). */
    public AbilityDispatcher abilityDispatcher() {
        return abilityDispatcher;
    }

    public AbilityRegistry abilityRegistry() {
        return abilityRegistry;
    }

    public StatusEffectService statusEffectService() {
        return statusEffectService;
    }

    /** Strict mob definitions derived from mobConfig.yml. */
    public synchronized MobRegistry mobRegistry() {
        if (mobRegistry == null) {
            var mobConfig = CustomConfig.getFileConfiguration("mobConfig");
            mobRegistry = MobCatalog.fromFlatConfig(
                    mobConfig == null ? java.util.Map.of() : mobConfig.getValues(true));
        }
        return mobRegistry;
    }

    /** Content-side tower registry and factory, derived from towerConfig.yml. */
    public synchronized TowerFactory towerFactory() {
        if (towerFactory == null) {
            var towerConfig = CustomConfig.getFileConfiguration("towerConfig");
            TowerRegistry registry = TowerCatalog.fromFlatConfig(
                    towerConfig == null ? java.util.Map.of() : towerConfig.getValues(true));
            towerFactory = new TowerFactory(registry);
            towerFactory.registerBuiltins();
            Tower.bindFactory(towerFactory);
        }
        return towerFactory;
    }

    public GameManager gameManager() {
        if (gameManager == null) gameManager = GameManager.getInstance();
        return gameManager;
    }

    /** Unified join/leave/force-start application service. */
    public MatchService matchService() {
        if (matchService == null) matchService = new MatchService(gameManager(), arcade(), sessionService());
        return matchService;
    }

    public SkillManager skillManager() {
        if (skillManager == null) skillManager = SkillManager.getInstance();
        return skillManager;
    }

    public AutoSummonManager autoSummonManager() {
        if (autoSummonManager == null) autoSummonManager = AutoSummonManager.getInstance();
        return autoSummonManager;
    }

    public MapEventManager mapEventManager() {
        if (mapEventManager == null) mapEventManager = new MapEventManager(gameManager());
        return mapEventManager;
    }

    public SignManager signManager() {
        if (signManager == null) signManager = new SignManager(gameManager(), matchService());
        return signManager;
    }

    /** Keeps TowerWars-owned Tab names and sidebar name tags on Core's rank colors. */
    public RankTabNameService rankTabNameService() {
        if (rankTabNameService == null) rankTabNameService = new RankTabNameService(sessionService);
        return rankTabNameService;
    }

    /**
     * Shared ArcadeCore gateway. Loaded lazily from Bukkit's services manager;
     * {@code plugin.yml} declares {@code depend: [ArcadeCore]} so the provider
     * is always present in production. Returns {@code null} only when Core is
     * missing (e.g. isolated unit environments).
     */
    public synchronized ArcadeGateway arcade() {
        if (arcade == null) {
            ArcadeApi api = arcadeApi != null ? arcadeApi : Bukkit.getServicesManager().load(ArcadeApi.class);
            if (api != null) {
                arcadeApi = api;
                arcade = new CoreArcadeGateway(api);
            }
        }
        return arcade;
    }

    /** ArcadeCore registration callbacks for TowerWars (lazy; null without Core). */
    public synchronized TowerWarsArcadeGame towerWarsArcadeGame() {
        if (arcadeGame == null && arcade() != null) {
            arcadeGame = new TowerWarsArcadeGame(gameManager(), skillManager(), autoSummonManager(),
                    reconnectGraceService(), sessionService(), matchService());
        }
        return arcadeGame;
    }

    public ProjectileDespawnListener projectileDespawnListener() {
        if (projectileDespawnListener == null) projectileDespawnListener = ProjectileDespawnListener.getInstance();
        return projectileDespawnListener;
    }

    /** Read-only public API implementation backed by the live managers. */
    public TowerWarsService towerWarsService() {
        if (towerWarsService == null) {
            towerWarsService = new TowerWarsServiceAdapter(gameManager(), sessionService(),
                    reconnectGraceService(), skillManager());
        }
        return towerWarsService;
    }

    /**
     * Publishes {@link TowerWarsService} through Bukkit's services manager.
     * Called once after every manager has been wired; idempotent.
     */
    public void registerServices() {
        if (servicesRegistered) return;
        Bukkit.getServicesManager().register(TowerWarsService.class, towerWarsService(), plugin,
                org.bukkit.plugin.ServicePriority.Normal);
        ArcadeApi api = arcadeApi != null ? arcadeApi : Bukkit.getServicesManager().load(ArcadeApi.class);
        if (api != null) {
            arcadeApi = api;
            TowerWarsArcadeGame game = towerWarsArcadeGame();
            if (game != null) {
                api.games().register(game);
                game.markRegistered(true);
            }
        } else {
            plugin.getLogger().warning("ArcadeCore API not found: TowerWars will not appear in the lobby selector.");
        }
        servicesRegistered = true;
    }

    /**
     * Seeds TowerWars lobby sessions for players already online when the game
     * registers (plugin /reload). Called after the stats repository is ready so
     * a seeded session does not cache an empty stats snapshot. Core's own
     * {@code onLobbyJoin} callbacks remain idempotent.
     */
    public void seedOnlineLobbySessions() {
        TowerWarsArcadeGame game = towerWarsArcadeGame();
        ArcadeApi api = arcadeApi;
        if (game == null || api == null) return;
        for (org.bukkit.entity.Player online : Bukkit.getOnlinePlayers()) {
            try {
                if (api.leases().leaseOf(online.getUniqueId()).isEmpty()) {
                    game.onLobbyJoin(online);
                }
            } catch (RuntimeException ex) {
                plugin.getLogger().warning("Could not seed TowerWars lobby session for "
                        + online.getName() + ": " + ex);
            }
        }
    }

    /** Cross-wires collaborators that are created lazily after the game manager. */
    public void wire() {
        gameManager().bindCollaborators(signManager(), arcade(), projectileDespawnListener());
        io.github.pako25.towerWars.arena.TWMob.bindAbilityDispatcher(abilityDispatcher);
    }

    @Override
    public void close() {
        // Clear every static singleton field and this context. The actual
        // shutdown work (stopping tasks, closing DB) is done by TowerWars
        // before close() is invoked.
        sessionService.clear();
        TWPlayer.bindSessionService(null);
        if (arcadeApi != null && arcadeGame != null) {
            try {
                arcadeApi.games().unregister(ArcadeGateway.GAME_ID);
            } catch (RuntimeException ignored) {
                // Core may already be disabled; its registry owns its own lifecycle.
            }
            arcadeGame.markRegistered(false);
        }
        if (towerWarsService != null) {
            // ServicesManager also unregisters a plugin's services when the
            // plugin is disabled; unregister explicitly so a disable/enable
            // cycle never leaves a stale provider visible to other plugins.
            try {
                Bukkit.getServicesManager().unregister(TowerWarsService.class, towerWarsService);
            } catch (RuntimeException ignored) {
                // Already unregistered by PluginManager#disablePlugin.
            }
        }
        GameEvents.bind(null);
        servicesRegistered = false;
        reconnectGraceService.clear();
        Tower.bindFactory(null);
        io.github.pako25.towerWars.arena.TWMob.bindAbilityDispatcher(null);
        towerFactory = null;
        mobRegistry = null;
        gameManager = null;
        matchService = null;
        skillManager = null;
        autoSummonManager = null;
        mapEventManager = null;
        signManager = null;
        rankTabNameService = null;
        arcadeGame = null;
        arcade = null;
        arcadeApi = null;
        projectileDespawnListener = null;
        towerWarsService = null;
        GameManager.resetInstance();
        SkillManager.resetInstance();
        AutoSummonManager.resetInstance();
        ProjectileDespawnListener.resetInstance();
        current = null;
    }
}
