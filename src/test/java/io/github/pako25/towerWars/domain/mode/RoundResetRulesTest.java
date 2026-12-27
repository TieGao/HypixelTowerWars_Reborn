package io.github.pako25.towerWars.domain.mode;

import io.github.pako25.towerWars.team.TeamMode;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pure-JVM tests for the numeric/decision helpers of the between-round reset.
 */
class RoundResetRulesTest {

    @Test
    void initialLivesRestoresTheConfiguredValueAndNeverDropsBelowOne() {
        assertEquals(30, RoundResetRules.initialLives(30));
        assertEquals(1, RoundResetRules.initialLives(1));
        assertEquals(1, RoundResetRules.initialLives(0));
        assertEquals(1, RoundResetRules.initialLives(-7));
    }

    @Test
    void firstIncomeDelayIsClampedToZero() {
        assertEquals(0, RoundResetRules.firstIncomeDelaySeconds(-1));
        assertEquals(0, RoundResetRules.firstIncomeDelaySeconds(0));
        assertEquals(5, RoundResetRules.firstIncomeDelaySeconds(5));
    }

    @Test
    void roundNumberAdvancesAndStaysWithinTheConfiguredCount() {
        assertEquals(2, RoundResetRules.nextRoundNumber(1, 3));
        assertEquals(3, RoundResetRules.nextRoundNumber(2, 3));
        assertEquals(3, RoundResetRules.nextRoundNumber(3, 3));
        assertEquals(1, RoundResetRules.nextRoundNumber(1, 1));
    }

    @Test
    void multiRoundContinuesUntilTheConfiguredRoundsAreCompletedOrNoLaneIsLeft() {
        RoundPolicy threeRounds = new FixedRoundsPolicy(3);

        assertTrue(RoundResetRules.shouldStartNextRound(threeRounds, 1, 1));
        assertTrue(RoundResetRules.shouldStartNextRound(threeRounds, 2, 1));
        assertFalse(RoundResetRules.shouldStartNextRound(threeRounds, 3, 1));
        assertFalse(RoundResetRules.shouldStartNextRound(threeRounds, 1, 0));
        assertFalse(RoundResetRules.shouldStartNextRound(threeRounds, 2, 0));
        // A round is only continued once it is actually over (more than one lane alive).
        assertFalse(RoundResetRules.shouldStartNextRound(threeRounds, 1, 2));
    }

    @Test
    void singleRoundNeverStartsAnotherRound() {
        RoundPolicy single = SingleRoundPolicy.INSTANCE;

        assertFalse(RoundResetRules.shouldStartNextRound(single, 1, 1));
        assertFalse(RoundResetRules.shouldStartNextRound(single, 1, 0));
        assertFalse(RoundResetRules.shouldStartNextRound(single, 0, 2));
        assertFalse(RoundResetRules.shouldStartNextRound(null, 1, 1));
    }

    @Test
    void builtinModeDefinitionDrivesTheContinuationDecision() {
        RoundPolicy single = GameModeDefinition.builtin(TeamMode.SOLO, 1, 6, 1, null).roundPolicy();
        RoundPolicy bestOfThree = GameModeDefinition.builtin(TeamMode.TEAM, 2, 6, 3, null).roundPolicy();

        assertTrue(RoundResetRules.shouldStartNextRound(bestOfThree, 1, 1));
        assertTrue(RoundResetRules.shouldStartNextRound(bestOfThree, 2, 1));
        assertFalse(RoundResetRules.shouldStartNextRound(bestOfThree, 3, 1));
        assertFalse(RoundResetRules.shouldStartNextRound(single, 1, 1));
    }

    @Test
    void threeRoundMatchSimulationContinuesTwiceThenCrownsLastRoundWinnerOnTie() {
        RoundPolicy policy = new FixedRoundsPolicy(3);
        UUID a = UUID.fromString("00000000-0000-0000-0000-00000000000a");
        UUID b = UUID.fromString("00000000-0000-0000-0000-00000000000b");
        UUID c = UUID.fromString("00000000-0000-0000-0000-00000000000c");
        RoundScoreboard board = new RoundScoreboard();
        board.registerLane(a);
        board.registerLane(b);
        board.registerLane(c);

        // Each round: 3 lanes, two are eliminated in order (array[0], array[1]);
        // the last element of each row is the sole survivor / round winner.
        UUID[][] rounds = {
                {c, b, a}, // C then B eliminated -> A wins round 1
                {a, c, b}, // A then C eliminated -> B wins round 2
                {a, b, c}  // A then B eliminated -> C wins round 3
        };
        int roundsCompleted = 0;
        for (int round = 0; round < rounds.length; round++) {
            int alive = rounds[round].length;
            for (int eliminated = 0; eliminated < rounds[round].length - 1; eliminated++) {
                alive--;
                if (policy.isRoundOver(alive)) break;
            }
            assertEquals(1, alive, "round " + (round + 1) + " should end with one lane left");
            assertTrue(policy.isRoundOver(alive));
            UUID winner = rounds[round][rounds[round].length - 1];
            roundsCompleted++;
            board.recordRound(winner);
            boolean continues = RoundResetRules.shouldStartNextRound(policy, roundsCompleted, alive);
            assertEquals(round < rounds.length - 1, continues,
                    "round " + (round + 1) + " continuation");
        }

        // 1-1-1 tie: no more rounds; the most recent round winner C is champion.
        assertEquals(3, roundsCompleted);
        assertEquals(c, board.lastRoundWinner());
        assertEquals(1, board.winsOf(a));
        assertEquals(1, board.winsOf(b));
        assertEquals(1, board.winsOf(c));
        assertEquals(c, board.champion(List.of(a, b, c), id -> id.equals(c) ? 12 : 0));
    }
}
