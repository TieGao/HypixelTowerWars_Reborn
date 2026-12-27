package io.github.pako25.towerWars.domain.mode;

/**
 * Original TowerWars win condition: the last lane still alive wins. A single
 * remaining lane is already the winner; zero lanes is a failed/empty match.
 */
public record LastLaneStandingCondition() implements WinCondition {

    public static final LastLaneStandingCondition INSTANCE = new LastLaneStandingCondition();

    @Override
    public String id() {
        return "last_lane_standing";
    }

    @Override
    public boolean isMatchOver(int aliveTracks) {
        return aliveTracks <= 1;
    }
}
