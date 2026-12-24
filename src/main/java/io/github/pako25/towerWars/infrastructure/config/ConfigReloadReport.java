package io.github.pako25.towerWars.infrastructure.config;

import java.util.List;

/**
 * Aggregate report for a grouped {@code /towerwars config reload} run.
 *
 * <p>Each file is loaded independently: a failure in one family leaves its
 * previous snapshot intact and never prevents the other families from
 * reloading.</p>
 */
public record ConfigReloadReport(List<ConfigLoadReport> entries) {

    public ConfigReloadReport {
        entries = List.copyOf(entries);
    }

    public int successCount() {
        return (int) entries.stream().filter(ConfigLoadReport::success).count();
    }

    public int failureCount() {
        return entries.size() - successCount();
    }

    public List<ConfigLoadReport> failures() {
        return entries.stream().filter(report -> !report.success()).toList();
    }
}
