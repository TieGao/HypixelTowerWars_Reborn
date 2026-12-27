package io.github.pako25.towerWars.domain.mode;

/**
 * 0.4 ruleset: when a life is stolen and the thief's income is lower than the
 * victim's by more than 10%, the thief gains 10% of the difference as income.
 */
public final class StealLifeCompensationRules {

    private StealLifeCompensationRules() {
    }

    public static int compensation(int thiefIncome, int victimIncome) {
        if (thiefIncome >= victimIncome) return 0;
        int difference = victimIncome - thiefIncome;
        // Strictly more than 10% lower than the victim.
        if (difference * 10 <= victimIncome) return 0;
        return difference / 10;
    }
}
