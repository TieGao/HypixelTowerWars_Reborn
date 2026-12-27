package io.github.pako25.towerWars.domain.mode;

/** Default original mode: one round, last lane standing ends the match. */
public record SingleRoundPolicy() implements RoundPolicy {

    public static final SingleRoundPolicy INSTANCE = new SingleRoundPolicy();

    @Override
    public String id() {
        return "single_round";
    }

    @Override
    public int totalRounds() {
        return 1;
    }

    @Override
    public boolean isRoundOver(int aliveTracks) {
        return aliveTracks <= 1;
    }

    @Override
    public boolean isMatchOver(int roundsCompleted, int aliveTracks) {
        return roundsCompleted >= 1 || aliveTracks <= 0;
    }
}
