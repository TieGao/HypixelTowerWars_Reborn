package io.github.pako25.towerWars.team;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests the pure solo/team queue rules in TeamRules: team-size validation,
 * lane capacity, startability, force-start and in-order pairing.
 *
 * Pure Java, no Bukkit type is touched.
 */
class TeamRulesTest {

    private static final int LANES = 6;
    private static final int DEFAULT_TEAM_SIZE = 2;

    // ---------------------------------------------------------------- effectiveTeamSize / teamSize

    @Test
    void effectiveTeamSizeClampsNonPositiveAndOneToTwo() {
        assertEquals(2, TeamRules.effectiveTeamSize(0));
        assertEquals(2, TeamRules.effectiveTeamSize(1));
        assertEquals(2, TeamRules.effectiveTeamSize(-3));
    }

    @Test
    void effectiveTeamSizeKeepsValidConfiguredValues() {
        assertEquals(2, TeamRules.effectiveTeamSize(2));
        assertEquals(3, TeamRules.effectiveTeamSize(3));
        assertEquals(4, TeamRules.effectiveTeamSize(4));
        assertEquals(2, TeamRules.MIN_TEAM_SIZE);
    }

    @Test
    void teamSizeIsAlwaysOneInSoloModeRegardlessOfConfig() {
        assertEquals(1, TeamRules.teamSize(TeamMode.SOLO, 0));
        assertEquals(1, TeamRules.teamSize(TeamMode.SOLO, 2));
        assertEquals(1, TeamRules.teamSize(TeamMode.SOLO, 3));
        assertEquals(1, TeamRules.teamSize(TeamMode.SOLO, 99));
    }

    @Test
    void teamSizeInTeamModeUsesValidatedConfiguredValue() {
        assertEquals(2, TeamRules.teamSize(TeamMode.TEAM, 0));
        assertEquals(2, TeamRules.teamSize(TeamMode.TEAM, 1));
        assertEquals(2, TeamRules.teamSize(TeamMode.TEAM, 2));
        assertEquals(3, TeamRules.teamSize(TeamMode.TEAM, 3));
    }

    // ---------------------------------------------------------------- maxPlayers

    @Test
    void maxPlayersIsLanesInSoloAndLanesTimesTeamSizeInTeam() {
        assertEquals(6, TeamRules.maxPlayers(LANES, TeamMode.SOLO, DEFAULT_TEAM_SIZE));
        assertEquals(12, TeamRules.maxPlayers(LANES, TeamMode.TEAM, DEFAULT_TEAM_SIZE));
        assertEquals(8, TeamRules.maxPlayers(4, TeamMode.TEAM, DEFAULT_TEAM_SIZE));
        assertEquals(12, TeamRules.maxPlayers(4, TeamMode.TEAM, 3));
    }

    @Test
    void maxPlayersIsZeroWithoutLanesAndIgnoresNegativeLanes() {
        assertEquals(0, TeamRules.maxPlayers(0, TeamMode.SOLO, DEFAULT_TEAM_SIZE));
        assertEquals(0, TeamRules.maxPlayers(0, TeamMode.TEAM, DEFAULT_TEAM_SIZE));
        assertEquals(0, TeamRules.maxPlayers(-2, TeamMode.TEAM, DEFAULT_TEAM_SIZE));
    }

    // ---------------------------------------------------------------- minPlayers

    @Test
    void minPlayersPicksPerModeValueAndNeverDropsBelowOne() {
        assertEquals(2, TeamRules.minPlayers(TeamMode.SOLO, 2, 4));
        assertEquals(4, TeamRules.minPlayers(TeamMode.TEAM, 2, 4));
        // zero/negative configured values are clamped to at least one
        assertEquals(1, TeamRules.minPlayers(TeamMode.SOLO, 0, 4));
        assertEquals(1, TeamRules.minPlayers(TeamMode.TEAM, 2, 0));
        assertEquals(1, TeamRules.minPlayers(TeamMode.TEAM, 2, -5));
    }

    // ---------------------------------------------------------------- isStartable

    @Test
    void soloIsStartableWithMinPlayersOrMore() {
        assertFalse(TeamRules.isStartable(0, TeamMode.SOLO, DEFAULT_TEAM_SIZE, 2));
        assertFalse(TeamRules.isStartable(1, TeamMode.SOLO, DEFAULT_TEAM_SIZE, 2));
        assertTrue(TeamRules.isStartable(2, TeamMode.SOLO, DEFAULT_TEAM_SIZE, 2));
        assertTrue(TeamRules.isStartable(3, TeamMode.SOLO, DEFAULT_TEAM_SIZE, 2));
    }

    @Test
    void teamNeedsMinPlayersFullTeamsAndAnEvenCount() {
        // min = 2: 2 players = one full team; 3 players cannot be paired
        assertFalse(TeamRules.isStartable(0, TeamMode.TEAM, DEFAULT_TEAM_SIZE, 2));
        assertFalse(TeamRules.isStartable(1, TeamMode.TEAM, DEFAULT_TEAM_SIZE, 2));
        assertTrue(TeamRules.isStartable(2, TeamMode.TEAM, DEFAULT_TEAM_SIZE, 2));
        assertFalse(TeamRules.isStartable(3, TeamMode.TEAM, DEFAULT_TEAM_SIZE, 2));
        assertTrue(TeamRules.isStartable(4, TeamMode.TEAM, DEFAULT_TEAM_SIZE, 2));
        assertTrue(TeamRules.isStartable(12, TeamMode.TEAM, DEFAULT_TEAM_SIZE, 2));
    }

    @Test
    void teamMinimumMustAlsoBeMet() {
        // min = 3: 2 players form a full team but fall short of the minimum;
        // 3 players meet the minimum but cannot be paired
        assertFalse(TeamRules.isStartable(2, TeamMode.TEAM, DEFAULT_TEAM_SIZE, 3));
        assertFalse(TeamRules.isStartable(3, TeamMode.TEAM, DEFAULT_TEAM_SIZE, 3));
        assertTrue(TeamRules.isStartable(4, TeamMode.TEAM, DEFAULT_TEAM_SIZE, 3));
    }

    @Test
    void teamWithMinimumOneStillNeedsAFullTeam() {
        assertFalse(TeamRules.isStartable(0, TeamMode.TEAM, DEFAULT_TEAM_SIZE, 1));
        assertTrue(TeamRules.isStartable(2, TeamMode.TEAM, DEFAULT_TEAM_SIZE, 1));
        // a single player never starts a team game
        assertFalse(TeamRules.isStartable(1, TeamMode.TEAM, DEFAULT_TEAM_SIZE, 1));
    }

    @Test
    void teamStartabilityUsesConfiguredTeamSize() {
        // team size 3: 3 players = one team; 4 players is not a multiple of 3
        assertTrue(TeamRules.isStartable(3, TeamMode.TEAM, 3, 2));
        assertFalse(TeamRules.isStartable(4, TeamMode.TEAM, 3, 2));
        assertTrue(TeamRules.isStartable(6, TeamMode.TEAM, 3, 2));
    }

    // ---------------------------------------------------------------- isFull

    @Test
    void teamQueueIsFullAtLanesTimesTeamSize() {
        assertFalse(TeamRules.isFull(11, LANES, TeamMode.TEAM, DEFAULT_TEAM_SIZE));
        assertTrue(TeamRules.isFull(12, LANES, TeamMode.TEAM, DEFAULT_TEAM_SIZE));
        assertTrue(TeamRules.isFull(13, LANES, TeamMode.TEAM, DEFAULT_TEAM_SIZE));
    }

    @Test
    void soloQueueIsFullAtLaneCount() {
        assertFalse(TeamRules.isFull(5, LANES, TeamMode.SOLO, DEFAULT_TEAM_SIZE));
        assertTrue(TeamRules.isFull(6, LANES, TeamMode.SOLO, DEFAULT_TEAM_SIZE));
        assertTrue(TeamRules.isFull(7, LANES, TeamMode.SOLO, DEFAULT_TEAM_SIZE));
    }

    // ---------------------------------------------------------------- canForceStart

    @Test
    void soloForceStartWithoutRequiredMinimumNeedsOnlyOnePlayer() {
        assertFalse(TeamRules.canForceStart(0, TeamMode.SOLO, DEFAULT_TEAM_SIZE, 2, false));
        assertTrue(TeamRules.canForceStart(1, TeamMode.SOLO, DEFAULT_TEAM_SIZE, 2, false));
        assertTrue(TeamRules.canForceStart(2, TeamMode.SOLO, DEFAULT_TEAM_SIZE, 2, false));
    }

    @Test
    void soloForceStartWithRequiredMinimumHonoursMinPlayers() {
        assertFalse(TeamRules.canForceStart(0, TeamMode.SOLO, DEFAULT_TEAM_SIZE, 2, true));
        assertFalse(TeamRules.canForceStart(1, TeamMode.SOLO, DEFAULT_TEAM_SIZE, 2, true));
        assertTrue(TeamRules.canForceStart(2, TeamMode.SOLO, DEFAULT_TEAM_SIZE, 2, true));
    }

    @Test
    void teamForceStartNeedsAtLeastOneFullTeamAndAnEvenCount() {
        assertFalse(TeamRules.canForceStart(0, TeamMode.TEAM, DEFAULT_TEAM_SIZE, 2, false));
        assertFalse(TeamRules.canForceStart(1, TeamMode.TEAM, DEFAULT_TEAM_SIZE, 2, false));
        assertTrue(TeamRules.canForceStart(2, TeamMode.TEAM, DEFAULT_TEAM_SIZE, 2, false));
        assertFalse(TeamRules.canForceStart(3, TeamMode.TEAM, DEFAULT_TEAM_SIZE, 2, false));
        assertTrue(TeamRules.canForceStart(4, TeamMode.TEAM, DEFAULT_TEAM_SIZE, 2, false));
        assertTrue(TeamRules.canForceStart(12, TeamMode.TEAM, DEFAULT_TEAM_SIZE, 2, false));
    }

    @Test
    void teamForceStartWithRequiredMinimumAlsoChecksMinPlayers() {
        // min = 4: one team (2 players) is rejected; two teams (4 players) is fine
        assertFalse(TeamRules.canForceStart(2, TeamMode.TEAM, DEFAULT_TEAM_SIZE, 4, true));
        assertTrue(TeamRules.canForceStart(4, TeamMode.TEAM, DEFAULT_TEAM_SIZE, 4, true));
        // 3 players fail both the pairing and the minimum
        assertFalse(TeamRules.canForceStart(3, TeamMode.TEAM, DEFAULT_TEAM_SIZE, 4, true));
    }

    @Test
    void teamForceStartUsesConfiguredTeamSize() {
        // team size 3: 3 players = one team; 4 players cannot be split
        assertTrue(TeamRules.canForceStart(3, TeamMode.TEAM, 3, 2, false));
        assertFalse(TeamRules.canForceStart(4, TeamMode.TEAM, 3, 2, false));
        assertTrue(TeamRules.canForceStart(6, TeamMode.TEAM, 3, 2, false));
    }

    // ---------------------------------------------------------------- partition

    @Test
    void partitionOfNobodyReturnsNoTeams() {
        assertTrue(TeamRules.partition(List.of(), TeamMode.TEAM, DEFAULT_TEAM_SIZE).isEmpty());
        assertTrue(TeamRules.partition(List.of(), TeamMode.SOLO, DEFAULT_TEAM_SIZE).isEmpty());
        assertTrue(TeamRules.partition(null, TeamMode.TEAM, DEFAULT_TEAM_SIZE).isEmpty());
    }

    @Test
    void partitionPairsTwoPlayersIntoOneTeam() {
        List<List<String>> teams = TeamRules.partition(List.of("a", "b"), TeamMode.TEAM, DEFAULT_TEAM_SIZE);
        assertEquals(1, teams.size());
        assertEquals(List.of("a", "b"), teams.get(0));
    }

    @Test
    void partitionOfFourPlayersGivesTwoTeams() {
        List<List<String>> teams = TeamRules.partition(List.of("a", "b", "c", "d"), TeamMode.TEAM, DEFAULT_TEAM_SIZE);
        assertEquals(2, teams.size());
        assertEquals(List.of("a", "b"), teams.get(0));
        assertEquals(List.of("c", "d"), teams.get(1));
    }

    @Test
    void partitionOfTwelvePlayersGivesSixTeams() {
        List<String> players = new ArrayList<>();
        for (int i = 1; i <= 12; i++) {
            players.add("p" + i);
        }
        List<List<String>> teams = TeamRules.partition(players, TeamMode.TEAM, DEFAULT_TEAM_SIZE);
        assertEquals(6, teams.size());
        for (List<String> team : teams) {
            assertEquals(2, team.size());
        }
        // join order is preserved: players 1+2 -> team 0, 3+4 -> team 1, ...
        assertEquals(List.of("p1", "p2"), teams.get(0));
        assertEquals(List.of("p3", "p4"), teams.get(1));
        assertEquals(List.of("p11", "p12"), teams.get(5));
    }

    @Test
    void partitionKeepsQueueOrderAcrossTeams() {
        List<List<String>> teams = TeamRules.partition(List.of("first", "second", "third", "fourth"),
                TeamMode.TEAM, DEFAULT_TEAM_SIZE);
        assertEquals("first", teams.get(0).get(0));
        assertEquals("second", teams.get(0).get(1));
        assertEquals("third", teams.get(1).get(0));
        assertEquals("fourth", teams.get(1).get(1));
    }

    @Test
    void partitionRejectsOddTeamQueues() {
        // 1, 3 and 5 players cannot be split into pairs
        assertThrows(IllegalArgumentException.class,
                () -> TeamRules.partition(List.of("a"), TeamMode.TEAM, DEFAULT_TEAM_SIZE));
        assertThrows(IllegalArgumentException.class,
                () -> TeamRules.partition(List.of("a", "b", "c"), TeamMode.TEAM, DEFAULT_TEAM_SIZE));
        assertThrows(IllegalArgumentException.class,
                () -> TeamRules.partition(List.of("a", "b", "c", "d", "e"), TeamMode.TEAM, DEFAULT_TEAM_SIZE));
    }

    @Test
    void partitionWithTeamSizeThreeRejectsCountsThatAreNotMultiplesOfThree() {
        assertThrows(IllegalArgumentException.class,
                () -> TeamRules.partition(List.of("a", "b"), TeamMode.TEAM, 3));
        List<List<String>> teams = TeamRules.partition(List.of("a", "b", "c", "d", "e", "f"), TeamMode.TEAM, 3);
        assertEquals(2, teams.size());
        assertEquals(List.of("a", "b", "c"), teams.get(0));
        assertEquals(List.of("d", "e", "f"), teams.get(1));
    }

    @Test
    void soloPartitionGivesOneSingletonTeamPerPlayer() {
        List<List<String>> teams = TeamRules.partition(List.of("a", "b"), TeamMode.SOLO, DEFAULT_TEAM_SIZE);
        assertEquals(2, teams.size());
        assertEquals(List.of("a"), teams.get(0));
        assertEquals(List.of("b"), teams.get(1));
    }

    @Test
    void soloPartitionNeverThrowsForOddCounts() {
        List<List<String>> teams = TeamRules.partition(List.of("a", "b", "c"), TeamMode.SOLO, DEFAULT_TEAM_SIZE);
        assertEquals(3, teams.size());
        assertEquals(List.of("a"), teams.get(0));
        assertEquals(List.of("b"), teams.get(1));
        assertEquals(List.of("c"), teams.get(2));
    }

    // ---------------------------------------------------------------- starting resources

    @Test
    void startingGoldUsesTeamValueOnlyInTeamMode() {
        assertEquals(75, TeamRules.startingGold(TeamMode.SOLO, 75, 50));
        assertEquals(50, TeamRules.startingGold(TeamMode.TEAM, 75, 50));
    }

    @Test
    void startingIncomeUsesTeamValueOnlyInTeamMode() {
        assertEquals(5, TeamRules.startingIncome(TeamMode.SOLO, 5, 5));
        assertEquals(5, TeamRules.startingIncome(TeamMode.TEAM, 5, 5));
        // values are passed through verbatim per mode
        assertEquals(7, TeamRules.startingIncome(TeamMode.SOLO, 7, 4));
        assertEquals(4, TeamRules.startingIncome(TeamMode.TEAM, 7, 4));
    }

    @Test
    void startingStockUsesTeamValueOnlyInTeamMode() {
        assertEquals(30, TeamRules.startingStock(TeamMode.SOLO, 30, 30));
        assertEquals(30, TeamRules.startingStock(TeamMode.TEAM, 30, 30));
        assertEquals(30, TeamRules.startingStock(TeamMode.SOLO, 30, 20));
        assertEquals(20, TeamRules.startingStock(TeamMode.TEAM, 30, 20));
    }
}
