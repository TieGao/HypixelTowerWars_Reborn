package io.github.pako25.towerWars.team;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests the pure party rules in PartyRules: party size limit, invite
 * permission and the ordering that keeps full parties on one lane.
 *
 * Pure Java, no Bukkit type is touched.
 */
class PartyRulesTest {

    private static Function<String, String> idsOf(Map<String, String> memberships) {
        return memberships::get;
    }

    // ---------------------------------------------------------------- maxPartySize

    @Test
    void maxPartySizeUsesEffectiveTeamSize() {
        // zero, one and negative values are clamped to the original team size 2
        assertEquals(2, PartyRules.maxPartySize(0));
        assertEquals(2, PartyRules.maxPartySize(1));
        assertEquals(2, PartyRules.maxPartySize(-4));
        assertEquals(2, PartyRules.maxPartySize(2));
        assertEquals(3, PartyRules.maxPartySize(3));
        assertEquals(4, PartyRules.maxPartySize(4));
        assertEquals(TeamRules.effectiveTeamSize(6), PartyRules.maxPartySize(6));
    }

    // ---------------------------------------------------------------- canInvite

    @Test
    void canInviteWhileBelowThePartyLimit() {
        assertTrue(PartyRules.canInvite(0, 2));
        assertTrue(PartyRules.canInvite(1, 2));
        assertFalse(PartyRules.canInvite(2, 2));
        assertFalse(PartyRules.canInvite(3, 2));
    }

    @Test
    void canInviteHonoursConfiguredTeamSizeAndClampsInvalidOnes() {
        assertTrue(PartyRules.canInvite(2, 3));
        assertFalse(PartyRules.canInvite(3, 3));
        assertTrue(PartyRules.canInvite(3, 4));
        assertFalse(PartyRules.canInvite(4, 4));
        // configured 1 (or less) still means a party of two
        assertTrue(PartyRules.canInvite(1, 1));
        assertFalse(PartyRules.canInvite(2, 1));
        assertFalse(PartyRules.canInvite(-1, 2));
    }

    // ---------------------------------------------------------------- orderForTeams

    @Test
    void fullPartiesComeFirstInOrderOfFirstAppearance() {
        // queue order: solo1, a1(P1), solo2, b1(P2), a2(P1), b2(P2)
        List<String> queue = List.of("solo1", "a1", "solo2", "b1", "a2", "b2");
        Map<String, String> parties = Map.of("a1", "P1", "a2", "P1", "b1", "P2", "b2", "P2");

        List<String> ordered = PartyRules.orderForTeams(queue, idsOf(parties), 2);

        // P1's first member appears before P2's first member -> P1 first.
        // Members keep their relative queue order; leftovers keep queue order.
        assertEquals(List.of("a1", "a2", "b1", "b2", "solo1", "solo2"), ordered);
    }

    @Test
    void membersOfOnePartyKeepTheirRelativeQueueOrder() {
        // p2 joined the queue before p1; the party still keeps that order.
        List<String> queue = List.of("p2", "solo", "p1");
        Map<String, String> parties = Map.of("p1", "P", "p2", "P");

        List<String> ordered = PartyRules.orderForTeams(queue, idsOf(parties), 2);

        assertEquals(List.of("p2", "p1", "solo"), ordered);
    }

    @Test
    void leftoversKeepTheirOriginalQueueOrder() {
        // team size 3: P1 has only two members and is not full, P2 is full.
        List<String> queue = List.of("x", "y", "z", "w", "v", "u", "t");
        Map<String, String> parties = Map.of("x", "P1", "z", "P1", "w", "P2", "v", "P2", "u", "P2");

        List<String> ordered = PartyRules.orderForTeams(queue, idsOf(parties), 3);

        assertEquals(List.of("w", "v", "u", "x", "y", "z", "t"), ordered);
    }

    @Test
    void queueWithoutPartiesIsUnchanged() {
        List<String> queue = List.of("a", "b", "c", "d");
        Map<String, String> noParties = Map.of();

        List<String> ordered = PartyRules.orderForTeams(queue, idsOf(noParties), 2);

        assertEquals(queue, ordered);
    }

    @Test
    void incompletePartiesDoNotMove() {
        // team size 3: the only party has 2 members, so nobody is reordered.
        List<String> queue = List.of("a", "solo", "c");
        Map<String, String> parties = Map.of("a", "P1", "c", "P1");

        List<String> ordered = PartyRules.orderForTeams(queue, idsOf(parties), 3);

        assertEquals(queue, ordered);
    }

    @Test
    void groupsLargerThanTeamSizeAreNotTreatedAsFullParties() {
        // P1 has 3 members but teams hold 2, so P1 is left in the leftover
        // group in queue order while the real full party P2 moves ahead.
        List<String> queue = List.of("a", "d", "b", "e", "c");
        Map<String, String> parties = Map.of("a", "P1", "b", "P1", "c", "P1", "d", "P2", "e", "P2");

        List<String> ordered = PartyRules.orderForTeams(queue, idsOf(parties), 2);

        assertEquals(List.of("d", "e", "a", "b", "c"), ordered);
    }

    @Test
    void nullPartyIdsMeanNoParty() {
        List<String> queue = List.of("a", "b", "c", "d");
        Map<String, String> parties = Map.of("a", "P1", "c", "P1");

        List<String> ordered = PartyRules.orderForTeams(queue, idsOf(parties), 2);

        assertEquals(List.of("a", "c", "b", "d"), ordered);
    }

    @Test
    void teamSizeBelowTwoReturnsTheOriginalOrder() {
        List<String> queue = List.of("a", "solo", "c");
        Map<String, String> parties = Map.of("a", "P1", "c", "P1");

        for (int teamSize : new int[]{1, 0, -1}) {
            List<String> ordered = PartyRules.orderForTeams(queue, idsOf(parties), teamSize);
            assertEquals(queue, ordered, "teamSize=" + teamSize);
            assertNotSame(queue, ordered, "teamSize=" + teamSize);
        }
    }

    @Test
    void soloTeamSizeNeverGroupsPlayersEvenWithTheSamePartyId() {
        List<String> queue = List.of("a", "b", "c");

        List<String> ordered = PartyRules.orderForTeams(queue, player -> "same-party", 1);

        assertEquals(queue, ordered);
    }

    @Test
    void orderForTeamsReturnsANewListAndDoesNotModifyItsInput() {
        List<String> queue = new ArrayList<>(List.of("solo", "a", "b"));
        List<String> snapshot = new ArrayList<>(queue);
        Map<String, String> parties = Map.of("a", "P1", "b", "P1");

        List<String> ordered = PartyRules.orderForTeams(queue, idsOf(parties), 2);

        assertEquals(List.of("a", "b", "solo"), ordered);
        assertEquals(snapshot, queue, "input list must not be modified");
        assertNotSame(queue, ordered);
        ordered.add("changed");
        assertEquals(snapshot, queue, "changing the result must not touch the input");
    }

    @Test
    void orderForTeamsNeverChangesThePlayerCountOrThePlayers() {
        List<String> queue = List.of("s1", "a1", "s2", "b1", "a2", "s3", "b2", "s4");
        Map<String, String> parties = Map.of("a1", "P1", "a2", "P1", "b1", "P2", "b2", "P2");

        List<String> ordered = PartyRules.orderForTeams(queue, idsOf(parties), 2);

        assertEquals(queue.size(), ordered.size());
        assertEquals(new HashSet<>(queue), new HashSet<>(ordered));
    }

    @Test
    void nullOrEmptyQueueAndNullPartyLookupAreHandled() {
        assertTrue(PartyRules.orderForTeams(null, idsOf(Map.of()), 2).isEmpty());
        assertTrue(PartyRules.orderForTeams(List.of(), idsOf(Map.of()), 2).isEmpty());

        List<String> queue = List.of("a", "b");
        List<String> ordered = PartyRules.orderForTeams(queue, null, 2);
        assertEquals(queue, ordered);
        assertNotSame(queue, ordered);
    }

    // ---------------------------------------------------------------- with TeamRules.partition

    @Test
    void partitionAfterOrderingPutsEveryFullPartyOnOneLane() {
        // Queue: solo1, a1(P1), solo2, b1(P2), a2(P1), b2(P2)
        List<String> queue = List.of("solo1", "a1", "solo2", "b1", "a2", "b2");
        Map<String, String> parties = Map.of("a1", "P1", "a2", "P1", "b1", "P2", "b2", "P2");

        List<String> ordered = PartyRules.orderForTeams(queue, idsOf(parties), 2);
        List<List<String>> teams = TeamRules.partition(ordered, TeamMode.TEAM, 2);

        assertEquals(3, teams.size());
        assertEquals(List.of("a1", "a2"), teams.get(0));
        assertEquals(List.of("b1", "b2"), teams.get(1));
        assertEquals(List.of("solo1", "solo2"), teams.get(2));
    }

    @Test
    void partitionAfterOrderingKeepsTriplesTogetherWithTeamSizeThree() {
        // P1 = a, c, g (full); P2 = d, e, f (full); b, h, i are solo.
        List<String> queue = List.of("a", "b", "c", "d", "e", "f", "g", "h", "i");
        Map<String, String> parties = Map.of(
                "a", "P1", "c", "P1", "g", "P1",
                "d", "P2", "e", "P2", "f", "P2");

        List<String> ordered = PartyRules.orderForTeams(queue, idsOf(parties), 3);
        List<List<String>> teams = TeamRules.partition(ordered, TeamMode.TEAM, 3);

        assertEquals(List.of("a", "c", "g"), ordered.subList(0, 3));
        assertEquals(List.of("d", "e", "f"), ordered.subList(3, 6));
        assertEquals(3, teams.size());
        assertEquals(List.of("a", "c", "g"), teams.get(0));
        assertEquals(List.of("d", "e", "f"), teams.get(1));
        assertEquals(List.of("b", "h", "i"), teams.get(2));
    }

    @Test
    void soloPartitionAfterOrderingIsStillOnePlayerPerLane() {
        List<String> queue = List.of("solo1", "a1", "solo2", "a2");
        Map<String, String> parties = Map.of("a1", "P1", "a2", "P1");

        // teamSize 1 is the solo case: orderForTeams returns the queue as-is.
        List<String> ordered = PartyRules.orderForTeams(queue, idsOf(parties), 1);
        List<List<String>> teams = TeamRules.partition(ordered, TeamMode.SOLO, 2);

        assertEquals(queue, ordered);
        assertEquals(4, teams.size());
        assertEquals(List.of("solo1"), teams.get(0));
        assertEquals(List.of("a1"), teams.get(1));
        assertEquals(List.of("solo2"), teams.get(2));
        assertEquals(List.of("a2"), teams.get(3));
    }
}
