package io.github.pako25.towerWars.team;

/**
 * Shared resources of one lane/team: gold, income and (in the 0.4 ruleset)
 * monster stock.
 *
 * <p>One instance lives on the {@code Track} and is shared by every member of
 * that team (in solo mode the single player is a one-person team, so behaviour
 * is unchanged). Monster stock is normally per-player on {@code TWPlayer}; the
 * 0.4 ruleset switches the team to this shared pool via
 * {@code RulesetPolicy.sharedStock()}.</p>
 *
 * <p>Pure Java so the shared-pool arithmetic can be unit tested without a
 * server.</p>
 */
public final class TeamState {

    private int coin;
    private int income;
    private int stock;

    public TeamState(int startingCoin, int startingIncome) {
        this.coin = startingCoin;
        this.income = startingIncome;
    }

    public int getCoin() {
        return coin;
    }

    public int getIncome() {
        return income;
    }

    /** Adds gold to the shared pool (kill rewards, tower refunds, passive income). */
    public void addCoin(int amount) {
        if (amount == 0) return;
        coin += amount;
    }

    /** Adds income to the shared pool (monster summons, kill income bonuses). */
    public void addIncome(int amount) {
        if (amount == 0) return;
        income += amount;
    }

    public int getStock() {
        return stock;
    }

    public void setStock(int stock) {
        this.stock = Math.max(0, stock);
    }

    /** Adds stock up to {@code cap}; negative amounts are ignored. */
    public void addStock(int amount, int cap) {
        if (amount <= 0) return;
        stock = Math.min(Math.max(0, cap), stock + amount);
    }

    /** Consumes one unit of shared stock when available. */
    public boolean spendStock(int amount) {
        if (amount < 0 || amount > stock) return false;
        stock -= amount;
        return true;
    }

    /**
     * Spends gold from the shared pool when affordable. A negative amount is
     * rejected so a malformed call can never mint gold.
     *
     * @return true when the full amount was deducted, false (pool untouched) otherwise
     */
    public boolean spend(int amount) {
        if (amount < 0 || amount > coin) return false;
        coin -= amount;
        return true;
    }
}
