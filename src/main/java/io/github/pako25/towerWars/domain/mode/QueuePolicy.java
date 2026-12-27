package io.github.pako25.towerWars.domain.mode;

/**
 * Pure queue-capacity rules for one game mode.
 *
 * <p>Commands, signs and party joins must ask this policy instead of branching
 * on {@code TeamMode} directly. The default implementation delegates to the
 * existing {@code TeamRules} formulas, so solo/team behaviour stays identical.</p>
 */
public interface QueuePolicy {

    boolean isStartable(int playerCount, int minPlayers);

    boolean isFull(int playerCount, int lanes);

    boolean canForceStart(int playerCount, int minPlayers, boolean requiresMinPlayers);
}
