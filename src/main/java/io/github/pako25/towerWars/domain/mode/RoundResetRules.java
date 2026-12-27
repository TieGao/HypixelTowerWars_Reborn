package io.github.pako25.towerWars.domain.mode;

/**
 * Pure decisions for the between-round reset of a multi-round match.
 *
 * <p>The reset is deliberately split between values that carry over and values
 * that restart each round:</p>
 * <ul>
 *   <li><b>Preserved across rounds:</b> team membership, {@code TeamState}
 *       (gold, income, shared stock), personal stock, inventory, skill and the
 *       player's {@code SessionState.PLAYING} session. Players are never sent
 *       back to the lobby, into spectator mode or restored from their lobby
 *       snapshot between rounds.</li>
 *   <li><b>Reset each round:</b> lane lives, towers, monsters and their kill
 *       displays, pending summon queue, power creep and per-track monster
 *       summon bonuses ({@code MobStates}), path round-robin cursor, summon
 *       protection window and the first-income delay.</li>
 * </ul>
 *
 * <p>These helpers keep the numeric parts of that contract testable without
 * Bukkit; {@code Game}/{@code Track} perform the actual entity and session
 * work.</p>
 */
public final class RoundResetRules {

    private RoundResetRules() {
    }

    /** Lives every lane starts each round with; never below one. */
    public static int initialLives(int configuredLives) {
        return Math.max(1, configuredLives);
    }

    /** Seconds before the first passive income of a round; never negative. */
    public static int firstIncomeDelaySeconds(int configuredSeconds) {
        return Math.max(0, configuredSeconds);
    }

    /** Next 1-based round number, clamped to {@code [1, totalRounds]}. */
    public static int nextRoundNumber(int currentRound, int totalRounds) {
        int total = Math.max(1, totalRounds);
        return Math.min(total, Math.max(1, currentRound) + 1);
    }

    /**
     * Whether another round should be played after the round that just ended.
     *
     * <p>Precondition: {@code roundsCompleted} already includes the round that
     * just ended (the caller records the round before asking). A round is only
     * continued when it is actually over, the policy says the match is not
     * over, at least one lane is still alive and the configured round count
     * has not been reached.</p>
     */
    public static boolean shouldStartNextRound(RoundPolicy policy, int roundsCompleted, int aliveTracks) {
        if (policy == null) return false;
        return policy.isRoundOver(aliveTracks)
                && aliveTracks > 0
                && roundsCompleted < policy.totalRounds()
                && !policy.isMatchOver(roundsCompleted, aliveTracks);
    }
}
