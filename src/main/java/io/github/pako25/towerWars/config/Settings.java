package io.github.pako25.towerWars.config;

import io.github.pako25.towerWars.util.SettingGuards;
import io.github.pako25.towerWars.util.SettingValues;
import io.github.pako25.towerWars.util.SettingsYamlEditor;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.logging.Level;

/**
 * Central, documented, user-editable settings store.
 *
 * Backed by {@code settings.yml}, which is copied verbatim (comments and all)
 * from the jar on first run. Writes from {@code /towerwars config set ...} patch
 * the single affected line instead of re-serialising the whole YAML, so a
 * server owner's comments and formatting survive edits.
 *
 * <p>Every getter passes the jar default explicitly. Bukkit's no-default
 * getters return {@code 0}/{@code false} when a key exists with the wrong type;
 * passing the jar default makes a mis-typed value fall back to the shipped
 * default instead of silently becoming zero.</p>
 */
public final class Settings {

    private static final String FILE_NAME = "settings.yml";
    private static JavaPlugin plugin;
    private static File file;
    private static FileConfiguration config;
    private static FileConfiguration defaults;

    private Settings() {
    }

    public static synchronized void load(JavaPlugin p) {
        plugin = p;
        file = new File(plugin.getDataFolder(), FILE_NAME);
        if (!file.exists()) {
            plugin.saveResource(FILE_NAME, false);
        }
        defaults = readBundledDefaults();
        config = YamlConfiguration.loadConfiguration(file);
        if (defaults != null) {
            config.setDefaults(defaults);
            config.options().copyDefaults(true);
        }
    }

    private static FileConfiguration readBundledDefaults() {
        try (InputStream in = plugin.getResource(FILE_NAME)) {
            if (in == null) return null;
            return YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8));
        } catch (IOException e) {
            plugin.getLogger().log(Level.WARNING, "Could not read bundled " + FILE_NAME, e);
            return null;
        }
    }

    public static synchronized void reload() {
        if (file == null) return;
        config = YamlConfiguration.loadConfiguration(file);
        if (defaults == null) defaults = readBundledDefaults();
        if (defaults != null) {
            config.setDefaults(defaults);
            config.options().copyDefaults(true);
        }
    }

    public static int getInt(String key) {
        return config.getInt(key, defaultInt(key));
    }

    public static long getLong(String key) {
        return config.getLong(key, defaultLong(key));
    }

    public static double getDouble(String key) {
        return config.getDouble(key, defaultDouble(key));
    }

    public static boolean getBoolean(String key) {
        return config.getBoolean(key, defaultBoolean(key));
    }

    public static String getString(String key) {
        return config.getString(key, "");
    }

    public static Object raw(String key) {
        return config.get(key);
    }

    private static int defaultInt(String key) {
        return defaults == null ? 0 : defaults.getInt(key, 0);
    }

    private static long defaultLong(String key) {
        return defaults == null ? 0L : defaults.getLong(key, 0L);
    }

    private static double defaultDouble(String key) {
        return defaults == null ? 0.0D : defaults.getDouble(key, 0.0D);
    }

    private static boolean defaultBoolean(String key) {
        return defaults != null && defaults.getBoolean(key, false);
    }

    /** All known leaf keys, in file/default order (nested sections are flattened). */
    public static Set<String> keys() {
        Set<String> out = new LinkedHashSet<>();
        if (defaults != null) {
            for (String key : defaults.getKeys(true)) {
                if (!defaults.isConfigurationSection(key)) out.add(key);
            }
        }
        for (String key : config.getKeys(true)) {
            if (!config.isConfigurationSection(key)) out.add(key);
        }
        return out;
    }

    /**
     * Persists one key while preserving comments.
     *
     * @return null on success, otherwise a short machine-readable error code:
     *         {@code unknown-key}, {@code bad-type}, {@code out-of-range},
     *         {@code save-failed}
     */
    public static synchronized String set(String key, String valueText) {
        if (config == null || !keys().contains(key)) return "unknown-key";
        Object current = config.get(key);
        // Parse according to the declared (jar default) type, not a possibly
        // corrupted on-disk value: a hand-edited "game.lives: abc" must still
        // accept "40" as an integer instead of writing it back as a string.
        Object typeSource = defaults != null ? defaults.get(key) : null;
        if (typeSource == null) typeSource = current;
        Object parsed;
        try {
            parsed = SettingValues.parse(typeSource, valueText);
        } catch (IllegalArgumentException e) {
            return SettingValues.OUT_OF_RANGE.equals(e.getMessage()) ? SettingValues.OUT_OF_RANGE : "bad-type";
        }
        if (SettingGuards.violation(key, parsed) != null) {
            return SettingValues.OUT_OF_RANGE;
        }
        try {
            writeRawValue(key, SettingValues.format(parsed));
        } catch (IOException e) {
            if (plugin != null) {
                plugin.getLogger().log(Level.WARNING, "Could not save settings key '" + key + "'", e);
            }
            return "save-failed";
        }
        reload();
        return null;
    }

    /**
     * Rewrites the single YAML line for {@code key}, keeping every comment and
     * the rest of the file intact. The complete patched document is parsed
     * before anything is written; only then is it written to a temporary file
     * in the same directory and moved over {@code settings.yml} atomically.
     */
    private static void writeRawValue(String key, String valueText) throws IOException {
        Path path = file.toPath();
        List<String> lines = Files.readAllLines(path, StandardCharsets.UTF_8);
        List<String> patched = SettingsYamlEditor.upsertScalar(lines, key, valueText);
        String text = String.join("\n", patched) + "\n";
        preflight(text, key);

        Path directory = path.toAbsolutePath().getParent();
        Path temporary = Files.createTempFile(directory, ".settings-", ".yml.tmp");
        try {
            Files.writeString(temporary, text, StandardCharsets.UTF_8);
            try {
                Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING,
                        StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    /** Parses the whole patched document and verifies the key survived. */
    private static void preflight(String text, String key) throws IOException {
        YamlConfiguration parsed = new YamlConfiguration();
        try {
            parsed.loadFromString(text);
        } catch (InvalidConfigurationException e) {
            throw new IOException("YAML preflight failed, refusing to write settings.yml", e);
        }
        if (!parsed.contains(key)) {
            throw new IOException("YAML preflight lost key '" + key + "', refusing to write settings.yml");
        }
    }
}
