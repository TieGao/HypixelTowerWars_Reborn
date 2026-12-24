package io.github.pako25.towerWars.domain.tower;

/** Pure OverCharge buff math shared by Tower and SkillRules (no reverse dependency). */
public final class OverChargeRules {

    private OverChargeRules() {
    }

    public static double clampMultiplier(double multiplier) {
        return Double.isFinite(multiplier) ? Math.max(1.0D, multiplier) : 1.0D;
    }

    public static int damage(int base, double safeMultiplier) {
        return safeMultiplier <= 1.0D ? base : (int) Math.round(base * safeMultiplier);
    }

    public static double reload(double base, double safeMultiplier) {
        return safeMultiplier <= 1.0D ? base : base / safeMultiplier;
    }
}
