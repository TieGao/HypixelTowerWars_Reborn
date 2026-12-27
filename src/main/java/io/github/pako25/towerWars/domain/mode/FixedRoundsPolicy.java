package io.github.pako25.towerWars.domain.mode;

/**
 * Multi-round policy: each round ends when one lane remains; the match ends
 * after {@code rounds} completed rounds (or when no lane is left). Keeping the
 * team/economy objects alive between rounds is the caller's responsibility.
 */
public record FixedRoundsPolicy(int rounds) implements RoundPolicy {

    public FixedRoundsPolicy {
        if (rounds < 1) {
            throw new IllegalArgumentException("rounds must be >= 1");
        }
    }

    @Override
    public String id() {
        return "fixed_rounds_" + rounds;
    }

    @Override
    public int totalRounds() {
        return rounds;
    }

    @Override
    public boolean isRoundOver(int aliveTracks) {
        return aliveTracks <= 1;
    }

    @Override
    public boolean isMatchOver(int roundsCompleted, int aliveTracks) {
        return aliveTracks <= 0 || roundsCompleted >= rounds;
    }
}
