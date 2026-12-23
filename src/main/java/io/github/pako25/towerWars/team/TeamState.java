package io.github.pako25.towerWars.team;

/**
 * Shared resources of one lane/team: gold and income.
 *
 * <p>One instance lives on the {@code Track} and is shared by every member of
 * that team (in solo mode the single player is a one-person team, so behaviour
 * is unchanged). Monster stock is deliberately <b>not</b> here: stock stays
 * per-player on {@code TWPlayer} (archive: team members do not share stock).</p>
 *
 * <p>Pure Java so the shared-pool arithmetic can be unit tested without a
 * server.</p>
 */
public final class TeamState {

    private int coin;
    private int income;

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
