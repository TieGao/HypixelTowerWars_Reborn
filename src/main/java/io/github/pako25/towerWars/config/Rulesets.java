package io.github.pako25.towerWars.config;

import io.github.pako25.towerWars.domain.mode.ConfigurableRuleset;
import io.github.pako25.towerWars.domain.mode.RulesetPolicy;

import java.util.Locale;

/**
 * Resolves the configured ruleset preset into a pure {@link RulesetPolicy}.
 *
 * <p>{@code ruleset: v0_4} selects the archive's 0.4 preset flags. {@code v0_3}
 * keeps legacy power creep and personal stock. {@code custom} reads the
 * individual switches under {@code power_creep} and {@code teams}.</p>
 */
public final class Rulesets {

    private Rulesets() {
    }

    public static RulesetPolicy current() {
        String preset = Settings.getString("ruleset");
        String normalized = preset == null ? "v0_3" : preset.trim().toLowerCase(Locale.ROOT);
        return switch (normalized) {
            case "v0_4", "0.4", "official_0_4" -> ConfigurableRuleset.official04();
            case "custom" -> new ConfigurableRuleset(
                    "custom",
                    Settings.getBoolean("power_creep.enabled"),
                    Settings.getDouble("power_creep.multiplier"),
                    Settings.getBoolean("teams.shared_stock"),
                    Settings.getBoolean("teams.steal_life_income_compensation"));
            default -> ConfigurableRuleset.legacy03(Settings.getDouble("power_creep.multiplier"));
        };
    }
}
