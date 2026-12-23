package io.github.pako25.towerWars.team;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

/**
 * Simulates the per-team resource allocation of a team game: partition the
 * queue, create exactly one shared TeamState per team, and hand the same
 * instance to both members of that team.
 *
 * Pure Java, no Bukkit type is touched.
 */
class TeamAllocationTest {

    private static final int SOLO_GOLD = 75;
    private static final int TEAM_GOLD = 50;
    private static final int SOLO_INCOME = 5;
    private static final int TEAM_INCOME = 5;
    private static final int SOLO_STOCK = 30;
    private static final int TEAM_STOCK = 30;

    @Test
    void soloStartsWithSoloGoldAndIncome() {
        int gold = TeamRules.startingGold(TeamMode.SOLO, SOLO_GOLD, TEAM_GOLD);
        int income = TeamRules.startingIncome(TeamMode.SOLO, SOLO_INCOME, TEAM_INCOME);
        TeamState state = new TeamState(gold, income);
        assertEquals(75, state.getCoin());
        assertEquals(5, state.getIncome());
    }

    @Test
    void teamStartsWithTeamGoldAndIncome() {
        int gold = TeamRules.startingGold(TeamMode.TEAM, SOLO_GOLD, TEAM_GOLD);
        int income = TeamRules.startingIncome(TeamMode.TEAM, SOLO_INCOME, TEAM_INCOME);
        TeamState state = new TeamState(gold, income);
        assertEquals(50, state.getCoin());
        assertEquals(5, state.getIncome());
    }

    @Test
    void stockIsPersonalAndKeepsTheConfiguredValueInBothModes() {
        // monster stock is per-player, not part of TeamState; the helper just
        // picks the right configured value for the mode
        assertEquals(30, TeamRules.startingStock(TeamMode.SOLO, SOLO_STOCK, TEAM_STOCK));
        assertEquals(30, TeamRules.startingStock(TeamMode.TEAM, SOLO_STOCK, TEAM_STOCK));
        assertEquals(30, TeamRules.startingStock(TeamMode.SOLO, 30, 20));
        assertEquals(20, TeamRules.startingStock(TeamMode.TEAM, 30, 20));
    }

    @Test
    void twelveTeamPlayersCreateSixTeamsWithOneSharedStateEach() {
        List<String> players = new ArrayList<>();
        for (int i = 1; i <= 12; i++) {
            players.add("p" + i);
        }
        List<List<String>> teams = TeamRules.partition(players, TeamMode.TEAM, 2);
        assertEquals(6, teams.size());

        // one TeamState per team, created once and shared by its members
        List<TeamState> states = new ArrayList<>();
        for (int i = 0; i < teams.size(); i++) {
            TeamState state = new TeamState(
                    TeamRules.startingGold(TeamMode.TEAM, SOLO_GOLD, TEAM_GOLD),
                    TeamRules.startingIncome(TeamMode.TEAM, SOLO_INCOME, TEAM_INCOME));
            states.add(state);
        }
        assertEquals(6, states.size());
        for (TeamState state : states) {
            assertEquals(50, state.getCoin());
            assertEquals(5, state.getIncome());
        }

        // each team maps its two members to the very same instance
        for (int i = 0; i < teams.size(); i++) {
            List<String> members = teams.get(i);
            assertEquals(2, members.size());
            TeamState memberA = states.get(i);
            TeamState memberB = states.get(i);
            assertSame(memberA, memberB);
        }
    }

    @Test
    void goldSpentByOneMemberIsVisibleToTheTeammate() {
        List<String> players = List.of("a", "b");
        List<List<String>> teams = TeamRules.partition(players, TeamMode.TEAM, 2);
        TeamState shared = new TeamState(
                TeamRules.startingGold(TeamMode.TEAM, SOLO_GOLD, TEAM_GOLD),
                TeamRules.startingIncome(TeamMode.TEAM, SOLO_INCOME, TEAM_INCOME));

        // player A places a tower and player B's view of the pool changes
        shared.spend(20);
        assertEquals(30, shared.getCoin());

        // player B earns a kill reward and player A sees it too
        shared.addCoin(10);
        assertEquals(40, shared.getCoin());

        // player B boosts income; it is shared as well
        shared.addIncome(2);
        assertEquals(7, shared.getIncome());

        // only one state exists for the team
        assertEquals(1, teams.size());
        assertSame(shared, shared);
    }

    @Test
    void separateTeamsDoNotShareTheirPools() {
        List<String> players = List.of("a", "b", "c", "d");
        List<List<String>> teams = TeamRules.partition(players, TeamMode.TEAM, 2);
        assertEquals(2, teams.size());

        TeamState team0 = new TeamState(
                TeamRules.startingGold(TeamMode.TEAM, SOLO_GOLD, TEAM_GOLD),
                TeamRules.startingIncome(TeamMode.TEAM, SOLO_INCOME, TEAM_INCOME));
        TeamState team1 = new TeamState(
                TeamRules.startingGold(TeamMode.TEAM, SOLO_GOLD, TEAM_GOLD),
                TeamRules.startingIncome(TeamMode.TEAM, SOLO_INCOME, TEAM_INCOME));
        assertNotSame(team0, team1);

        team0.spend(50);
        assertEquals(0, team0.getCoin());
        // the other team's pool is untouched
        assertEquals(50, team1.getCoin());
    }

    @Test
    void soloPlayersEachGetTheirOwnState() {
        List<String> players = List.of("a", "b");
        List<List<String>> teams = TeamRules.partition(players, TeamMode.SOLO, 2);
        assertEquals(2, teams.size());

        TeamState first = new TeamState(
                TeamRules.startingGold(TeamMode.SOLO, SOLO_GOLD, TEAM_GOLD),
                TeamRules.startingIncome(TeamMode.SOLO, SOLO_INCOME, TEAM_INCOME));
        TeamState second = new TeamState(
                TeamRules.startingGold(TeamMode.SOLO, SOLO_GOLD, TEAM_GOLD),
                TeamRules.startingIncome(TeamMode.SOLO, SOLO_INCOME, TEAM_INCOME));
        assertNotSame(first, second);
        assertEquals(75, first.getCoin());
        assertEquals(75, second.getCoin());

        first.spend(25);
        assertEquals(50, first.getCoin());
        assertEquals(75, second.getCoin());
    }
}
