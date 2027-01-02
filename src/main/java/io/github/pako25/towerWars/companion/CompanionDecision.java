package io.github.pako25.towerWars.companion;

/**
 * What one companion brain decided to do this tick.
 *
 * <p>Exactly one action is carried per decision so the lane can apply it
 * without re-deriving priorities. {@link #NONE} is the idle decision.</p>
 *
 * @param tower tower purchase, or null
 * @param mob   monster purchase, or null
 */
public record CompanionDecision(CompanionTowerPlan tower, CompanionMobPlan mob) {

    public static final CompanionDecision NONE = new CompanionDecision(null, null);

    public CompanionDecision {
        if (tower != null && mob != null) {
            throw new IllegalArgumentException("a decision carries at most one purchase");
        }
    }

    public static CompanionDecision tower(CompanionTowerPlan plan) {
        return plan == null ? NONE : new CompanionDecision(plan, null);
    }

    public static CompanionDecision mob(CompanionMobPlan plan) {
        return plan == null ? NONE : new CompanionDecision(null, plan);
    }

    public boolean isEmpty() {
        return tower == null && mob == null;
    }
}
