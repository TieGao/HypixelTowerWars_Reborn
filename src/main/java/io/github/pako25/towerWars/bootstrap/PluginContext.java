package io.github.pako25.towerWars.bootstrap;

import io.github.pako25.towerWars.GameManagment.AutoSummonManager;
import io.github.pako25.towerWars.GameManagment.GameManager;
import io.github.pako25.towerWars.GameManagment.MapEventManager;
import io.github.pako25.towerWars.GameManagment.SignManager;
import io.github.pako25.towerWars.Player.PlayerSnapshot;
import io.github.pako25.towerWars.Player.TWPlayer;
import io.github.pako25.towerWars.Skill.SkillManager;
import io.github.pako25.towerWars.application.session.PlayerSessionService;
import io.github.pako25.towerWars.Tower.ProjectileDespawnListener;
import io.github.pako25.towerWars.Tower.Tower;
import io.github.pako25.towerWars.config.CustomConfig;
import io.github.pako25.towerWars.content.mob.AbilityDispatcher;
import io.github.pako25.towerWars.content.mob.AbilityRegistry;
import io.github.pako25.towerWars.domain.mob.MobCatalog;
import io.github.pako25.towerWars.content.tower.TowerCatalog;
import io.github.pako25.towerWars.content.tower.TowerFactory;
import io.github.pako25.towerWars.application.status.StatusEffectService;
import io.github.pako25.towerWars.application.match.MatchService;
import io.github.pako25.towerWars.application.match.ReconnectGraceService;
import io.github.pako25.towerWars.application.party.PartyManager;
import io.github.pako25.towerWars.domain.mob.MobRegistry;
import io.github.pako25.towerWars.domain.tower.TowerRegistry;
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
    private final PlayerSessionService<TWPlayer, PlayerSnapshot> sessionService = new PlayerSessionService<>();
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
    private PartyManager partyManager;
    private ProjectileDespawnListener projectileDespawnListener;

    private PluginContext(JavaPlugin plugin) {
        this.plugin = plugin;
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

    /** Instance-owned registry of player sessions and pending lobby snapshots. */
    public PlayerSessionService<TWPlayer, PlayerSnapshot> sessionService() {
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
        if (matchService == null) matchService = new MatchService(gameManager());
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

    public PartyManager partyManager() {
        if (partyManager == null) partyManager = PartyManager.getInstance();
        return partyManager;
    }

    public ProjectileDespawnListener projectileDespawnListener() {
        if (projectileDespawnListener == null) projectileDespawnListener = ProjectileDespawnListener.getInstance();
        return projectileDespawnListener;
    }

    /** Cross-wires collaborators that are created lazily after the game manager. */
    public void wire() {
        gameManager().bindCollaborators(signManager(), partyManager(), projectileDespawnListener());
        io.github.pako25.towerWars.Arena.TWMob.bindAbilityDispatcher(abilityDispatcher);
    }

    @Override
    public void close() {
        // Clear every static singleton field and this context. The actual
        // shutdown work (stopping tasks, closing DB) is done by TowerWars
        // before close() is invoked.
        sessionService.clear();
        TWPlayer.bindSessionService(null);
        reconnectGraceService.clear();
        Tower.bindFactory(null);
        io.github.pako25.towerWars.Arena.TWMob.bindAbilityDispatcher(null);
        towerFactory = null;
        mobRegistry = null;
        gameManager = null;
        matchService = null;
        skillManager = null;
        autoSummonManager = null;
        mapEventManager = null;
        signManager = null;
        partyManager = null;
        projectileDespawnListener = null;
        GameManager.resetInstance();
        SkillManager.resetInstance();
        AutoSummonManager.resetInstance();
        PartyManager.resetInstance();
        ProjectileDespawnListener.resetInstance();
        current = null;
    }
}
