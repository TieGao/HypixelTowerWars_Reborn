package io.github.pako25.towerWars.application.match;

import io.github.pako25.towerWars.domain.match.JoinOutcome;
import io.github.pako25.towerWars.domain.match.JoinResult;
import io.github.pako25.towerWars.domain.match.JoinSource;
import io.github.pako25.towerWars.team.TeamMode;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.*;

class MatchJoinPolicyTest {

    private static final Predicate<String> ALL_PERMISSIONS = perm -> true;

    private static JoinOutcome evaluate(JoinSource source, TeamMode mode, int members,
                                        Predicate<String> permissions, List<Boolean> idleFlags,
                                        boolean arenaExists, boolean arenaEnabled, boolean arenaFree,
                                        boolean alreadyInQueue, boolean modeConflict, int freeSlots,
                                        boolean teamModeEnabled) {
        return MatchJoinPolicy.evaluate(source, mode, "arena", members,
                arenaExists, arenaEnabled, arenaFree, alreadyInQueue, modeConflict,
                freeSlots, teamModeEnabled, permissions, idleFlags);
    }

    private static JoinOutcome happyPath(int members) {
        return evaluate(JoinSource.COMMAND, TeamMode.SOLO, members, ALL_PERMISSIONS,
                java.util.Collections.nCopies(members, true),
                true, true, true, false, false, 12, true);
    }

    @Test
    void happyPathSucceedsForSingleAndParty() {
        assertTrue(happyPath(1).isSuccess());
        assertTrue(happyPath(2).isSuccess());
        assertEquals(JoinResult.SUCCESS, happyPath(2).result());
    }

    @Test
    void permissionIsEvaluatedBeforeEveryOtherGate() {
        JoinOutcome outcome = evaluate(JoinSource.SIGN, TeamMode.SOLO, 1,
                perm -> MatchPermissions.PLAY.equals(perm), List.of(true),
                false, false, false, true, true, 0, false);
        assertEquals(JoinResult.NO_PERMISSION, outcome.result());
    }

    @Test
    void anyNonIdleMemberRejectsWholeBatch() {
        assertEquals(JoinResult.NOT_IDLE, evaluate(JoinSource.PARTY, TeamMode.TEAM, 2,
                ALL_PERMISSIONS, List.of(true, false),
                true, true, true, false, false, 12, true).result());
    }

    @Test
    void arenaAndModeGatesReportDistinctReasons() {
        assertEquals(JoinResult.ARENA_NOT_FOUND, evaluate(JoinSource.COMMAND, TeamMode.SOLO, 1,
                ALL_PERMISSIONS, List.of(true), false, true, true, false, false, 12, true).result());
        assertEquals(JoinResult.ARENA_DISABLED, evaluate(JoinSource.COMMAND, TeamMode.SOLO, 1,
                ALL_PERMISSIONS, List.of(true), true, false, true, false, false, 12, true).result());
        assertEquals(JoinResult.ARENA_OCCUPIED, evaluate(JoinSource.COMMAND, TeamMode.SOLO, 1,
                ALL_PERMISSIONS, List.of(true), true, true, false, false, false, 12, true).result());
        assertEquals(JoinResult.TEAMS_DISABLED, evaluate(JoinSource.COMMAND, TeamMode.TEAM, 1,
                ALL_PERMISSIONS, List.of(true), true, true, true, false, false, 12, false).result());
        assertEquals(JoinResult.MODE_CONFLICT, evaluate(JoinSource.COMMAND, TeamMode.SOLO, 1,
                ALL_PERMISSIONS, List.of(true), true, true, true, false, true, 12, true).result());
        assertEquals(JoinResult.ALREADY_IN_QUEUE, evaluate(JoinSource.COMMAND, TeamMode.SOLO, 1,
                ALL_PERMISSIONS, List.of(true), true, true, true, true, false, 12, true).result());
    }

    @Test
    void queueCapacityIsCheckedForWholeParty() {
        assertEquals(JoinResult.QUEUE_FULL, evaluate(JoinSource.PARTY, TeamMode.TEAM, 2,
                ALL_PERMISSIONS, List.of(true, true),
                true, true, true, false, false, 1, true).result());
        assertTrue(evaluate(JoinSource.PARTY, TeamMode.TEAM, 2,
                ALL_PERMISSIONS, List.of(true, true),
                true, true, true, false, false, 2, true).isSuccess());
    }

    @Test
    void malformedInputsFailClosed() {
        assertEquals(JoinResult.INTERNAL_ERROR, MatchJoinPolicy.evaluate(
                JoinSource.COMMAND, TeamMode.SOLO, "arena", 1,
                true, true, true, false, false, 12, true,
                ALL_PERMISSIONS, List.of()).result());
        assertEquals(JoinResult.INTERNAL_ERROR, MatchJoinPolicy.evaluate(
                JoinSource.COMMAND, TeamMode.SOLO, "  ", 1,
                true, true, true, false, false, 12, true,
                ALL_PERMISSIONS, List.of(true)).result());
    }
}
