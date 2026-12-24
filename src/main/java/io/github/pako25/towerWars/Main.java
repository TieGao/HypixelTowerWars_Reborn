package io.github.pako25.towerWars;

import org.bukkit.plugin.java.JavaPlugin;

public final class Main extends JavaPlugin {

    private TowerWars towerWars;

    @Override
    public void onEnable() {
        towerWars = TowerWars.initialiseInstance(this);
        towerWars.initialise();
    }

    @Override
    public void onDisable() {
        try {
            if (towerWars != null) towerWars.cleanup();
        } catch (RuntimeException ex) {
            getLogger().severe("Unhandled error during plugin shutdown: " + ex);
            ex.printStackTrace();
        } finally {
            towerWars = null;
        }
    }
}
