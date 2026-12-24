package io.github.pako25.towerWars.application.skill;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.io.File;
import java.io.IOException;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Owns player skill selections and their persistence in {@code skills-data.yml}.
 *
 * <p>Writes are debounced (coalescing rapid selections) and performed on an
 * async scheduler thread from an immutable snapshot; {@link #stop()} flushes
 * the last pending write synchronously so plugin disable never loses data.</p>
 */
public final class SkillSelectionStore {

    private static final String DATA_FILE_NAME = "skills-data.yml";
    private static final long DEBOUNCE_TICKS = 20L;

    private final Map<UUID, String> selections = new LinkedHashMap<>();
    private JavaPlugin plugin;
    private File dataFile;
    private BukkitTask debounceTask;
    private long generation;
    private boolean started;

    public synchronized void start(JavaPlugin plugin) {
        if (plugin == null) return;
        this.plugin = plugin;
        this.dataFile = new File(plugin.getDataFolder(), DATA_FILE_NAME);
        cancelDebounce();
        generation++;
        started = true;
        load();
    }

    public synchronized void stop() {
        cancelDebounce();
        generation++;
        started = false;
        flush();
    }

    public synchronized String get(UUID uuid) {
        return uuid == null ? null : selections.get(uuid);
    }

    /** Stores a selection id and schedules a debounced async save. */
    public synchronized void put(UUID uuid, String skillId) {
        if (uuid == null || skillId == null) return;
        selections.put(uuid, skillId);
        scheduleSave();
    }

    public synchronized void clear() {
        selections.clear();
    }

    public synchronized Map<UUID, String> snapshot() {
        return Collections.unmodifiableMap(new LinkedHashMap<>(selections));
    }

    /** Flushes pending selections synchronously on the calling thread. */
    public synchronized void flush() {
        if (plugin == null) return;
        generation++;
        writeSnapshot(snapshot());
    }

    private void load() {
        selections.clear();
        if (dataFile == null || !dataFile.exists()) return;
        try {
            YamlConfiguration yml = YamlConfiguration.loadConfiguration(dataFile);
            ConfigurationSection players = yml.getConfigurationSection("players");
            if (players == null) return;
            for (String rawUuid : players.getKeys(false)) {
                String value = players.getString(rawUuid);
                if (value == null || value.isBlank() || value.length() > 64) continue;
                // Accept both legacy SkillType ids and arbitrary registered skill ids.
                try {
                    selections.put(UUID.fromString(rawUuid), value);
                } catch (IllegalArgumentException ignored) {
                    // Ignore a malformed UUID rather than failing startup.
                }
            }
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("Could not read " + DATA_FILE_NAME + ": " + ex.getMessage());
        }
    }

    private void scheduleSave() {
        if (!started || plugin == null) return;
        if (debounceTask != null) {
            debounceTask.cancel();
            debounceTask = null;
        }
        long expectedGeneration = generation;
        debounceTask = plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            synchronized (this) {
                debounceTask = null;
                if (!started || generation != expectedGeneration) return;
            }
            Map<UUID, String> copy = snapshot();
            plugin.getServer().getScheduler().runTaskAsynchronously(plugin, () -> {
                synchronized (this) {
                    if (!started || generation != expectedGeneration) return;
                }
                writeSnapshot(copy);
            });
        }, DEBOUNCE_TICKS);
    }

    private void cancelDebounce() {
        if (debounceTask != null) {
            debounceTask.cancel();
            debounceTask = null;
        }
    }

    private void writeSnapshot(Map<UUID, String> copy) {
        if (plugin == null) return;
        try {
            if (dataFile == null) dataFile = new File(plugin.getDataFolder(), DATA_FILE_NAME);
            File parent = dataFile.getParentFile();
            if (parent != null && !parent.exists() && !parent.mkdirs()) {
                plugin.getLogger().warning("Could not create the plugin data folder for " + DATA_FILE_NAME);
                return;
            }
            YamlConfiguration yml = new YamlConfiguration();
            for (Map.Entry<UUID, String> entry : copy.entrySet()) {
                yml.set("players." + entry.getKey(), entry.getValue());
            }
            yml.save(dataFile);
        } catch (IOException ex) {
            plugin.getLogger().warning("Could not save " + DATA_FILE_NAME + ": " + ex.getMessage());
        }
    }
}
