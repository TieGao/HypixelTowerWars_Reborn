package io.github.pako25.towerWars.util;

/**
 * Pure arithmetic behind the income-based monster evolution curve.
 *
 * <p>The old implementation recomputed the next threshold as an {@code int}
 * multiplication in a {@code while} loop with no iteration cap and no
 * monotonicity check. With {@code income_evolution_base = 0} or
 * {@code cost_multiplier <= 1} the threshold never grew and the main thread
 * spun forever. This helper keeps the same public numbers for sane configs but
 * always terminates:</p>
 *
 * <ul>
 *   <li>{@code long} thresholds avoid {@code int} overflow;</li>
 *   <li>the loop is capped by {@code maxEvolution} and by an absolute
 *       {@link #MAX_ITERATIONS} safety limit;</li>
 *   <li>a threshold that does not strictly grow stops the walk immediately.</li>
 * </ul>
 *
 * <p>Pure Java, unit-testable without Bukkit.</p>
 */
public final class MobEvolutionMath {

    /** Absolute safety cap, independent of the user-configured max evolution. */
    public static final int MAX_ITERATIONS = 1000;

    private MobEvolutionMath() {
    }

    /**
     * @return number of income evolution stars for the given player income
     */
    public static int evolutionStars(int cost, int incomeEvolutionBase, double costMultiplier,
                                     int maxEvolution, int playerIncome) {
        int cap = Math.min(Math.max(0, maxEvolution), MAX_ITERATIONS);
        int stars = 0;
        long threshold = initialThreshold(cost, incomeEvolutionBase);
        while (stars < cap && playerIncome > threshold) {
            stars++;
            long next = nextThreshold(threshold, costMultiplier);
            if (next < 0L) break;
            threshold = next;
        }
        return stars;
    }

    /**
     * @return income needed for the next evolution star, or {@code 0} when the
     *         monster is already at the configured maximum (or the curve cannot
     *         grow any further)
     */
    public static int nextRequirement(int cost, int incomeEvolutionBase, double costMultiplier,
                                      int maxEvolution, int playerIncome) {
        int cap = Math.min(Math.max(0, maxEvolution), MAX_ITERATIONS);
        if (evolutionStars(cost, incomeEvolutionBase, costMultiplier, maxEvolution, playerIncome) >= cap) {
            return 0;
        }
        long threshold = initialThreshold(cost, incomeEvolutionBase);
        for (int i = 0; i < cap && playerIncome > threshold; i++) {
            long next = nextThreshold(threshold, costMultiplier);
            if (next < 0L) return 0;
            threshold = next;
        }
        return (int) Math.min(Integer.MAX_VALUE, Math.max(0L, threshold));
    }

    static long initialThreshold(int cost, int incomeEvolutionBase) {
        // Keep a zero/negative base harmless: the old formula multiplied by the
        // config value directly, so 0 produced a non-growing 0 threshold.
        return (long) cost * Math.max(1, incomeEvolutionBase);
    }

    /**
     * @return the next threshold, or {@code -1} when multiplication no longer
     *         strictly increases it ({@code costMultiplier <= 1}, NaN, ...)
     */
    static long nextThreshold(long current, double costMultiplier) {
        if (!Double.isFinite(costMultiplier)) return -1L;
        long next = (long) (current * costMultiplier);
        return next > current ? next : -1L;
    }
}
