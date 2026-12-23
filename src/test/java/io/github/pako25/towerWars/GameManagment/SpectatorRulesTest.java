package io.github.pako25.towerWars.GameManagment;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pure-Java tests for the post-elimination spectator eligibility rule.
 */
class SpectatorRulesTest {

    @Test
    void firstEliminationsInAMultiplayerMatchBecomeSpectators() {
        // 6 lanes -> 5 others left, then 4 others, then 2 others: all keep playing.
        assertTrue(SpectatorRules.shouldSpectate(5, false, false));
        assertTrue(SpectatorRules.shouldSpectate(3, false, false));
        assertTrue(SpectatorRules.shouldSpectate(2, false, false));
    }

    @Test
    void finalTwoEliminationDoesNotSpectate() {
        // Only the winner's lane is left, so the match ends immediately and the
        // eliminated player returns to the lobby like the winner.
        assertFalse(SpectatorRules.shouldSpectate(1, false, false));
    }

    @Test
    void singlePlayerAndEmptyLobbyDoNotSpectate() {
        assertFalse(SpectatorRules.shouldSpectate(0, false, false));
        assertFalse(SpectatorRules.shouldSpectate(-1, false, false));
    }

    @Test
    void matchEndingOrCancelledNeverEntersSpectatorMode() {
        assertFalse(SpectatorRules.shouldSpectate(4, true, false));
        assertFalse(SpectatorRules.shouldSpectate(4, false, true));
        assertFalse(SpectatorRules.shouldSpectate(4, true, true));
    }
}
