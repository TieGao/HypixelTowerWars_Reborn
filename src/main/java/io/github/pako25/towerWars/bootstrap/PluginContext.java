package io.github.pako25.towerWars.bootstrap;

import io.github.pako25.towerWars.GameManagment.AutoSummonManager;
import io.github.pako25.towerWars.GameManagment.GameManager;
import io.github.pako25.towerWars.GameManagment.MapEventManager;
import io.github.pako25.towerWars.GameManagment.SignManager;
import io.github.pako25.towerWars.Skill.SkillManager;
import io.github.pako25.towerWars.Tower.ProjectileDespawnListener;
import io.github.pako25.towerWars.application.party.PartyManager;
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
    private GameManager gameManager;
    private SkillManager skillManager;
    private AutoSummonManager autoSummonManager;
    private MapEventManager mapEventManager;
    private SignManager signManager;
    private PartyManager partyManager;
    private ProjectileDespawnListener projectileDespawnListener;

    private PluginContext(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    /** Creates the context for this plugin enable. */
    public static synchronized PluginContext initialise(JavaPlugin plugin) {
        if (current == null) {
            current = new PluginContext(plugin);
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

    public GameManager gameManager() {
        if (gameManager == null) gameManager = GameManager.getInstance();
        return gameManager;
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
        if (signManager == null) signManager = new SignManager(gameManager());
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
    }

    @Override
    public void close() {
        // Clear every static singleton field and this context. The actual
        // shutdown work (stopping tasks, closing DB) is done by TowerWars
        // before close() is invoked.
        gameManager = null;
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
