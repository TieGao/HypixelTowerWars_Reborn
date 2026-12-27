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
        return builtin(mode, configuredTeamSize, lanes, 1, rulesetPolicy);
    }

    /**
     * Built-in composition with an explicit round count. {@code rounds <= 1}
     * keeps the original {@link SingleRoundPolicy}; {@code rounds > 1} plays
     * exactly that many rounds via {@link FixedRoundsPolicy}. The configured
     * {@code settings.yml -> game.rounds} value is validated to 1..9 before it
     * reaches this factory.
     */
    public static GameModeDefinition builtin(TeamMode mode, int configuredTeamSize, int lanes,
                                              int rounds, RulesetPolicy rulesetPolicy) {
        TeamMode resolved = mode == null ? TeamMode.SOLO : mode;
        int effectiveTeamSize = resolved == TeamMode.TEAM
                ? TeamRules.effectiveTeamSize(configuredTeamSize) : 1;
        String id = resolved.key() + "_" + effectiveTeamSize + "x" + Math.max(0, lanes);
        RoundPolicy roundPolicy = rounds > 1
                ? new FixedRoundsPolicy(rounds)
                : SingleRoundPolicy.INSTANCE;
        return new GameModeDefinition(
                id,
                resolved,
                effectiveTeamSize,
                Math.max(0, lanes),
                new TeamQueuePolicy(resolved, effectiveTeamSize),
                new TeamModeAllocator(resolved, effectiveTeamSize),
                LastLaneStandingCondition.INSTANCE,
                roundPolicy,
                rulesetPolicy == null ? ConfigurableRuleset.official04() : rulesetPolicy);
    }

    public boolean isTeamMode() {
        return mode == TeamMode.TEAM;
    }
}
