package io.github.pako25.towerWars.domain.match;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

class TeamOfflineRulesTest {

    @Test
    void sharedDeadlineUsesServerTicks() {
        assertEquals(6_000L, TeamOfflineRules.sharedExpiryTick(0L, 6_000L));
        assertEquals(6_200L, TeamOfflineRules.sharedExpiryTick(200L, 6_000L));
        assertEquals(6_200L, TeamOfflineRules.sharedExpiryTick(200L, 6_000L));
        assertEquals(200L, TeamOfflineRules.sharedExpiryTick(200L, -1L));
    }

    @Test
    void earliestOfflineTickIgnoresNullsAndEmptyInput() {
        assertNull(TeamOfflineRules.earliestOfflineTick(null));
        assertNull(TeamOfflineRules.earliestOfflineTick(List.of()));
        assertNull(TeamOfflineRules.earliestOfflineTick(Arrays.asList(null, null)));
        assertEquals(100L, TeamOfflineRules.earliestOfflineTick(Arrays.asList(300L, null, 100L, 200L)));
    }

    @Test
    void staggeredTeamDisconnectsShareOneDeadline() {
        long firstOfflineTick = 1_000L;
        long grace = 6_000L; // 5 minutes
        long sharedExpiry = TeamOfflineRules.sharedExpiryTick(firstOfflineTick, grace);
        // Second teammate disconnects 200 ticks (10s) later; their standalone
        // deadline would be 7200, but the lane must use the earlier 7000.
        assertEquals(7_200L, TeamOfflineRules.sharedExpiryTick(1_200L, grace));
        assertEquals(7_000L, TeamOfflineRules.sharedExpiryTick(
                TeamOfflineRules.earliestOfflineTick(List.of(firstOfflineTick, 1_200L)), grace));
        assertTrue(TeamOfflineRules.shouldExpireLane(sharedExpiry, sharedExpiry));
        assertFalse(TeamOfflineRules.shouldExpireLane(sharedExpiry - 1L, sharedExpiry));
        assertTrue(TeamOfflineRules.shouldExpireLane(1_200L + grace, sharedExpiry));
    }

    @Test
    void laneProtectionRequiresAllMembersOfflineAndGraceEnabled() {
        assertTrue(TeamOfflineRules.shouldProtectLane(true, 0, 2, true));
        assertFalse(TeamOfflineRules.shouldProtectLane(true, 1, 2, true));
        assertFalse(TeamOfflineRules.shouldProtectLane(true, 0, 2, false));
        assertFalse(TeamOfflineRules.shouldProtectLane(false, 0, 2, true));
        assertFalse(TeamOfflineRules.shouldProtectLane(true, 0, 0, true));
    }

    @Test
    void remainingSecondsUsesTickRounding() {
        assertEquals(0, TeamOfflineRules.remainingSeconds(6_000L, 6_000L));
        assertEquals(1, TeamOfflineRules.remainingSeconds(5_981L, 6_000L));
        assertEquals(2, TeamOfflineRules.remainingSeconds(5_961L, 6_000L));
        assertEquals(300, TeamOfflineRules.remainingSeconds(0L, 6_000L));
    }

    @Test
    void partySeatPreservationFollowsGraceState() {
        assertTrue(TeamOfflineRules.shouldPreservePartySeat(true));
        assertFalse(TeamOfflineRules.shouldPreservePartySeat(false));
    }
}
