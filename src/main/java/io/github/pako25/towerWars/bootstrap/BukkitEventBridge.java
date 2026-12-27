package io.github.pako25.towerWars.bootstrap;

import io.github.pako25.towerWars.application.event.GameEvents;
import org.bukkit.Bukkit;
import org.bukkit.event.Event;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Objects;

/**
 * Bukkit adapter for {@link GameEvents}: forwards custom TowerWars events to
 * {@code PluginManager#callEvent(Event)} on the server's primary thread.
 *
 * <p>Every custom event is synchronous. Firing one from another thread would
 * either throw inside Bukkit or make the cancellation decision race with the
 * state change, so the bridge fails fast with a clear message instead of
 * silently dropping or deferring the event.</p>
 */
public final class BukkitEventBridge implements GameEvents.Sink {

    private final JavaPlugin plugin;

    public BukkitEventBridge(JavaPlugin plugin) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
    }

    @Override
    public void call(Event event) {
        if (event == null) return;
        if (!Bukkit.isPrimaryThread()) {
            throw new IllegalStateException("TowerWars events must be fired from the primary thread: "
                    + event.getClass().getSimpleName());
        }
        plugin.getServer().getPluginManager().callEvent(event);
    }
}
