package io.github.pako25.towerWars.config;

import io.github.pako25.towerWars.infrastructure.config.ConfigArchive;
import io.github.pako25.towerWars.infrastructure.config.ConfigMigrationChain;
import io.github.pako25.towerWars.infrastructure.config.ConfigReloadReport;
import io.github.pako25.towerWars.infrastructure.config.ConfigSchemas;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Instance-owned family of auxiliary YAML files (mobConfig, towerConfig,
 * arena files, managedSigns, sounds, ...).
 *
 * <p>First startup releases the bundled resource verbatim (comments intact)
 * and does <b>not</b> re-serialise existing files. Reloads can be grouped into
 * independent {@link ConfigArchive} loads so one broken family never stops the
 * others and each reports its own success/failure and effect policy.</p>
 */
public class CustomConfig {
    private final File file;
    private FileConfiguration customFile;
    private static final Map<String, CustomConfig> customConfigMap = new LinkedHashMap<>();
    private static JavaPlugin pluginInstance;
    private final JavaPlugin plugin;
    private final String configFilePath;

    private CustomConfig(String configFileName) {
        this.plugin = pluginInstance;
        if (plugin == null) throw new IllegalStateException("CustomConfig.init(plugin) was not called");
        this.configFilePath = configFileName + ".yml";
        file = new File(plugin.getDataFolder(), configFilePath);

        if (!file.exists()) {
            InputStream resourceStream = plugin.getResource(configFilePath);
            if (resourceStream != null) {
                plugin.saveResource(configFilePath, false);
            } else {
                try {
                    file.createNewFile();
                } catch (IOException e) {
                    plugin.getLogger().severe("Couldn't create an empty config file. " + e.getMessage());
                }
            }
        }

        reload();
    }

    /** Composition-root hook: removes the CustomConfig -> TowerWars static lookup. */
    public static void init(JavaPlugin plugin) {
        pluginInstance = plugin;
    }

    public static JavaPlugin getPlugin() {
        return pluginInstance;
    }

    public static FileConfiguration getFileConfiguration(String configFileName) {
        CustomConfig config = customConfigMap.get(configFileName);
        return config == null ? null : config.getCustomFile();
    }

    public static CustomConfig getCustomConfig(String configFileName) {
        return customConfigMap.get(configFileName);
    }

    public static void setup(String configFileName) {
        CustomConfig existing = customConfigMap.get(configFileName);
        if (existing != null) {
            existing.plugin.getLogger().info("Reloading configuration: " + configFileName + ".yml");
            existing.reload();
        } else {
            customConfigMap.put(configFileName, new CustomConfig(configFileName));
        }
    }

    public FileConfiguration getCustomFile() {
        return customFile;
    }

    public File getFile() {
        return file;
    }

    public void save() {
        try {
            customFile.save(file);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
        reload();
    }

    public void reload() {
        customFile = YamlConfiguration.loadConfiguration(file);

        try (InputStream defaultStream = plugin.getResource(configFilePath)) {
            if (defaultStream != null) {
                YamlConfiguration defaultConfig = YamlConfiguration.loadConfiguration(
                        new InputStreamReader(defaultStream, StandardCharsets.UTF_8));
                customFile.setDefaults(defaultConfig);
                customFile.options().copyDefaults(true);
            }
        } catch (IOException e) {
            plugin.getLogger().warning("Couldn't load defaults for " + configFilePath + ": " + e.getMessage());
        }
    }

    /**
     * Reloads every registered family (including {@code settings.yml}) through
     * independent {@link ConfigArchive} instances, preserving comments and
     * reporting per-file success/failure.
     */
    public static synchronized ConfigReloadReport reloadGrouped() {
        List<ConfigArchive> archives = new ArrayList<>();
        Map<String, File> paths = new LinkedHashMap<>();
        if (Settings.archive() != null && Settings.path() != null) {
            archives.add(Settings.archive());
            paths.put("settings.yml", Settings.path().toFile());
        }
        for (Map.Entry<String, CustomConfig> entry : customConfigMap.entrySet()) {
            String name = entry.getKey() + ".yml";
            String bundled = readResource(name);
            if (bundled == null) continue;
            ConfigArchive archive = new ConfigArchive(name,
                    ConfigSchemas.fromBundledYaml(name, ConfigSchemas.SUPPORTED_VERSION, bundled),
                    ConfigMigrationChain.EMPTY,
                    () -> pluginInstance == null ? null : pluginInstance.getResource(name));
            archives.add(archive);
            paths.put(name, entry.getValue().getFile());
        }
        ConfigReloadReport report = ConfigArchive.reloadGrouped(archives,
                name -> paths.get(name).toPath());
        for (String name : paths.keySet()) {
            CustomConfig config = customConfigMap.get(name.substring(0, name.length() - 4));
            if (config != null) config.reload();
        }
        return report;
    }

    /** Clears all registered families on plugin disable. */
    public static synchronized void clear() {
        customConfigMap.clear();
        pluginInstance = null;
    }

    private static String readResource(String name) {
        if (pluginInstance == null) return null;
        try (InputStream in = pluginInstance.getResource(name)) {
            if (in == null) return null;
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            return null;
        }
    }
}
