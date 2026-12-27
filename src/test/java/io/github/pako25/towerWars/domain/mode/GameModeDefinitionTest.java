package io.github.pako25.towerWars.domain.mode;

import io.github.pako25.towerWars.team.TeamMode;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class GameModeDefinitionTest {

    @Test
    void builtinTeamDefinitionKeepsOriginalQueueAndPairingRules() {
        GameModeDefinition mode = GameModeDefinition.builtin(TeamMode.TEAM, 2, 6, ConfigurableRuleset.official04());

        assertEquals("team_2x6", mode.id());
        assertEquals(2, mode.teamSize());
        assertTrue(mode.isTeamMode());
        assertTrue(mode.queuePolicy().isStartable(2, 1));
        assertFalse(mode.queuePolicy().isStartable(3, 1));
        assertTrue(mode.queuePolicy().isFull(12, 6));
        assertFalse(mode.queuePolicy().isFull(11, 6));
        assertEquals(List.of(List.of("a", "b"), List.of("c", "d")),
                mode.teamAllocator().allocate(List.of("a", "b", "c", "d")));
    }

    @Test
    void builtinSoloDefinitionUsesSingletonLanes() {
        GameModeDefinition mode = GameModeDefinition.builtin(TeamMode.SOLO, 99, 6, null);

        assertEquals("solo_1x6", mode.id());
        assertEquals(1, mode.teamSize());
        assertEquals(List.of(List.of("a"), List.of("b"), List.of("c")),
                mode.teamAllocator().allocate(List.of("a", "b", "c")));
        assertTrue(mode.queuePolicy().isStartable(1, 1));
        assertTrue(mode.queuePolicy().canForceStart(1, 2, false));
        assertFalse(mode.queuePolicy().canForceStart(1, 2, true));
    }

    @Test
    void official04PresetCarriesTheDocumentedRulesetFlags() {
        RulesetPolicy ruleset = ConfigurableRuleset.official04();
        assertFalse(ruleset.powerCreepEnabled());
        assertEquals(1.0, ruleset.powerCreepMultiplier());
        assertTrue(ruleset.sharedStock());
        assertTrue(ruleset.stealLifeIncomeCompensation());
        assertEquals("v0_4", ruleset.id());

        RulesetPolicy legacy = ConfigurableRuleset.legacy03(1.125);
        assertTrue(legacy.powerCreepEnabled());
        assertFalse(legacy.sharedStock());
        assertFalse(legacy.stealLifeIncomeCompensation());
    }

    @Test
    void roundPoliciesSeparateRoundEndFromMatchEnd() {
        RoundPolicy single = SingleRoundPolicy.INSTANCE;
        assertTrue(single.isRoundOver(1));
        assertFalse(single.isRoundOver(2));
        assertTrue(single.isMatchOver(1, 1));
        assertFalse(single.isMatchOver(0, 2));

        RoundPolicy bestOfThree = new FixedRoundsPolicy(3);
        assertEquals(3, bestOfThree.totalRounds());
        assertTrue(bestOfThree.isRoundOver(1));
        assertFalse(bestOfThree.isRoundOver(2));
        assertFalse(bestOfThree.isMatchOver(2, 1));
        assertTrue(bestOfThree.isMatchOver(3, 1));
        assertTrue(bestOfThree.isMatchOver(1, 0));
        assertThrows(IllegalArgumentException.class, () -> new FixedRoundsPolicy(0));
    }

    @Test
    void builtinMultiRoundSelectsFixedRoundsPolicyWhileDefaultStaysSingleRound() {
        // Existing 4-argument factory is untouched: single round, original behaviour.
        GameModeDefinition legacy = GameModeDefinition.builtin(
                TeamMode.TEAM, 2, 6, ConfigurableRuleset.official04());
        assertSame(SingleRoundPolicy.INSTANCE, legacy.roundPolicy());
        assertEquals(1, legacy.roundPolicy().totalRounds());

        GameModeDefinition oneRound = GameModeDefinition.builtin(TeamMode.SOLO, 1, 6, 1, null);
        assertSame(SingleRoundPolicy.INSTANCE, oneRound.roundPolicy());
        assertEquals("solo_1x6", oneRound.id());
        assertEquals(1, oneRound.roundPolicy().totalRounds());
        assertTrue(oneRound.roundPolicy().isRoundOver(1));
        assertTrue(oneRound.roundPolicy().isMatchOver(1, 1));
        assertFalse(oneRound.roundPolicy().isMatchOver(0, 2));

        GameModeDefinition bestOfThree = GameModeDefinition.builtin(
                TeamMode.TEAM, 2, 6, 3, ConfigurableRuleset.official04());
        assertEquals("team_2x6", bestOfThree.id());
        assertEquals(2, bestOfThree.teamSize());
        assertEquals("fixed_rounds_3", bestOfThree.roundPolicy().id());
        assertEquals(3, bestOfThree.roundPolicy().totalRounds());
        assertTrue(bestOfThree.roundPolicy().isRoundOver(1));
        assertFalse(bestOfThree.roundPolicy().isRoundOver(2));
        assertTrue(bestOfThree.roundPolicy().isRoundOver(0));
        assertFalse(bestOfThree.roundPolicy().isMatchOver(0, 2));
        assertFalse(bestOfThree.roundPolicy().isMatchOver(2, 1));
        assertTrue(bestOfThree.roundPolicy().isMatchOver(2, 0));
        assertTrue(bestOfThree.roundPolicy().isMatchOver(3, 1));
        assertTrue(bestOfThree.roundPolicy().isMatchOver(1, 0));

        // Defensive fallback: a non-positive round count keeps the legacy policy.
        assertSame(SingleRoundPolicy.INSTANCE,
                GameModeDefinition.builtin(TeamMode.SOLO, 1, 6, 0, null).roundPolicy());
    }

    @Test
    void winConditionAndRulesetRejectInvalidInputs() {
        assertTrue(LastLaneStandingCondition.INSTANCE.isMatchOver(1));
        assertTrue(LastLaneStandingCondition.INSTANCE.isMatchOver(0));
        assertFalse(LastLaneStandingCondition.INSTANCE.isMatchOver(2));
        assertThrows(IllegalArgumentException.class,
                () -> new ConfigurableRuleset("bad", true, Double.NaN, false, false));
        assertThrows(IllegalArgumentException.class,
                () -> new ConfigurableRuleset("bad", true, -1.0, false, false));
        // builtin() is a defensive factory: negative lanes are clamped to zero.
        assertEquals(0, GameModeDefinition.builtin(TeamMode.SOLO, 1, -1, null).lanes());
    }
}
