package io.github.pako25.towerWars;

import io.github.pako25.towerWars.arena.AntiFire;
import io.github.pako25.towerWars.arena.ArenaChunkKeeper;
import io.github.pako25.towerWars.arena.ArenaWorlds;
import io.github.pako25.towerWars.audio.GameSounds;
import io.github.pako25.towerWars.bootstrap.PluginContext;
import io.github.pako25.towerWars.config.CustomConfig;
import io.github.pako25.towerWars.config.Settings;
import io.github.pako25.towerWars.editor.ArenaEditor;
import io.github.pako25.towerWars.editor.EditorClickListener;
import io.github.pako25.towerWars.game.ArenaBattlefieldCleaner;
import io.github.pako25.towerWars.game.AutoSummonManager;
import io.github.pako25.towerWars.game.GameManager;
import io.github.pako25.towerWars.game.MatchmakingProtectionListener;
import io.github.pako25.towerWars.game.PlayerStats;
import io.github.pako25.towerWars.game.PreparationListener;
import io.github.pako25.towerWars.game.SignManager;
import io.github.pako25.towerWars.lang.Lang;
import io.github.pako25.towerWars.player.Commands.MainCommand;
import io.github.pako25.towerWars.player.Listeners.*;
import io.github.pako25.towerWars.skill.SkillManager;
import io.github.pako25.towerWars.presentation.menu.MenuListener;
import io.github.pako25.towerWars.presentation.hud.HighlightService;
import io.github.pako25.towerWars.tower.ProjectileDespawnListener;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.List;

public class TowerWars {
    private static TowerWars towerWars;
    private final JavaPlugin plugin;

    private HighlightService highlightService;

    public static TowerWars initialiseInstance(JavaPlugin plugin) {
        PluginContext.initialise(plugin);
        towerWars = new TowerWars(plugin);
        return towerWars;
    }

    public static JavaPlugin getPlugin() {
        return towerWars.getPluginLocal();
    }

    private TowerWars(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    public void initialise() {
        initialiseConfigs();
        instantiateSingletons();
        // Expose the public read-only API once every manager is wired.
        PluginContext.get().registerServices();
        registerCommands();
        // Register listeners last: every manager/world they touch must already
        // be fully initialised (SignManager used to run during registerEvents
        // before arena worlds existed).
        registerEvents();
        try {
            PlayerStats.initialiseDatabaseConnection();
        } catch (Exception e) {
            plugin.getLogger().severe("Can not initialise database connection! Stats won't be tracked.");
            PlayerStats.trackingEnabled = false;
        }
        // Plugin /reload: Core routed already-online players before this game
        // registered, so create the lobby-side sessions now that the stats
        // repository is initialised.
        safe("lobby sessions", () -> PluginContext.get().seedOnlineLobbySessions());
    }

    private void instantiateSingletons() {
        PluginContext.get().towerFactory();
        PluginContext.get().mobRegistry();
        PluginContext.get().wire();
        highlightService = new HighlightService(PluginContext.get().sessionService());
        highlightService.start();
        GameManager gameManager = PluginContext.get().gameManager();
        ArenaEditor.generateInstructionsBook();

        // Bukkit only creates the world named by server.properties' level-name.
        // Every other arena's world has to be brought up explicitly, otherwise its
        // trackSpawn Locations are built on a null world and the arena is dead.
        List<String> loaded = ArenaWorlds.loadForArenas(plugin, gameManager.getAllArenas());
        plugin.getLogger().info("Arena worlds loaded: " + loaded);

        // Worlds exist now; pin their play-area chunks so entities survive when
        // no player is standing in the arena.
        ArenaChunkKeeper.keepArenasLoaded(plugin, gameManager.getAllArenas());
        // Remove battle entities left behind by an interrupted cleanup from an
        // older session before any player can start a new match in that world.
        ArenaBattlefieldCleaner.cleanupAllArenas(plugin, gameManager);

        // Sign parsing needs arena worlds: run it only now, never in the
        // constructor and never before worlds are loaded.
        PluginContext.get().signManager().start();

        // Right-click a monster to auto-summon it once per interval.
        PluginContext.get().autoSummonManager().start(plugin);

        // Player skills: selection menu, cooldowns, skill items and the
        // Fireball/Cosmic Anomaly tick task (also registers its listeners).
        PluginContext.get().skillManager().start(plugin);

        // Optional replica-only map events (settings.yml -> map_events).
        PluginContext.get().mapEventManager().start(plugin);

        // Rank-colored Tab names / sidebar name tags (reads Core's mirrored rank teams).
        PluginContext.get().rankTabNameService().start(plugin);
    }

    private void registerEvents() {
        plugin.getServer().getPluginManager().registerEvents(new PlaceTowerListener(), plugin);
        plugin.getServer().getPluginManager().registerEvents(new SummonMobListener(), plugin);
        plugin.getServer().getPluginManager().registerEvents(AntiFire.getListener(), plugin);
        plugin.getServer().getPluginManager().registerEvents(new PlayerDeathListener(), plugin);
        plugin.getServer().getPluginManager().registerEvents(new MenuListener(), plugin);
        plugin.getServer().getPluginManager().registerEvents(new UpgradeTowerListener(), plugin);
        plugin.getServer().getPluginManager().registerEvents(new TwItemUseGuardListener(), plugin);
        plugin.getServer().getPluginManager().registerEvents(new DropItemListener(), plugin);
        plugin.getServer().getPluginManager().registerEvents(new HungerListener(), plugin);
        plugin.getServer().getPluginManager().registerEvents(new DebugStickListener(), plugin);
        plugin.getServer().getPluginManager().registerEvents(new EditorClickListener(), plugin);
        plugin.getServer().getPluginManager().registerEvents(
                new LobbyItemClickListener(PluginContext.get().gameManager(), PluginContext.get().skillManager()), plugin);
        plugin.getServer().getPluginManager().registerEvents(new PreparationListener(), plugin);
        plugin.getServer().getPluginManager().registerEvents(new MatchmakingProtectionListener(), plugin);
        plugin.getServer().getPluginManager().registerEvents(new PickupListener(), plugin);
        plugin.getServer().getPluginManager().registerEvents(PluginContext.get().signManager(), plugin);
        plugin.getServer().getPluginManager().registerEvents(PluginContext.get().projectileDespawnListener(), plugin);
        plugin.getServer().getPluginManager().registerEvents(EndermanTeleportListener.getListener(), plugin);
    }

    private void registerCommands() {
        plugin.getCommand("towerwars").setExecutor(new MainCommand(
                PluginContext.get().gameManager(),
                PluginContext.get().skillManager(),
                PluginContext.get().mapEventManager(),
                PluginContext.get().matchService()));
    }

    private void initialiseConfigs() {
        plugin.saveDefaultConfig();
        Settings.load(plugin);
        CustomConfig.init(plugin);
        CustomConfig.setup("mobConfig");
        CustomConfig.setup("towerConfig");
        CustomConfig.setup("effects");
        CustomConfig.setup("skills");
        CustomConfig.setup("config");
        CustomConfig.setup("managedSigns");
        CustomConfig.setup("sounds");
        GameSounds.reload();
        Lang.configure(Settings.getString("language.default"), Settings.getBoolean("language.auto_detect"));
        Lang.load(plugin);
    }

    private JavaPlugin getPluginLocal() {
        return plugin;
    }

    public void cleanup() {
        safe("rank tab names", () -> PluginContext.get().rankTabNameService().stop());
        safe("highlight", () -> {
            if (highlightService != null) highlightService.stop();
        });
        safe("games", () -> PluginContext.get().gameManager().cancelAllGames());
        safe("map events", () -> PluginContext.get().mapEventManager().stop());
        // Save skill selections and stop the portal/lore task after all games
        // have been torn down (cancelAllGames triggers gameEnd -> onGameEnd).
        safe("skills", () -> PluginContext.get().skillManager().stop());
        safe("auto summon", () -> PluginContext.get().autoSummonManager().stopAll());
        safe("signs", () -> PluginContext.get().signManager().saveManagedSigns());
        safe("editors", ArenaEditor::closeAllEditors);
        try {
            PlayerStats.closeServer();
        } finally {
            // Every other step above is independently guarded; the database
            // close is the one step that must always be attempted last.
            PluginContext context = PluginContext.currentOrNull();
            if (context != null) context.close();
            CustomConfig.clear();
            towerWars = null;
        }
    }

    /** Runs one shutdown step; a failure never prevents the remaining steps. */
    private void safe(String name, Runnable action) {
        try {
            action.run();
        } catch (RuntimeException ex) {
            plugin.getLogger().severe("Cleanup step '" + name + "' failed: " + ex);
            ex.printStackTrace();
        }
    }
}
