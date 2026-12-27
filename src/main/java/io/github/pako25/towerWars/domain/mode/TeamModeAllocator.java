package io.github.pako25.towerWars.domain.mode;

import io.github.pako25.towerWars.team.TeamMode;
import io.github.pako25.towerWars.team.TeamRules;

import java.util.List;

/** Default allocator: singleton lanes in solo, fixed-size groups in team mode. */
public record TeamModeAllocator(TeamMode mode, int configuredTeamSize) implements TeamAllocator {

    public TeamModeAllocator {
        mode = mode == null ? TeamMode.SOLO : mode;
    }

    @Override
    public <T> List<List<T>> allocate(List<T> players) {
        return TeamRules.partition(players, mode, configuredTeamSize);
    }
}
