package io.github.pako25.towerWars.infrastructure.config;

import io.github.pako25.towerWars.infrastructure.config.ConfigFieldSpec.EffectPolicy;
import io.github.pako25.towerWars.infrastructure.config.YamlIO.YamlParseException;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Single-file configuration engine: parse → version check → sequential
 * migrations → merge defaults → schema validation → timestamped backup →
 * atomic write-back → publish immutable {@link ConfigSnapshot}.
 *
 * <p>Any syntax, version, validation or write failure leaves the previous
 * snapshot intact and never overwrites the file. The first run releases the
 * bundled jar YAML verbatim (comments and line endings untouched) and does not
 * rewrite it unless a migration or missing default key actually requires a
 * write-back.</p>
 */
public final class ConfigArchive {

    private final String fileName;
    private final ConfigSchema schema;
    private final ConfigMigrationChain migrations;
    private final Supplier<InputStream> bundledResource;
    private final AtomicReference<ConfigSnapshot> current;

    public ConfigArchive(String fileName, ConfigSchema schema, ConfigMigrationChain migrations,
                         Supplier<InputStream> bundledResource) {
        this.fileName = Objects.requireNonNull(fileName, "fileName");
        this.schema = Objects.requireNonNull(schema, "schema");
        this.migrations = Objects.requireNonNull(migrations, "migrations");
        this.bundledResource = bundledResource;
        String defaultsText = readBundledText();
        ConfigSnapshot initial = defaultsText == null
                ? ConfigSnapshot.fromYaml(fileName, schema.supportedVersion(), "", schema)
                : ConfigSnapshot.fromYaml(fileName, schema.supportedVersion(), defaultsText, schema);
        this.current = new AtomicReference<>(initial);
    }

    /** Convenience constructor reading the bundled resource from a class loader. */
    public static ConfigArchive ofClasspathResource(String fileName, ClassLoader loader,
                                                    ConfigSchema schema, ConfigMigrationChain migrations) {
        Objects.requireNonNull(loader, "loader");
        return new ConfigArchive(fileName, schema, migrations,
                () -> loader.getResourceAsStream(fileName));
    }

    /** The last successfully published snapshot (never {@code null}). */
    public ConfigSnapshot snapshot() {
        return current.get();
    }

    public String fileName() {
        return fileName;
    }

    public ConfigSchema schema() {
        return schema;
    }

    public ConfigMigrationChain migrations() {
        return migrations;
    }

    public Path defaultBackupDir(Path dataFolder) {
        return dataFolder.resolve("config-backups");
    }

    /** Releases the bundled resource on first run and runs the full load pipeline. */
    public ConfigLoadReport load(Path path) {
        try {
            String text = ensureFile(path);
            Map<String, Object> original = YamlIO.parseFlat(text);
            int fileVersion = ConfigVersion.parse(original.get(ConfigVersion.KEY));
            ConfigVersion.requireWritable(fileVersion, schema.supportedVersion());

            ConfigMigrationChain.Result migrated =
                    migrations.execute(fileVersion, original, schema.supportedVersion());
            ConfigSchema.MergeResult merged = schema.mergeDefaults(migrated.values());
            Map<String, Object> values = new LinkedHashMap<>(merged.merged());
            values.put(ConfigVersion.KEY, schema.supportedVersion());

            java.util.List<ConfigSchema.ValidationIssue> issues = schema.validate(values);
            if (!issues.isEmpty()) {
                return ConfigLoadReport.builder(fileName)
                        .success(false)
                        .errorCode(issues.get(0).code())
                        .message(describeIssues(issues))
                        .version(fileVersion)
                        .issues(issues)
                        .build();
            }

            Map<String, EffectPolicy> changedKeys = computeChangedKeys(original, values);
            Map<String, String> upserts = new LinkedHashMap<>();
            for (String key : changedKeys.keySet()) {
                upserts.put(key, YamlIO.renderScalar(values.get(key)));
            }
            if (!Integer.valueOf(schema.supportedVersion()).equals(original.get(ConfigVersion.KEY))) {
                upserts.put(ConfigVersion.KEY, Integer.toString(schema.supportedVersion()));
            }
            Set<String> removals = new LinkedHashSet<>();
            for (String key : original.keySet()) {
                if (!ConfigSchema.isReservedKey(key) && !values.containsKey(key)) removals.add(key);
            }

            Path backup = null;
            boolean written = false;
            if (!upserts.isEmpty() || !removals.isEmpty()) {
                String patched = YamlIO.patchText(text, upserts, removals);
                // Preflight: the patched document must still parse cleanly.
                Map<String, Object> preflight = YamlIO.parseFlat(patched);
                if (!preflight.containsKey(ConfigVersion.KEY)
                        && schema.supportedVersion() > ConfigVersion.UNVERSIONED) {
                    return ConfigLoadReport.failure(fileName, "preflight-failed",
                            "patched YAML lost " + ConfigVersion.KEY);
                }
                backup = YamlIO.backup(path, backupDirFor(path));
                YamlIO.atomicWrite(path, patched);
                written = true;
            }

            current.set(new ConfigSnapshot(fileName, schema.supportedVersion(), values, schema));
            return ConfigLoadReport.builder(fileName)
                    .version(schema.supportedVersion())
                    .keyCount(values.size() - 1)
                    .migrationsApplied(migrated.appliedIds())
                    .addedKeys(merged.addedKeys())
                    .changedKeys(changedKeys)
                    .backup(backup)
                    .written(written)
                    .build();
        } catch (YamlParseException e) {
            return ConfigLoadReport.failure(fileName, e.code(), e.getMessage());
        } catch (ConfigVersionException e) {
            return ConfigLoadReport.failure(fileName, e.code(), e.getMessage());
        } catch (IOException e) {
            return ConfigLoadReport.failure(fileName, "io-error", e.getMessage());
        }
    }

    public ConfigLoadReport reload(Path path) {
        return load(path);
    }

    /**
     * Comment-preserving single-key update for {@code /towerwars config set}.
     * Rejects reserved keys, unknown keys, invalid values and bad YAML without
     * touching either the file or the published snapshot.
     */
    public ConfigLoadReport updateValue(Path path, String key, Object value) {
        if (ConfigSchema.isReservedKey(key)) {
            return ConfigLoadReport.failure(fileName, "reserved-key",
                    key + " is reserved and cannot be changed");
        }
        String validation = schema.validateValue(key, value);
        if (validation != null) {
            return ConfigLoadReport.failure(fileName, validation,
                    "invalid value for " + key + ": " + value);
        }
        try {
            if (!Files.isRegularFile(path)) {
                return ConfigLoadReport.failure(fileName, "missing-file", "file does not exist: " + path);
            }
            String text = Files.readString(path, StandardCharsets.UTF_8);
            Map<String, Object> original = YamlIO.parseFlat(text);
            int fileVersion = ConfigVersion.parse(original.get(ConfigVersion.KEY));
            ConfigVersion.requireWritable(fileVersion, schema.supportedVersion());

            Object normalized = schema.field(key).normalize(value);
            String rendered = YamlIO.renderScalar(normalized);
            String patched = YamlIO.patchText(text, Map.of(key, rendered), Set.of());
            Map<String, Object> preflight = YamlIO.parseFlat(patched);
            if (!Objects.equals(preflight.get(key), original.get(key))
                    && !Objects.equals(String.valueOf(preflight.get(key)), String.valueOf(normalized))) {
                return ConfigLoadReport.failure(fileName, "preflight-failed",
                        "patched YAML did not retain " + key);
            }
            // Enforce cross-field invariants on the candidate document BEFORE
            // touching disk: a later load() failing an invariant must never
            // leave an invalid value written to settings.yml.
            Map<String, Object> candidate = new LinkedHashMap<>(preflight);
            candidate.put(ConfigVersion.KEY, fileVersion);
            java.util.List<ConfigSchema.ValidationIssue> issues = schema.validate(candidate);
            if (!issues.isEmpty()) {
                return ConfigLoadReport.builder(fileName)
                        .success(false)
                        .errorCode(issues.get(0).code())
                        .message(describeIssues(issues))
                        .version(fileVersion)
                        .issues(issues)
                        .build();
            }
            Path backup = YamlIO.backup(path, backupDirFor(path));
            YamlIO.atomicWrite(path, patched);
            ConfigLoadReport reloaded = load(path);
            if (!reloaded.success()) return reloaded;
            return ConfigLoadReport.builder(fileName)
                    .version(reloaded.version())
                    .keyCount(reloaded.keyCount())
                    .migrationsApplied(reloaded.migrationsApplied())
                    .addedKeys(reloaded.addedKeys())
                    .changedKeys(Collections.singletonMap(key, schema.effectPolicy(key)))
                    .backup(backup)
                    .written(true)
                    .issues(reloaded.issues())
                    .build();
        } catch (YamlParseException e) {
            return ConfigLoadReport.failure(fileName, e.code(), e.getMessage());
        } catch (ConfigVersionException e) {
            return ConfigLoadReport.failure(fileName, e.code(), e.getMessage());
        } catch (IOException e) {
            return ConfigLoadReport.failure(fileName, "io-error", e.getMessage());
        }
    }

    /** Loads several archives independently and aggregates their reports. */
    public static ConfigReloadReport reloadGrouped(Collection<ConfigArchive> archives,
                                                   Function<String, Path> pathResolver) {
        java.util.List<ConfigLoadReport> reports = new java.util.ArrayList<>();
        for (ConfigArchive archive : archives) {
            reports.add(archive.load(pathResolver.apply(archive.fileName())));
        }
        return new ConfigReloadReport(reports);
    }

    private Path backupDirFor(Path path) {
        Path parent = path.toAbsolutePath().getParent();
        return parent == null ? Path.of("config-backups") : parent.resolve("config-backups");
    }

    private String ensureFile(Path path) throws IOException {
        if (Files.isRegularFile(path)) {
            return Files.readString(path, StandardCharsets.UTF_8);
        }
        Path parent = path.toAbsolutePath().getParent();
        if (parent != null) Files.createDirectories(parent);
        InputStream bundled = bundledResource == null ? null : bundledResource.get();
        if (bundled != null) {
            try (InputStream in = bundled) {
                Files.copy(in, path);
            }
            return Files.readString(path, StandardCharsets.UTF_8);
        }
        // No bundled resource: materialize the schema defaults.
        Map<String, Object> defaults = new LinkedHashMap<>(schema.defaults());
        defaults.put(ConfigVersion.KEY, schema.supportedVersion());
        Map<String, String> upserts = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : defaults.entrySet()) {
            upserts.put(entry.getKey(), YamlIO.renderScalar(entry.getValue()));
        }
        String text = YamlIO.patchText("", upserts, Set.of());
        YamlIO.atomicWrite(path, text);
        return text;
    }

    private String readBundledText() {
        if (bundledResource == null) return null;
        try (InputStream in = bundledResource.get()) {
            if (in == null) return null;
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            return null;
        }
    }

    private Map<String, EffectPolicy> computeChangedKeys(Map<String, Object> original,
                                                         Map<String, Object> merged) {
        Map<String, EffectPolicy> changed = new LinkedHashMap<>();
        for (String key : schema.paths()) {
            if (!Objects.equals(original.get(key), merged.get(key))) {
                changed.put(key, schema.effectPolicy(key));
            }
        }
        return Collections.unmodifiableMap(changed);
    }

    private static String describeIssues(java.util.List<ConfigSchema.ValidationIssue> issues) {
        StringBuilder out = new StringBuilder();
        for (ConfigSchema.ValidationIssue issue : issues) {
            if (!out.isEmpty()) out.append("; ");
            out.append(issue.message());
        }
        return out.toString();
    }
}
