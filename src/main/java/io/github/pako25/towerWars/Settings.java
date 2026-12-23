package io.github.pako25.towerWars;

import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Central, documented, user-editable settings store.
 *
 * Backed by {@code settings.yml}, which is copied verbatim (comments and all)
 * from the jar on first run. Writes from {@code /towerwars config set ...} patch
 * the single affected line instead of re-serialising the whole YAML, so a
 * server owner's comments and formatting survive edits.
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
        return config.getInt(key);
    }

    public static long getLong(String key) {
        return config.getLong(key);
    }

    public static double getDouble(String key) {
        return config.getDouble(key);
    }

    public static boolean getBoolean(String key) {
        return config.getBoolean(key);
    }

    public static String getString(String key) {
        return config.getString(key, "");
    }

    public static Object raw(String key) {
        return config.get(key);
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
     *         {@code unknown-key}, {@code bad-type}, {@code save-failed}
     */
    public static synchronized String set(String key, String valueText) {
        if (!keys().contains(key)) return "unknown-key";
        Object current = config.get(key);
        Object parsed;
        try {
            parsed = parseLike(current, valueText);
        } catch (IllegalArgumentException e) {
            return "bad-type";
        }
        try {
            writeRawValue(key, formatForFile(current, parsed));
        } catch (IOException e) {
            plugin.getLogger().warning("Could not save settings key '" + key + "': " + e.getMessage());
            return "save-failed";
        }
        reload();
        return null;
    }

    private static Object parseLike(Object current, String value) {
        String v = value == null ? "" : value.trim();
        if (current instanceof Boolean) {
            if (!v.equalsIgnoreCase("true") && !v.equalsIgnoreCase("false")) {
                throw new IllegalArgumentException("boolean");
            }
            return Boolean.valueOf(v);
        }
        if (current instanceof Integer) return Integer.valueOf(v);
        if (current instanceof Long) return Long.valueOf(v);
        if (current instanceof Double || current instanceof Float) return Double.valueOf(v);
        return value;
    }

    private static String formatForFile(Object current, Object parsed) {
        if (parsed instanceof String s) {
            // Plain scalar is fine for language codes; quote if it contains spaces.
            return s.contains(" ") || s.contains(":") ? "\"" + s.replace("\"", "\\\"") + "\"" : s;
        }
        return String.valueOf(parsed);
    }

    /**
     * Rewrites the single YAML line for {@code key}, keeping every comment and
     * the rest of the file byte-for-byte intact. Handles nested paths such as
     * {@code game.income_period_seconds}.
     */
    private static void writeRawValue(String key, String valueText) throws IOException {
        List<String> lines = Files.readAllLines(file.toPath(), StandardCharsets.UTF_8);
        List<int[]> stack = new ArrayList<>(); // {indent, indexIntoPath}
        List<String> path = new ArrayList<>();
        boolean found = false;
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);
            String stripped = line.strip();
            if (stripped.isEmpty() || stripped.startsWith("#")) continue;
            int indent = line.length() - line.stripLeading().length();
            while (!stack.isEmpty() && stack.get(stack.size() - 1)[0] >= indent) {
                stack.remove(stack.size() - 1);
                path.remove(path.size() - 1);
            }
            int colon = stripped.indexOf(':');
            if (colon <= 0) continue;
            String name = stripped.substring(0, colon).trim();
            String currentPath = String.join(".", append(path, name));
            if (currentPath.equals(key)) {
                lines.set(i, " ".repeat(indent) + name + ": " + valueText);
                found = true;
                break;
            }
            if (key.startsWith(currentPath + ".")) {
                stack.add(new int[]{indent, path.size()});
                path.add(name);
            }
        }
        if (!found) {
            lines.add(key + ": " + valueText);
        }
        Files.write(file.toPath(), lines, StandardCharsets.UTF_8);
    }

    private static List<String> append(List<String> path, String name) {
        List<String> out = new ArrayList<>(path.size() + 1);
        out.addAll(path);
        out.add(name);
        return out;
    }
}
