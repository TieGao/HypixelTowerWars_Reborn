package io.github.pako25.towerWars.application.match;

import io.github.pako25.towerWars.GameManagment.GameManager;
import io.github.pako25.towerWars.GameManagment.GameQueue;
import io.github.pako25.towerWars.Player.TWPlayer;
import io.github.pako25.towerWars.api.GameMode;
import io.github.pako25.towerWars.api.event.TowerWarsPlayerJoinQueueEvent;
import io.github.pako25.towerWars.application.api.ApiSnapshots;
import io.github.pako25.towerWars.application.event.GameEvents;
import io.github.pako25.towerWars.config.Settings;
import io.github.pako25.towerWars.domain.match.JoinOutcome;
import io.github.pako25.towerWars.domain.match.JoinResult;
import io.github.pako25.towerWars.domain.match.JoinSource;
import io.github.pako25.towerWars.team.TeamMode;
import io.github.pako25.towerWars.team.TeamRules;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Single application entry point for joining, leaving and force-starting matches.
 *
 * <p>Commands, signs, party joins and future API consumers all route through
 * here, so permission checks, the idle invariant and arena/mode gates are
 * evaluated in one place and returned as a structured {@link JoinOutcome}.</p>
 */
public final class MatchService {

    private final GameManager gameManager;

    public MatchService(GameManager gameManager) {
        this.gameManager = gameManager;
    }

    public JoinOutcome join(TWPlayer player, JoinSource source, String arenaName, TeamMode mode) {
        return join(List.of(player), source, arenaName, mode);
    }

    /**
     * Atomically evaluates and executes a single or party queue join.
     *
     * @return {@link JoinOutcome#SUCCESS} or the first failing reason; for
     *         batch failures {@link JoinOutcome#failedMember()} identifies the
     *         offending member when available
     */
    public JoinOutcome join(List<TWPlayer> members, JoinSource source, String arenaName, TeamMode mode) {
        if (members == null || members.isEmpty()) return JoinOutcome.failure(JoinResult.INTERNAL_ERROR);
        TWPlayer leader = members.get(0);
        if (leader == null || leader.getPlayer() == null) return JoinOutcome.failure(JoinResult.INTERNAL_ERROR);
        for (TWPlayer member : members) {
            if (member == null || member.getPlayer() == null) {
                return JoinOutcome.memberFailure(JoinResult.MEMBER_OFFLINE,
                        leader.getPlayer().getUniqueId());
            }
        }

        GameQueue existing = gameManager.getQueueForArena(arenaName);
        TeamMode resolvedMode;
        if (mode != null) {
            resolvedMode = mode;
        } else if (existing != null) {
            // Signs omit the mode and must join an already-waiting queue in
            // whatever mode that queue chose (legacy 2-arg joinQueue behaviour).
            resolvedMode = existing.getMode();
        } else {
            resolvedMode = gameManager.resolveDefaultMode();
        }
        boolean alreadyInQueue = false;
        List<Boolean> idleFlags = new ArrayList<>(members.size());
        for (TWPlayer member : members) {
            idleFlags.add(member.isIdle());
            if (gameManager.isPlayerInQueue(member)) alreadyInQueue = true;
        }
        boolean modeConflict = existing != null && existing.getMode() != resolvedMode;
        int freeSlots = existing == null
                ? Integer.MAX_VALUE
                : existing.getMaxPlayers() - existing.getPlayers().size();

        JoinOutcome outcome = MatchJoinPolicy.evaluate(
                source, resolvedMode, arenaName, members.size(),
                gameManager.arenaExists(arenaName),
                gameManager.isArenaEnabled(arenaName),
                gameManager.isArenaFree(arenaName),
                alreadyInQueue, modeConflict, freeSlots,
                gameManager.isTeamModeEnabled(),
                leader.getPlayer()::hasPermission,
                idleFlags);
        if (!outcome.isSuccess()) return outcome;

        // Cancellable API event: fired after every gate passed and before any
        // queue entry, snapshot or lobby state is touched. For a party join the
        // event is fired for every member up front, so cancelling one member
        // rejects the batch atomically without queueing anyone.
        int queueSizeBefore = existing == null ? 0 : existing.getPlayers().size();
        int teamSize = existing != null ? existing.getTeamSize()
                : TeamRules.teamSize(resolvedMode, Settings.getInt("teams.team_size"));
        int lanes = existing != null ? existing.getLanes()
                : gameManager.getMaxPlayersForArena(arenaName);
        int maxPlayers = existing != null ? existing.getMaxPlayers()
                : TeamRules.maxPlayers(lanes, resolvedMode, Settings.getInt("teams.team_size"));
        GameMode apiMode = ApiSnapshots.mode(resolvedMode);
        for (TWPlayer member : members) {
            UUID memberId = member.getPlayer().getUniqueId();
            if (!GameEvents.fireCancellable(new TowerWarsPlayerJoinQueueEvent(
                    memberId, arenaName, apiMode, teamSize, queueSizeBefore, maxPlayers))) {
                return JoinOutcome.memberFailure(JoinResult.CANCELLED, memberId);
            }
        }

        if (members.size() == 1) {
            return gameManager.joinQueue(leader, arenaName, resolvedMode)
                    ? JoinOutcome.SUCCESS
                    : JoinOutcome.failure(JoinResult.INTERNAL_ERROR);
        }
        UUID failed = gameManager.joinQueueBatch(members, arenaName, resolvedMode);
        return failed == null
                ? JoinOutcome.SUCCESS
                : JoinOutcome.memberFailure(JoinResult.MEMBER_BUSY, failed);
    }

    /** Checks {@code towerwars.play} and delegates to the shared leave dispatch. */
    public boolean leave(TWPlayer player, Predicate<String> permissions) {
        if (player == null || !MatchPermissions.allows(JoinSource.COMMAND, permissions)) return false;
        gameManager.leaveQueue(player);
        return true;
    }

    /** Checks {@code towerwars.forcestart} and delegates to the queue force-start. */
    public boolean forceStart(TWPlayer player, Predicate<String> permissions) {
        if (player == null || !MatchPermissions.canForceStart(permissions)) return false;
        gameManager.forceStart(player);
        return true;
    }

    public GameManager gameManager() {
        return gameManager;
    }
}
