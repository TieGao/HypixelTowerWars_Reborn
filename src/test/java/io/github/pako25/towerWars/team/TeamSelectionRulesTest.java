package io.github.pako25.towerWars.team;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TeamSelectionRulesTest {

    @Test
    void explicitWoolSelectionsAreKeptOnTheirLanes() {
        List<String> players = List.of("a", "b", "c", "d");
        Map<String, Integer> choices = Map.of("a", 2, "b", 0, "c", 2, "d", 1);

        List<List<String>> teams = TeamSelectionRules.finalizeAssignments(
                3, 2, players, choices::get, p -> List.of());

        assertEquals(List.of("b"), teams.get(0));
        assertEquals(List.of("d"), teams.get(1));
        assertEquals(List.of("a", "c"), teams.get(2));
    }

    @Test
    void unselectedPlayersFillTheFirstLanesWithRoom() {
        List<String> players = List.of("a", "b", "c", "d", "e");
        List<List<String>> teams = TeamSelectionRules.finalizeAssignments(
                3, 2, players, p -> null, p -> List.of());

        assertEquals(List.of("a", "b"), teams.get(0));
        assertEquals(List.of("c", "d"), teams.get(1));
        assertEquals(List.of("e"), teams.get(2));
    }

    @Test
    void invalidOrFullExplicitLaneFallsBackToAutoPlacement() {
        List<String> players = List.of("a", "b", "c", "d");
        Map<String, Integer> choices = Map.of("a", 0, "b", 0, "c", 0, "d", 99);
        List<List<String>> teams = TeamSelectionRules.finalizeAssignments(
                2, 2, players, choices::get, p -> List.of());

        assertEquals(List.of("a", "b"), teams.get(0));
        assertEquals(List.of("c", "d"), teams.get(1));
    }

    @Test
    void partyMembersStayTogetherWhenOneLaneFitsThem() {
        List<String> players = List.of("solo", "a", "b", "c", "d");
        Map<String, Integer> choices = Map.of("solo", 0);
        List<List<String>> teams = TeamSelectionRules.finalizeAssignments(
                3, 2, players, choices::get,
                p -> List.of("a", "b").contains(p) ? List.of("a", "b") : List.of());

        assertEquals(List.of("solo", "c"), teams.get(0));
        assertEquals(List.of("a", "b"), teams.get(1));
        assertEquals(List.of("d"), teams.get(2));
    }

    @Test
    void unassignedPartyIsNotSplitWhenThereIsRoomForBoth() {
        List<String> players = List.of("a", "b", "c");
        List<List<String>> teams = TeamSelectionRules.finalizeAssignments(
                2, 2, players, p -> null,
                p -> "a".equals(p) || "b".equals(p) ? List.of("a", "b") : List.of());

        assertEquals(List.of("a", "b"), teams.get(0));
        assertEquals(List.of("c"), teams.get(1));
    }

    @Test
    void partyJoinsAMemberSelectionWhenThereIsRoom() {
        List<String> players = List.of("a", "b", "c", "d");
        Map<String, Integer> choices = Map.of("a", 1);
        List<List<String>> teams = TeamSelectionRules.finalizeAssignments(
                2, 2, players, choices::get,
                p -> "a".equals(p) || "b".equals(p) ? List.of("a", "b") : List.of());

        assertEquals(List.of("c", "d"), teams.get(0));
        assertEquals(List.of("a", "b"), teams.get(1));
    }

    @Test
    void conflictingPartySelectionsAreRespectedAndOnlyFreeMembersAreGrouped() {
        List<String> players = List.of("a", "b", "c", "d");
        Map<String, Integer> choices = Map.of("a", 0, "b", 1);
        List<List<String>> teams = TeamSelectionRules.finalizeAssignments(
                2, 2, players, choices::get,
                p -> "a".equals(p) || "b".equals(p) ? List.of("a", "b") : List.of());

        assertEquals(List.of("a", "c"), teams.get(0));
        assertEquals(List.of("b", "d"), teams.get(1));
        assertEquals(4, teams.stream().mapToInt(List::size).sum());
    }

    @Test
    void soloHasCapacityOnePerColour() {
        List<String> players = List.of("a", "b", "c");
        Map<String, Integer> choices = Map.of("a", 2, "b", 2);
        List<List<String>> teams = TeamSelectionRules.finalizeAssignments(
                4, 1, players, choices::get, p -> List.of());

        assertEquals(List.of("b"), teams.get(0));
        assertEquals(List.of("c"), teams.get(1));
        assertEquals(List.of("a"), teams.get(2));
        assertTrue(teams.get(3).isEmpty());
    }

    @Test
    void everyPlayerIsAssignedExactlyOnce() {
        List<String> players = List.of("a", "b", "c", "d", "e", "f");
        Map<String, Integer> choices = new HashMap<>();
        choices.put("b", 2);
        choices.put("e", 0);
        List<List<String>> teams = TeamSelectionRules.finalizeAssignments(
                3, 2, players, choices::get,
                p -> List.of("a", "b").contains(p) ? List.of("a", "b") : List.of());

        List<String> flattened = new ArrayList<>();
        for (List<String> team : teams) flattened.addAll(team);
        assertEquals(6, flattened.size());
        assertTrue(flattened.containsAll(players));
        assertTrue(teams.stream().allMatch(team -> team.size() <= 2));
    }

    @Test
    void capacityMakesTooManyPlayersImpossible() {
        List<String> players = List.of("a", "b", "c");
        assertThrows(IllegalStateException.class, () ->
                TeamSelectionRules.finalizeAssignments(1, 2, players, p -> null, p -> List.of()));
    }

    @Test
    void invalidArgumentsAreRejected() {
        assertThrows(IllegalArgumentException.class, () ->
                TeamSelectionRules.finalizeAssignments(-1, 2, List.of(), p -> null, p -> List.of()));
        assertThrows(IllegalArgumentException.class, () ->
                TeamSelectionRules.finalizeAssignments(2, 0, List.of(), p -> null, p -> List.of()));
    }

    @Test
    void capacityFollowsMode() {
        assertEquals(1, TeamSelectionRules.capacity(TeamMode.SOLO, 2));
        assertEquals(2, TeamSelectionRules.capacity(TeamMode.TEAM, 2));
        assertEquals(2, TeamSelectionRules.capacity(TeamMode.TEAM, 1));
    }
}
