package io.github.pako25.towerWars.domain.mode;

/**
 * Distinguishes "this round has a survivor" from "the whole match is over".
 *
 * <p>The original mode is a single round: the first time one lane remains, the
 * match ends. A multi-round policy can close the round, keep team economies,
 * and start the next round until the configured round count is reached.</p>
 */
public interface RoundPolicy {

    String id();

    int totalRounds();

    boolean isRoundOver(int aliveTracks);

    boolean isMatchOver(int roundsCompleted, int aliveTracks);
}
