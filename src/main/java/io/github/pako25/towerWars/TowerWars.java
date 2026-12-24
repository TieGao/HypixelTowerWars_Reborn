package io.github.pako25.towerWars;

import io.github.pako25.towerWars.Arena.AntiFire;
import io.github.pako25.towerWars.Arena.ArenaChunkKeeper;
import io.github.pako25.towerWars.Arena.ArenaWorlds;
import io.github.pako25.towerWars.Audio.GameSounds;
import io.github.pako25.towerWars.bootstrap.PluginContext;
import io.github.pako25.towerWars.config.CustomConfig;
import io.github.pako25.towerWars.config.Settings;
import io.github.pako25.towerWars.Editor.ArenaEditor;
import io.github.pako25.towerWars.Editor.EditorBlockHighlight;
import io.github.pako25.towerWars.Editor.EditorClickListener;
import io.github.pako25.towerWars.GameManagment.ArenaBattlefieldCleaner;
import io.github.pako25.towerWars.GameManagment.AutoSummonManager;
import io.github.pako25.towerWars.GameManagment.GameManager;
import io.github.pako25.towerWars.GameManagment.PlayerStats;
import io.github.pako25.towerWars.GameManagment.PreparationListener;
import io.github.pako25.towerWars.GameManagment.SignManager;
import io.github.pako25.towerWars.lang.Lang;
import io.github.pako25.towerWars.Player.Commands.MainCommand;
import io.github.pako25.towerWars.Player.HighlightBlock;
import io.github.pako25.towerWars.Player.Listeners.*;
import io.github.pako25.towerWars.Player.TWPlayer;
import io.github.pako25.towerWars.Skill.SkillManager;
import io.github.pako25.towerWars.presentation.menu.MenuListener;
import io.github.pako25.towerWars.Tower.ProjectileDespawnListener;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.List;

public class TowerWars {
    private static TowerWars towerWars;
    private final JavaPlugin plugin;

    private HighlightBlock highlightBlock;
    private EditorBlockHighlight editorBlockHighlight;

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
        registerCommands();
        // Register listeners last: every manager/world they touch must already
        // be fully initialised (SignManager used to run during registerEvents
        // before arena worlds existed).
        registerEvents();
        try {
            PlayerStats.initialiseDatabseConnection();
        } catch (Exception e) {
            plugin.getLogger().severe("Can not initialise database connection! Stats won't be tracked.");
            PlayerStats.trackingEnabled = false;
        }
    }

    private void instantiateSingletons() {
        PluginContext.get().towerFactory();
        PluginContext.get().wire();
        highlightBlock = HighlightBlock.HighlightBlockFactory();
        editorBlockHighlight = EditorBlockHighlight.EditorBlockHighlightFactory();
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
    }

    private void registerEvents() {
        plugin.getServer().getPluginManager().registerEvents(new PlaceTowerListener(), plugin);
        plugin.getServer().getPluginManager().registerEvents(new SummonMobListener(), plugin);
        plugin.getServer().getPluginManager().registerEvents(AntiFire.getListener(), plugin);
        plugin.getServer().getPluginManager().registerEvents(
                new PlayerConnectionListener(PluginContext.get().gameManager(), PluginContext.get().skillManager(),
                        PluginContext.get().autoSummonManager(), PluginContext.get().reconnectGraceService(),
                        PluginContext.get().partyManager(), PluginContext.get().sessionService()), plugin);
        plugin.getServer().getPluginManager().registerEvents(new PlayerDeathListener(), plugin);
        plugin.getServer().getPluginManager().registerEvents(new MenuListener(), plugin);
        plugin.getServer().getPluginManager().registerEvents(new UpgradeTowerListener(), plugin);
        plugin.getServer().getPluginManager().registerEvents(new DropItemListener(), plugin);
        plugin.getServer().getPluginManager().registerEvents(new HungerListener(), plugin);
        plugin.getServer().getPluginManager().registerEvents(new DebugStickListener(), plugin);
        plugin.getServer().getPluginManager().registerEvents(new EditorClickListener(), plugin);
        plugin.getServer().getPluginManager().registerEvents(
                new LobbyItemClickListener(PluginContext.get().gameManager(), PluginContext.get().skillManager()), plugin);
        plugin.getServer().getPluginManager().registerEvents(new PreparationListener(), plugin);
        plugin.getServer().getPluginManager().registerEvents(new PickupListener(), plugin);
        plugin.getServer().getPluginManager().registerEvents(PluginContext.get().signManager(), plugin);
        plugin.getServer().getPluginManager().registerEvents(PluginContext.get().projectileDespawnListener(), plugin);
        plugin.getServer().getPluginManager().registerEvents(EndermanTeleportListener.getListener(), plugin);
    }

    private void registerCommands() {
        plugin.getCommand("towerwars").setExecutor(new MainCommand(
                PluginContext.get().gameManager(),
                PluginContext.get().skillManager(),
                PluginContext.get().partyManager(),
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
        safe("highlight", () -> {
            if (highlightBlock != null) highlightBlock.stop();
        });
        safe("editor highlight", () -> {
            if (editorBlockHighlight != null) editorBlockHighlight.stop();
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
            TWPlayer.clearPendingSnapshots();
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
