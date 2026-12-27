package io.github.pako25.towerWars.domain.mode;

/** Immutable configurable ruleset; presets below are just named instances. */
public record ConfigurableRuleset(String id,
                                  boolean powerCreepEnabled,
                                  double powerCreepMultiplier,
                                  boolean sharedStock,
                                  boolean stealLifeIncomeCompensation) implements RulesetPolicy {

    public ConfigurableRuleset {
        if (id == null || id.isBlank()) throw new IllegalArgumentException("id must not be blank");
        if (!Double.isFinite(powerCreepMultiplier) || powerCreepMultiplier < 0.0) {
            throw new IllegalArgumentException("powerCreepMultiplier must be finite and >= 0");
        }
    }

    /** 0.3: power creep on, personal stock, no steal-life income compensation. */
    public static ConfigurableRuleset legacy03(double powerCreepMultiplier) {
        return new ConfigurableRuleset("v0_3", true, powerCreepMultiplier, false, false);
    }

    /** 0.4 preset described by the archive: no power creep, shared stock, compensation on. */
    public static ConfigurableRuleset official04() {
        return new ConfigurableRuleset("v0_4", false, 1.0, true, true);
    }
}
