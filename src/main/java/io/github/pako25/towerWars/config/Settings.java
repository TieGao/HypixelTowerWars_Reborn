package io.github.pako25.towerWars.config;

import io.github.pako25.towerWars.infrastructure.config.ConfigArchive;
import io.github.pako25.towerWars.infrastructure.config.ConfigLoadReport;
import io.github.pako25.towerWars.infrastructure.config.ConfigMigrationChain;
import io.github.pako25.towerWars.infrastructure.config.ConfigSchema;
import io.github.pako25.towerWars.infrastructure.config.ConfigSchemas;
import io.github.pako25.towerWars.infrastructure.config.ConfigSnapshot;
import io.github.pako25.towerWars.util.SettingGuards;
import io.github.pako25.towerWars.util.SettingValues;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.Set;
import java.util.logging.Level;

/**
 * Central, documented, user-editable settings store.
 *
 * <p>Delegates to {@link ConfigArchive}: parse → version check → sequential
 * migrations → merge defaults → schema validation → timestamped backup →
 * atomic line-preserving write-back → publish immutable {@link ConfigSnapshot}.
 * The first run ships {@code settings.yml} verbatim with all comments intact,
 * and writes only when a migration or missing default actually requires it.</p>
 *
 * <p>Every getter reads the immutable snapshot, which falls back to the bundled
 * jar default on a missing or mis-typed value. {@code config-version} is
 * reserved and excluded from {@link #keys()}.</p>
 */
public final class Settings {

    private static final String FILE_NAME = "settings.yml";
    private static JavaPlugin plugin;
    private static File file;
    private static ConfigArchive archive;
    private static ConfigMigrationChain migrations = ConfigMigrationChain.EMPTY;

    private Settings() {
    }

    /** Registers ordered migrations before {@link #load(JavaPlugin)}. */
    public static synchronized void configureMigrations(ConfigMigrationChain chain) {
        if (chain != null) migrations = chain;
    }

    public static synchronized void load(JavaPlugin p) {
        plugin = p;
        file = new File(plugin.getDataFolder(), FILE_NAME);
        ConfigSchema schema = ConfigSchemas.settings();
        archive = new ConfigArchive(FILE_NAME, schema, migrations, () -> plugin.getResource(FILE_NAME));
        ConfigLoadReport report = archive.load(file.toPath());
        if (!report.success() && plugin != null) {
            plugin.getLogger().warning("Could not load " + FILE_NAME + ": "
                    + report.errorCode() + " - " + report.message());
        }
    }

    public static synchronized ConfigLoadReport reload() {
        if (archive == null || file == null) return null;
        ConfigLoadReport report = archive.reload(file.toPath());
        if (!report.success() && plugin != null) {
            plugin.getLogger().warning("Could not reload " + FILE_NAME + ": "
                    + report.errorCode() + " - " + report.message());
        }
        return report;
    }

    /** Current immutable settings snapshot. */
    public static ConfigSnapshot snapshot() {
        return archive == null ? ConfigSnapshot.fromYaml(FILE_NAME, 1, "", ConfigSchemas.settings())
                : archive.snapshot();
    }

    public static Path path() {
        return file == null ? null : file.toPath();
    }

    public static ConfigArchive archive() {
        return archive;
    }

    public static int getInt(String key) {
        return snapshot().getInt(key);
    }

    public static long getLong(String key) {
        return snapshot().getLong(key);
    }

    public static double getDouble(String key) {
        return snapshot().getDouble(key);
    }

    public static boolean getBoolean(String key) {
        return snapshot().getBoolean(key);
    }

    public static String getString(String key) {
        return snapshot().getString(key);
    }

    public static Object raw(String key) {
        return snapshot().raw(key);
    }

    /** All known leaf keys, excluding {@code config-version}. */
    public static Set<String> keys() {
        return snapshot().keys();
    }

    /**
     * Persists one key while preserving comments and formatting.
     *
     * @return null on success, otherwise a short machine-readable error code:
     *         {@code unknown-key}, {@code bad-type}, {@code out-of-range},
     *         {@code reserved-key}, {@code save-failed}
     */
    public static synchronized String set(String key, String valueText) {
        if (archive == null || file == null) return "save-failed";
        if (ConfigSchema.isReservedKey(key)) return "reserved-key";
        ConfigSnapshot current = archive.snapshot();
        if (!current.keys().contains(key)) return "unknown-key";
        Object typeSource = current.schema().defaultValue(key);
        if (typeSource == null) typeSource = current.raw(key);
        Object parsed;
        try {
            parsed = SettingValues.parse(typeSource, valueText);
        } catch (IllegalArgumentException e) {
            return SettingValues.OUT_OF_RANGE.equals(e.getMessage()) ? SettingValues.OUT_OF_RANGE : "bad-type";
        }
        String violation = SettingGuards.violation(key, parsed);
        if (violation != null) return SettingValues.OUT_OF_RANGE;

        ConfigLoadReport report = archive.updateValue(file.toPath(), key, parsed);
        if (report.success()) return null;
        if (plugin != null) {
            plugin.getLogger().log(Level.WARNING, "Could not save settings key '" + key + "': "
                    + report.errorCode() + " - " + report.message());
        }
        return switch (report.errorCode() == null ? "save-failed" : report.errorCode()) {
            case "unknown-key", "bad-type", "out-of-range", "reserved-key", "invariant-failed" -> report.errorCode();
            default -> "save-failed";
        };
    }
}
