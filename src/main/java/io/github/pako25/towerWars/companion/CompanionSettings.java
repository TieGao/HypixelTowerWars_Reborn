package io.github.pako25.towerWars.companion;

import io.github.pako25.towerWars.config.Settings;

import java.util.ArrayList;
import java.util.List;

/**
 * Typed view of the {@code companion} section of {@code settings.yml}.
 *
 * <p>Every getter clamps its value so a hand-edited file can never create more
 * than {@link #MAX_COMPANIONS} lanes or a negative interval.</p>
 */
public final class CompanionSettings {

    /** Hard product limit: one companion per non-player lane of a six-lane arena. */
    public static final int MAX_COMPANIONS = 5;

    private CompanionSettings() {
    }

    public static boolean enabled() {
        return Settings.getBoolean("companion.enabled");
    }

    /** Configured number of companions, clamped to 0..{@link #MAX_COMPANIONS}. */
    public static int count() {
        int raw = Settings.getInt("companion.count");
        return Math.max(0, Math.min(MAX_COMPANIONS, raw));
    }

    /** Display names assigned to companion lanes in order. */
    public static List<String> names() {
        List<String> raw;
        try {
            raw = Settings.snapshot().getList("companion.names");
        } catch (RuntimeException ex) {
            raw = List.of();
        }
        if (raw == null || raw.isEmpty()) return List.of();
        List<String> names = new ArrayList<>(raw.size());
        for (String name : raw) {
            if (name != null && !name.isBlank()) names.add(name.trim());
        }
        return List.copyOf(names);
    }

    /** Name used by the companion at {@code index} (0-based), with a safe default. */
    public static String nameFor(int index) {
        List<String> names = names();
        if (index >= 0 && index < names.size()) return names.get(index);
        return "Bot-" + (index + 1);
    }

    public static CompanionDifficulty difficulty() {
        return CompanionDifficulty.parse(Settings.getString("companion.difficulty"));
    }

    /** Mirrors {@code summon.auto_summon_enabled}: companions follow the same auto-summon switch. */
    public static boolean autoSummonEnabled() {
        return Settings.getBoolean("summon.auto_summon_enabled");
    }

    /** Mirrors {@code summon.auto_summon_interval_seconds} (clamped to at least 1 second). */
    public static int autoSummonIntervalSeconds() {
        return Math.max(1, Settings.getInt("summon.auto_summon_interval_seconds"));
    }

    /** Mirrors {@code summon.auto_summon_disable_on_evolution}. */
    public static boolean autoSummonDisableOnEvolution() {
        return Settings.getBoolean("summon.auto_summon_disable_on_evolution");
    }

    /**
     * Companions only fill solo matches: team lanes are built from real pairs,
     * so a headless lane there would break the team contract.
     */
    public static boolean supportsMode(io.github.pako25.towerWars.team.TeamMode mode) {
        return mode == io.github.pako25.towerWars.team.TeamMode.SOLO;
    }
}