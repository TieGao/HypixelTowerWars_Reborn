package io.github.pako25.towerWars.companion;

/**
 * Read-only economy snapshot a companion lane AI uses to decide what to buy.
 *
 * <p>Pure data on purpose: the decision rules can be unit tested without a
 * Bukkit server, and the lane/companion classes only have to fill it in.</p>
 *
 * @param gold           spendable gold of the lane/team pool
 * @param income         current passive income of the lane/team pool
 * @param stock          remaining monster stock (shared or personal value)
 * @param towers         towers currently standing on the lane
 * @param maxTowers      configured tower limit for the lane
 * @param alive          false once the lane was eliminated for this round
 * @param summonLocked  true while the opening summon-protection window runs
 * @param lives          remaining lives of the lane
 */
public record LaneEconomyView(int gold,
                              int income,
                              int stock,
                              int towers,
                              int maxTowers,
                              boolean alive,
                              boolean summonLocked,
                              int lives) {

    public LaneEconomyView {
        if (gold < 0) gold = 0;
        if (income < 0) income = 0;
        if (stock < 0) stock = 0;
        if (towers < 0) towers = 0;
        if (maxTowers < 0) maxTowers = 0;
        if (lives < 0) lives = 0;
    }

    /** True when the lane may still build and summon. */
    public boolean canAct() {
        return alive && lives > 0;
    }

    /** True when another tower would fit on this lane. */
    public boolean hasTowerSlot() {
        return towers < maxTowers;
    }

    /** Fraction of the tower limit already used, clamped to 0..1. */
    public double towerFillRatio() {
        if (maxTowers <= 0) return 1.0;
        return Math.min(1.0, (double) towers / (double) maxTowers);
    }
}
