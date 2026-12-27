package io.github.pako25.towerWars.domain.mode;

import io.github.pako25.towerWars.team.TeamMode;
import io.github.pako25.towerWars.team.TeamRules;

import java.util.Objects;

/** Queue policy backed by the existing {@link TeamRules} solo/team rules. */
public record TeamQueuePolicy(TeamMode mode, int configuredTeamSize) implements QueuePolicy {

    public TeamQueuePolicy {
        mode = mode == null ? TeamMode.SOLO : mode;
    }

    @Override
    public boolean isStartable(int playerCount, int minPlayers) {
        return TeamRules.isStartable(playerCount, mode, configuredTeamSize, minPlayers);
    }

    @Override
    public boolean isFull(int playerCount, int lanes) {
        return TeamRules.isFull(playerCount, lanes, mode, configuredTeamSize);
    }

    @Override
    public boolean canForceStart(int playerCount, int minPlayers, boolean requiresMinPlayers) {
        return TeamRules.canForceStart(playerCount, mode, configuredTeamSize, minPlayers, requiresMinPlayers);
    }
}
