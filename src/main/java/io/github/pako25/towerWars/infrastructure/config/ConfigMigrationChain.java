package io.github.pako25.towerWars.infrastructure.config;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Ordered, idempotent chain of {@link ConfigMigration} steps.
 *
 * <p>Steps are sorted by target version and executed only when
 * {@code step.toVersion() > currentVersion && step.toVersion() <= supportedVersion}.
 * Re-executing the chain on an already up-to-date map applies zero steps.</p>
 */
public final class ConfigMigrationChain {

    /** One versioned migration step. */
    public record Step(int fromVersion, int toVersion, String id, ConfigMigration migration) {
        public Step {
            Objects.requireNonNull(id, "id");
            Objects.requireNonNull(migration, "migration");
            if (fromVersion < 0 || toVersion <= fromVersion) {
                throw new IllegalArgumentException("invalid version transition " + fromVersion + " -> " + toVersion);
            }
        }

        public static Step of(int fromVersion, int toVersion, String id, ConfigMigration migration) {
            return new Step(fromVersion, toVersion, id, migration);
        }
    }

    /** Result of running a migration chain. */
    public record Result(Map<String, Object> values, int fromVersion, int toVersion,
                         List<String> appliedIds) {
    }

    public static final ConfigMigrationChain EMPTY = new ConfigMigrationChain(List.of());

    private final List<Step> steps;

    private ConfigMigrationChain(List<Step> steps) {
        List<Step> sorted = new ArrayList<>(steps);
        sorted.sort(Comparator.comparingInt(Step::toVersion).thenComparing(Step::fromVersion));
        for (int i = 0; i < sorted.size(); i++) {
            if (i > 0 && sorted.get(i).toVersion() == sorted.get(i - 1).toVersion()) {
                throw new IllegalArgumentException("duplicate migration target version: " + sorted.get(i).toVersion());
            }
        }
        this.steps = List.copyOf(sorted);
    }

    public static ConfigMigrationChain of(Step... steps) {
        return new ConfigMigrationChain(List.of(steps));
    }

    public static ConfigMigrationChain of(List<Step> steps) {
        return new ConfigMigrationChain(steps);
    }

    public List<Step> steps() {
        return steps;
    }

    /**
     * Runs all applicable steps in order, stamping {@code config-version} with
     * the resulting version. Input map is never mutated.
     */
    public Result execute(int fromVersion, Map<String, Object> flat, int supportedVersion) {
        ConfigVersion.requireWritable(fromVersion, supportedVersion);
        Map<String, Object> current = new LinkedHashMap<>(flat);
        int version = fromVersion;
        List<String> applied = new ArrayList<>();
        for (Step step : steps) {
            if (step.toVersion() > supportedVersion || step.toVersion() <= version) continue;
            if (step.fromVersion() > version) continue;
            Map<String, Object> migrated = Objects.requireNonNull(
                    step.migration().migrate(current), "migration returned null: " + step.id());
            current = new LinkedHashMap<>(migrated);
            version = step.toVersion();
            applied.add(step.id());
        }
        current.put(ConfigVersion.KEY, version);
        return new Result(java.util.Collections.unmodifiableMap(current), fromVersion, version, List.copyOf(applied));
    }
}
