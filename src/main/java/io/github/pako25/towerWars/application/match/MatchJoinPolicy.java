package io.github.pako25.towerWars.application.match;

import io.github.pako25.towerWars.domain.match.JoinOutcome;
import io.github.pako25.towerWars.domain.match.JoinResult;
import io.github.pako25.towerWars.domain.match.JoinSource;
import io.github.pako25.towerWars.team.TeamMode;

import java.util.List;
import java.util.function.Predicate;

/**
 * Pure gate shared by every join entry point (command, sign, party).
 *
 * <p>Permission is checked first, then the single idle invariant for every
 * member, then arena/mode/capacity availability. Keeping this logic free of
 * Bukkit types makes the whole decision matrix unit-testable on the plain JVM
 * runner.</p>
 *
 * @param source          entry point determining the permission policy
 * @param mode            requested game mode
 * @param arenaName       requested arena
 * @param memberCount     number of players joining together
 * @param arenaExists     whether the arena is registered
 * @param arenaEnabled    whether the arena is enabled
 * @param arenaFree       whether the arena has neither a running game nor an editor
 * @param alreadyInQueue  whether any member is already in a queue
 * @param modeConflict    whether a queue for this arena exists in a different mode
 * @param freeQueueSlots  remaining capacity of an existing queue (Integer.MAX_VALUE when none)
 * @param permissions     permission predicate of the initiating player
 * @param memberIdleFlags idle state of each member, in order
 */
public final class MatchJoinPolicy {

    private MatchJoinPolicy() {
    }

    public static JoinOutcome evaluate(JoinSource source, TeamMode mode, String arenaName,
                                       int memberCount, boolean arenaExists, boolean arenaEnabled,
                                       boolean arenaFree, boolean alreadyInQueue, boolean modeConflict,
                                       int freeQueueSlots, boolean teamModeEnabled,
                                       Predicate<String> permissions, List<Boolean> memberIdleFlags) {
        if (arenaName == null || arenaName.isBlank() || memberCount <= 0
                || memberIdleFlags == null || memberIdleFlags.size() != memberCount) {
            return JoinOutcome.failure(JoinResult.INTERNAL_ERROR);
        }
        if (!MatchPermissions.allows(source, permissions)) {
            return JoinOutcome.failure(JoinResult.NO_PERMISSION);
        }
        for (boolean idle : memberIdleFlags) {
            if (!idle) return JoinOutcome.failure(JoinResult.NOT_IDLE);
        }
        if (!arenaExists) return JoinOutcome.failure(JoinResult.ARENA_NOT_FOUND);
        if (!arenaEnabled) return JoinOutcome.failure(JoinResult.ARENA_DISABLED);
        if (!arenaFree) return JoinOutcome.failure(JoinResult.ARENA_OCCUPIED);
        if (mode == TeamMode.TEAM && !teamModeEnabled) {
            return JoinOutcome.failure(JoinResult.TEAMS_DISABLED);
        }
        if (modeConflict) return JoinOutcome.failure(JoinResult.MODE_CONFLICT);
        if (alreadyInQueue) return JoinOutcome.failure(JoinResult.ALREADY_IN_QUEUE);
        if (freeQueueSlots < memberCount) return JoinOutcome.failure(JoinResult.QUEUE_FULL);
        return JoinOutcome.SUCCESS;
    }
}
