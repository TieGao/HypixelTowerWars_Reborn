package io.github.pako25.towerWars;

import io.github.pako25.towerWars.Arena.AntiFire;
import io.github.pako25.towerWars.Arena.ArenaChunkKeeper;
import io.github.pako25.towerWars.Arena.ArenaWorlds;
import io.github.pako25.towerWars.Audio.GameSounds;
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
import io.github.pako25.towerWars.Skill.SkillManager;
import io.github.pako25.towerWars.Tower.ProjectileDespawnListener;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.List;

public class TowerWars {
    private static TowerWars towerWars;
    private final JavaPlugin plugin;

    private HighlightBlock highlightBlock;
    private EditorBlockHighlight editorBlockHighlight;

    public static TowerWars initialiseInstance(JavaPlugin plugin) {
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
        registerCommands();
        initialiseConfigs();
        registerEvents();
        instantiateSingletons();
        try {
            PlayerStats.initialiseDatabseConnection();
        } catch (Exception e) {
            plugin.getLogger().severe("Can not initialise database connection! Stats won't be tracked.");
            PlayerStats.trackingEnabled = false;
        }
    }

    private void instantiateSingletons() {
        highlightBlock = HighlightBlock.HighlightBlockFactory();
        editorBlockHighlight = EditorBlockHighlight.EditorBlockHighlightFactory();
        GameManager.getInstance();
        ArenaEditor.generateInstructionsBook();

        // Bukkit only creates the world named by server.properties' level-name.
        // Every other arena's world has to be brought up explicitly, otherwise its
        // trackSpawn Locations are built on a null world and the arena is dead.
        List<String> loaded = ArenaWorlds.loadForArenas(plugin, GameManager.getInstance().getAllArenas());
        plugin.getLogger().info("Arena worlds loaded: " + loaded);

        // Worlds exist now; pin their play-area chunks so entities survive when
        // no player is standing in the arena.
        ArenaChunkKeeper.keepArenasLoaded(plugin, GameManager.getInstance().getAllArenas());
        // Remove battle entities left behind by an interrupted cleanup from an
        // older session before any player can start a new match in that world.
        ArenaBattlefieldCleaner.cleanupAllArenas(plugin);

        // Right-click a monster to auto-summon it once per interval.
        AutoSummonManager.getInstance().start(plugin);

        // Player skills: selection menu, cooldowns, skill items and the
        // Fireball/Cosmic Anomaly tick task (also registers its listeners).
        SkillManager.getInstance().start(plugin);

        // Optional replica-only map events (settings.yml -> map_events).
        io.github.pako25.towerWars.GameManagment.MapEventManager.getInstance().start(plugin);
    }

    private void registerEvents() {
        plugin.getServer().getPluginManager().registerEvents(new PlaceTowerListener(), plugin);
        plugin.getServer().getPluginManager().registerEvents(new SummonMobListener(), plugin);
        plugin.getServer().getPluginManager().registerEvents(AntiFire.getListener(), plugin);
        plugin.getServer().getPluginManager().registerEvents(new PlayerJoinLeaveListener(), plugin);
        plugin.getServer().getPluginManager().registerEvents(new PlayerDeathListener(), plugin);
        plugin.getServer().getPluginManager().registerEvents(new InventoryClickListener(), plugin);
        plugin.getServer().getPluginManager().registerEvents(new UpgradeTowerListener(), plugin);
        plugin.getServer().getPluginManager().registerEvents(new DropItemListener(), plugin);
        plugin.getServer().getPluginManager().registerEvents(new HungerListener(), plugin);
        plugin.getServer().getPluginManager().registerEvents(new DebugStickListener(), plugin);
        plugin.getServer().getPluginManager().registerEvents(new EditorClickListener(), plugin);
        plugin.getServer().getPluginManager().registerEvents(new LobbyItemClickListener(), plugin);
        plugin.getServer().getPluginManager().registerEvents(new PreparationListener(), plugin);
        plugin.getServer().getPluginManager().registerEvents(new PickupListener(), plugin);
        plugin.getServer().getPluginManager().registerEvents(SignManager.getInstance(), plugin);
        plugin.getServer().getPluginManager().registerEvents(ProjectileDespawnListener.getInstance(), plugin);
        plugin.getServer().getPluginManager().registerEvents(EndermanTeleportListener.getListener(), plugin);
        // Free team formation: party invites and disconnect cleanup (a Listener).
        plugin.getServer().getPluginManager().registerEvents(io.github.pako25.towerWars.team.PartyManager.getInstance(), plugin);
    }

    private void registerCommands() {
        plugin.getCommand("towerwars").setExecutor(new MainCommand());
    }

    private void initialiseConfigs() {
        plugin.saveDefaultConfig();
        Settings.load(plugin);
        CustomConfig.setup("mobConfig");
        CustomConfig.setup("towerConfig");
        CustomConfig.setup("effects");
        CustomConfig.setup("skills");
        CustomConfig.setup("config");
        CustomConfig.setup("managedSigns");
        CustomConfig.setup("sounds");
        GameSounds.reload();
        Lang.load(plugin);
    }

    private JavaPlugin getPluginLocal() {
        return plugin;
    }

    public void cleanup() {
        if (highlightBlock != null) {
            highlightBlock.stop();
        }
        if (editorBlockHighlight != null) {
            editorBlockHighlight.stop();
        }
        GameManager.getInstance().cancelAllGames();
        io.github.pako25.towerWars.GameManagment.MapEventManager.getInstance().stop();
        // Save skill selections and stop the portal/lore task after all games
        // have been torn down (cancelAllGames triggers gameEnd -> onGameEnd).
        SkillManager.getInstance().stop();
        AutoSummonManager.getInstance().stopAll();
        SignManager.getInstance().saveManagedSigns();
        ArenaEditor.closeAllEditors();
        PlayerStats.closeServer();
    }
}
