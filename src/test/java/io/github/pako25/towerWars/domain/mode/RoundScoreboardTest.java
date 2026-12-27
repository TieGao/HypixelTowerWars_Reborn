package io.github.pako25.towerWars.domain.mode;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Pure-JVM tests for the multi-round win ledger and its champion selection.
 */
class RoundScoreboardTest {

    private static final UUID RED = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID BLUE = UUID.fromString("00000000-0000-0000-0000-000000000002");
    private static final UUID GREEN = UUID.fromString("00000000-0000-0000-0000-000000000003");

    @Test
    void ledgerKeepsLaneOrderAndCountsWinsAndCompletedRounds() {
        RoundScoreboard board = new RoundScoreboard();
        board.registerLane(RED);
        board.registerLane(BLUE);
        board.registerLane(GREEN);
        board.registerLane(RED); // duplicate is ignored
        board.registerLane(null); // null is ignored

        assertEquals(List.of(RED, BLUE, GREEN), board.lanes());
        assertEquals(0, board.roundsCompleted());
        assertEquals(0, board.winsOf(RED));
        assertEquals(0, board.winsOf(UUID.randomUUID()));
        assertEquals(0, board.winsOf(null));
        assertNull(board.lastRoundWinner());

        board.recordRound(RED);
        board.recordRound(BLUE);
        board.recordRound(RED);

        assertEquals(3, board.roundsCompleted());
        assertEquals(2, board.winsOf(RED));
        assertEquals(1, board.winsOf(BLUE));
        assertEquals(0, board.winsOf(GREEN));
        assertEquals(RED, board.lastRoundWinner());
        assertEquals(List.of(RED, BLUE, GREEN), board.lanes());
        assertEquals(2, board.wins().get(RED));
        assertEquals(1, board.wins().get(BLUE));
        assertEquals(0, board.wins().get(GREEN));
    }

    @Test
    void nullWinnerStillCompletesTheRoundAndKeepsTheMostRecentWinner() {
        RoundScoreboard board = new RoundScoreboard();
        board.registerLane(RED);
        board.registerLane(BLUE);
        board.recordRound(RED);

        board.recordRound(null);

        assertEquals(2, board.roundsCompleted());
        assertEquals(1, board.winsOf(RED));
        assertEquals(0, board.winsOf(BLUE));
        assertEquals(RED, board.lastRoundWinner());
    }

    @Test
    void recordingAnUnknownWinnerRegistersItAndViewsAreReadOnly() {
        RoundScoreboard board = new RoundScoreboard();
        board.recordRound(GREEN);

        assertEquals(List.of(GREEN), board.lanes());
        assertEquals(1, board.winsOf(GREEN));
        assertThrows(UnsupportedOperationException.class, () -> board.lanes().add(RED));
        assertThrows(UnsupportedOperationException.class, () -> board.wins().put(RED, 1));
    }

    @Test
    void championIsTheEligibleLaneWithTheMostRoundWins() {
        RoundScoreboard board = new RoundScoreboard();
        board.registerLane(RED);
        board.registerLane(BLUE);
        board.registerLane(GREEN);
        board.recordRound(RED);
        board.recordRound(RED);
        board.recordRound(BLUE); // BLUE wins the last round but RED has more round wins

        assertEquals(RED, board.champion(List.of(RED, BLUE, GREEN), id -> 0));
    }

    @Test
    void championFallsBackToLastRoundWinnerThenLivesThenLaneOrder() {
        RoundScoreboard board = new RoundScoreboard();
        board.registerLane(RED);
        board.registerLane(BLUE);
        board.registerLane(GREEN);
        board.recordRound(RED);
        board.recordRound(BLUE);
        board.recordRound(GREEN);

        // 1-1-1: GREEN won the most recent round, so it wins even with fewer lives.
        assertEquals(GREEN, board.champion(List.of(RED, BLUE, GREEN),
                id -> id.equals(GREEN) ? 1 : 99));

        // The most recent winner is no longer eligible (forfeited): remaining
        // lives break the RED/BLUE tie.
        assertEquals(RED, board.champion(List.of(RED, BLUE), id -> id.equals(RED) ? 10 : 5));

        // Equal lives: the earliest lane in arena lane order wins.
        assertEquals(RED, board.champion(List.of(RED, BLUE), id -> 7));
        assertEquals(BLUE, board.champion(List.of(BLUE, RED), id -> 7));
    }

    @Test
    void noChampionWithoutEligibleLanesOrAnyRoundWin() {
        RoundScoreboard board = new RoundScoreboard();
        board.registerLane(RED);

        assertNull(board.champion(null, id -> 10));
        assertNull(board.champion(List.of(), id -> 10));
        assertNull(board.champion(List.of(RED), id -> 10), "0 round wins cannot crown a champion");

        board.recordRound(null);
        assertNull(board.champion(List.of(RED), id -> 10));
    }
}
