package io.github.pako25.towerWars.domain.mode;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Pure-JVM tests for the documented champion tie-break order:
 * round wins -> most recent round winner -> remaining lives -> arena lane order.
 */
class RoundOutcomeRulesTest {

    private static final UUID A = UUID.fromString("00000000-0000-0000-0000-00000000000a");
    private static final UUID B = UUID.fromString("00000000-0000-0000-0000-00000000000b");
    private static final UUID C = UUID.fromString("00000000-0000-0000-0000-00000000000c");
    private static final UUID ABSENT = UUID.fromString("00000000-0000-0000-0000-00000000000d");

    private static RoundOutcomeRules.Standing standing(UUID lane, int wins, int lives) {
        return new RoundOutcomeRules.Standing(lane, wins, lives);
    }

    @Test
    void mostRoundWinsWinsEvenIfAnotherLaneWonTheLastRound() {
        List<RoundOutcomeRules.Standing> standings = List.of(
                standing(A, 2, 0), standing(B, 1, 30), standing(C, 0, 12));

        assertEquals(A, RoundOutcomeRules.champion(standings, B));
    }

    @Test
    void tieIsBrokenByTheMostRecentRoundWinnerBeforeRemainingLives() {
        List<RoundOutcomeRules.Standing> standings = List.of(
                standing(A, 1, 30), standing(B, 1, 1), standing(C, 1, 0));

        assertEquals(B, RoundOutcomeRules.champion(standings, B));
    }

    @Test
    void tieWithoutAnEligibleLastWinnerIsBrokenByRemainingLives() {
        List<RoundOutcomeRules.Standing> standings = List.of(
                standing(A, 1, 5), standing(B, 1, 9), standing(C, 1, 9));

        // The most recent winner is not among the eligible lanes (e.g. forfeited).
        assertEquals(B, RoundOutcomeRules.champion(standings, ABSENT));
    }

    @Test
    void equalWinsAndLivesFallBackToArenaLaneOrder() {
        List<RoundOutcomeRules.Standing> standings = List.of(
                standing(A, 1, 9), standing(B, 1, 9), standing(C, 1, 9));

        assertEquals(A, RoundOutcomeRules.champion(standings, null));
        // The supplied list order is the arena lane order.
        assertEquals(B, RoundOutcomeRules.champion(List.of(standings.get(1), standings.get(0)), null));
    }

    @Test
    void emptyStandingsAndZeroWinsHaveNoChampion() {
        assertNull(RoundOutcomeRules.champion(null, A));
        assertNull(RoundOutcomeRules.champion(List.of(), A));
        assertNull(RoundOutcomeRules.champion(List.of(standing(A, 0, 30), standing(B, 0, 1)), A));
    }

    @Test
    void negativeRoundWinsAreClampedToZero() {
        RoundOutcomeRules.Standing negative = standing(A, -5, 10);
        assertEquals(0, negative.roundWins());
        assertNull(RoundOutcomeRules.champion(List.of(negative), null));
        assertThrows(NullPointerException.class, () -> new RoundOutcomeRules.Standing(null, 1, 1));
    }
}
