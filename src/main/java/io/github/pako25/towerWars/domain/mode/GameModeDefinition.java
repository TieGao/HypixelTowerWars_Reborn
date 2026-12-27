package io.github.pako25.towerWars.domain.mode;

import io.github.pako25.towerWars.team.TeamMode;
import io.github.pako25.towerWars.team.TeamRules;

import java.util.Objects;

/**
 * Composable definition of one playable mode.
 *
 * <p>A new mode is a combination of queue, team-allocation, win-condition,
 * round and ruleset policies; the game loop should ask these policies instead
 * of branching on {@code TeamMode}. The built-in SOLO/TEAM definitions keep
 * the original single-round, last-lane-standing behaviour.</p>
 */
public record GameModeDefinition(String id,
                                 TeamMode mode,
                                 int teamSize,
                                 int lanes,
                                 QueuePolicy queuePolicy,
                                 TeamAllocator teamAllocator,
                                 WinCondition winCondition,
                                 RoundPolicy roundPolicy,
                                 RulesetPolicy rulesetPolicy) {

    public GameModeDefinition {
        if (id == null || id.isBlank()) throw new IllegalArgumentException("id must not be blank");
        mode = mode == null ? TeamMode.SOLO : mode;
        teamSize = mode == TeamMode.TEAM ? TeamRules.effectiveTeamSize(teamSize) : 1;
        if (lanes < 0) throw new IllegalArgumentException("lanes must be >= 0");
        Objects.requireNonNull(queuePolicy, "queuePolicy");
        Objects.requireNonNull(teamAllocator, "teamAllocator");
        Objects.requireNonNull(winCondition, "winCondition");
        Objects.requireNonNull(roundPolicy, "roundPolicy");
        Objects.requireNonNull(rulesetPolicy, "rulesetPolicy");
    }

    public static GameModeDefinition builtin(TeamMode mode, int configuredTeamSize, int lanes,
                                              RulesetPolicy rulesetPolicy) {
        TeamMode resolved = mode == null ? TeamMode.SOLO : mode;
        int effectiveTeamSize = resolved == TeamMode.TEAM
                ? TeamRules.effectiveTeamSize(configuredTeamSize) : 1;
        String id = resolved.key() + "_" + effectiveTeamSize + "x" + Math.max(0, lanes);
        return new GameModeDefinition(
                id,
                resolved,
                effectiveTeamSize,
                Math.max(0, lanes),
                new TeamQueuePolicy(resolved, effectiveTeamSize),
                new TeamModeAllocator(resolved, effectiveTeamSize),
                LastLaneStandingCondition.INSTANCE,
                SingleRoundPolicy.INSTANCE,
                rulesetPolicy == null ? ConfigurableRuleset.official04() : rulesetPolicy);
    }

    public boolean isTeamMode() {
        return mode == TeamMode.TEAM;
    }
}
