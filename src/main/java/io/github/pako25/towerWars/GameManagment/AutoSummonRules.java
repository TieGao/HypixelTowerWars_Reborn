package io.github.pako25.towerWars.GameManagment;

/**
 * Pure decisions for auto-summon, kept outside Bukkit so the evolution rules
 * can be unit tested.
 *
 * <p>Original 0.4 rule: "this auto mode is disabled every time a monster
 * evolves." That is a transition rule: enabling auto-summon on an already
 * evolved monster must not switch itself off on the very next tick, otherwise
 * right-clicking it would look like it did nothing. Enabling it on a basic
 * monster still turns it off when the basic→advanced threshold is crossed.</p>
 */
public final class AutoSummonRules {

    private AutoSummonRules() {
    }

    /** True when the income-based evolution threshold has already been passed. */
    public static boolean alreadyEvolvedAtEnable(int income, int incomeToPrestige) {
        return income > incomeToPrestige;
    }

    /**
     * Whether the periodic task must switch this auto-summon mode off instead
     * of summoning the next unit.
     *
     * @param disableOnEvolution {@code summon.auto_summon_disable_on_evolution}
     * @param startedEvolved     the mode was enabled when already evolved
     * @param hasAdvancedForm    the base type has an advanced form at all
     */
    public static boolean mustDisableOnEvolution(boolean disableOnEvolution,
                                                  boolean startedEvolved,
                                                  boolean hasAdvancedForm) {
        if (!hasAdvancedForm) return true;
        return disableOnEvolution && !startedEvolved;
    }

    /**
     * Picks the form used in auto-summon confirmation messages. A player who
     * right-clicked the evolved shop entry (e.g. Piggy Bank ★) must hear that
     * form's name, never the hidden base form it evolved from (Chicken).
     */
    public static <T> T confirmationForm(T clickedForm, T baseForm) {
        return clickedForm != null ? clickedForm : baseForm;
    }
}
