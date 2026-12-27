package io.github.pako25.towerWars.domain.mode;

/**
 * Season rules that are independent from the lobby mode (solo/team).
 *
 * <p>This is the seam for switching 0.3 and 0.4 behaviour without sprinkling
 * {@code mode == TEAM} or {@code power_creep.enabled} checks through the game
 * loop. Implementations are pure values and can be selected from config.</p>
 */
public interface RulesetPolicy {

    String id();

    boolean powerCreepEnabled();

    double powerCreepMultiplier();

    boolean sharedStock();

    boolean stealLifeIncomeCompensation();
}
