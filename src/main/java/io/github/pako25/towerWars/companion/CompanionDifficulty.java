package io.github.pako25.towerWars.companion;

import java.util.Locale;
import java.util.random.RandomGenerator;

/**
 * Preset personality of a companion lane.
 *
 * <p>All numbers are deliberately small and readable so the behaviour can be
 * tuned from {@code settings.yml -> companion.difficulty} without touching the
 * decision code.</p>
 */
public enum CompanionDifficulty {
    /** Few towers, slower random clicks, smaller mob budget: a practice partner. */
    EASY(8, 8, 40, 2, true, 4, 40, 50),
    /** Balanced: the intended default for a live server. */
    NORMAL(8, 10, 20, 1, true, 3, 50, 75),
    /** Dense tower grid, faster random clicks, most aggressive spending and auto-summon. */
    HARD(12, 14, 10, 1, true, 2, 65, 100);

    private final int targetTowers;
    private final int towerCap;
    private final int goldReserve;
    private final int decisionIntervalSeconds;
    private final boolean upgradesEnabled;
    /** Inclusive upper bound of the random pause between two manual summon clicks. */
    private final int manualSummonMaxDelay;
    /** Share of the surplus above the reserve that may be spent on monsters (0..100). */
    private final int mobSpendPercent;
    /** Chance per manual opportunity to switch a chosen monster to auto-summon (0..100). */
    private final int autoSummonPercent;

    CompanionDifficulty(int targetTowers, int towerCap, int goldReserve,
                        int decisionIntervalSeconds, boolean upgradesEnabled,
                        int manualSummonMaxDelay, int mobSpendPercent, int autoSummonPercent) {
        this.targetTowers = targetTowers;
        this.towerCap = towerCap;
        this.goldReserve = goldReserve;
        this.decisionIntervalSeconds = decisionIntervalSeconds;
        this.upgradesEnabled = upgradesEnabled;
        this.manualSummonMaxDelay = Math.max(1, manualSummonMaxDelay);
        this.mobSpendPercent = Math.max(0, Math.min(100, mobSpendPercent));
        this.autoSummonPercent = Math.max(0, Math.min(100, autoSummonPercent));
    }

    /** Towers the companion tries to own before it starts upgrading. */
    public int targetTowers() {
        return targetTowers;
    }

    /** Hard cap on owned towers regardless of the arena limit. */
    public int towerCap() {
        return towerCap;
    }

    /** Gold kept back so the lane can still react (summon or rebuild). */
    public int goldReserve() {
        return goldReserve;
    }

    /** Seconds between two tower decisions of this lane. */
    public int decisionIntervalSeconds() {
        return decisionIntervalSeconds;
    }

    public boolean upgradesEnabled() {
        return upgradesEnabled;
    }

    /** Largest random pause (seconds) between two manual summon attempts. */
    public int manualSummonMaxDelay() {
        return manualSummonMaxDelay;
    }

    public int mobSpendPercent() {
        return mobSpendPercent;
    }

    public int autoSummonPercent() {
        return autoSummonPercent;
    }

    /** Number of towers rushed before the gold reserve starts to apply. */
    public int earlyTowerFloor() {
        return 3;
    }

    /** Gold this lane may spend on one monster right now (no tower savings lock). */
    public int mobBudget(int gold) {
        return mobBudget(gold, Integer.MAX_VALUE);
    }

    /**
     * Gold this lane may spend on one monster right now. Only a share of the
     * surplus above the reserve is used for monsters, and once the surplus
     * reaches half of the next tower-action cost the monster budget locks to
     * zero so the lane always accumulates enough to actually buy that tower or
     * upgrade. Without this lock cheap auto-summon monsters can keep the gold
     * at a fixed equilibrium forever and starve tower growth.
     */
    public int mobBudget(int gold, int nextTowerGoalCost) {
        int surplus = gold - goldReserve;
        if (surplus <= 0) return 0;
        if (nextTowerGoalCost > 0 && nextTowerGoalCost != Integer.MAX_VALUE) {
            int lockFrom = Math.max(1, (nextTowerGoalCost + 1) / 2);
            if (surplus >= lockFrom) return 0;
        }
        return (int) ((long) surplus * mobSpendPercent / 100L);
    }

    /** Random 1..max pause between two manual summon opportunities. */
    public int rollManualSummonDelay(RandomGenerator random) {
        if (random == null) return 1;
        return 1 + random.nextInt(manualSummonMaxDelay);
    }

    /** Whether this lane should switch the chosen monster to auto-summon. */
    public boolean rollAutoSummon(RandomGenerator random) {
        if (random == null) return false;
        return random.nextInt(100) < autoSummonPercent;
    }

    /** Case-insensitive parse with {@link #NORMAL} as the safe fallback. */
    public static CompanionDifficulty parse(String raw) {
        if (raw == null) return NORMAL;
        try {
            return valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return NORMAL;
        }
    }
}
