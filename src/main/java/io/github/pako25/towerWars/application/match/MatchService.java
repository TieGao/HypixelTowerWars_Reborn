package io.github.pako25.towerWars.application.match;

import io.github.arcadecore.api.LeaseAcquireResult;
import io.github.arcadecore.api.LeaseDenial;
import io.github.arcadecore.api.PartySnapshot;
import io.github.pako25.towerWars.application.event.GameEvents;
import io.github.pako25.towerWars.application.lobby.ArcadeGateway;
import io.github.pako25.towerWars.application.session.PlayerSessionService;
import io.github.pako25.towerWars.api.GameMode;
import io.github.pako25.towerWars.api.event.TowerWarsPlayerJoinQueueEvent;
import io.github.pako25.towerWars.application.api.ApiSnapshots;
import io.github.pako25.towerWars.config.Settings;
import io.github.pako25.towerWars.domain.match.JoinOutcome;
import io.github.pako25.towerWars.domain.match.JoinResult;
import io.github.pako25.towerWars.domain.match.JoinSource;
import io.github.pako25.towerWars.game.GameManager;
import io.github.pako25.towerWars.game.GameQueue;
import io.github.pako25.towerWars.player.TWPlayer;
import io.github.pako25.towerWars.team.TeamMode;
import io.github.pako25.towerWars.team.TeamRules;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Single application entry point for joining, leaving and force-starting matches.
 *
 * <p>Commands, signs, Core party joins, the lobby selector and future API
 * consumers all route through here, so permission checks, the idle invariant,
 * arena/mode gates, the shared ArcadeCore party snapshot and the atomic lease
 * acquisition are evaluated in one place.</p>
 */
public final class MatchService {

    private final GameManager gameManager;
    private final ArcadeGateway arcade;
    private final PlayerSessionService<TWPlayer, ?> sessions;

    public MatchService(GameManager gameManager, ArcadeGateway arcade,
                        PlayerSessionService<TWPlayer, ?> sessions) {
        this.gameManager = gameManager;
        this.arcade = arcade;
        this.sessions = sessions;
    }

    /**
     * Convenience entry used by signs and {@code /towerwars join}: resolves the
     * initiator's current Core party snapshot and delegates to
     * {@link #join(PartySnapshot, TWPlayer, JoinSource, String, TeamMode)}.
     */
    public JoinOutcome join(TWPlayer player, JoinSource source, String arenaName, TeamMode mode) {
        if (player == null || player.getPlayer() == null) {
            return JoinOutcome.failure(JoinResult.INTERNAL_ERROR);
        }
        return join(arcade.partyOf(player.getPlayer().getUniqueId()), player, source, arenaName, mode);
    }

    /**
     * Atomically evaluates and executes a single or whole-party queue join.
     *
     * <p>The supplied {@link PartySnapshot} is authoritative: every member is
     * resolved to an online TowerWars session, validated together and leased
     * together through ArcadeCore. A failed lease or validation writes nothing
     * to any queue.</p>
     *
     * @param party     immutable Core party snapshot (solo snapshot for a solo player)
     * @param initiator the requesting player (party leader or solo player)
     * @return {@link JoinOutcome#SUCCESS} or the first failing reason
     */
    public JoinOutcome join(PartySnapshot party, TWPlayer initiator, JoinSource source,
                            String arenaName, TeamMode mode) {
        if (party == null || initiator == null || initiator.getPlayer() == null) {
            return JoinOutcome.failure(JoinResult.INTERNAL_ERROR);
        }
        List<TWPlayer> members = new ArrayList<>(party.members().size());
        for (UUID memberId : party.members()) {
            TWPlayer member = sessions.get(memberId);
            if (member == null || member.getPlayer() == null || !member.getPlayer().isOnline()) {
                return JoinOutcome.memberFailure(JoinResult.MEMBER_OFFLINE, memberId);
            }
            members.add(member);
        }
        TWPlayer leader = members.get(0);

        GameQueue existing = gameManager.getQueueForArena(arenaName);
        TeamMode resolvedMode;
        if (mode != null) {
            resolvedMode = mode;
        } else if (existing != null) {
            // Signs omit the mode and must join an already-waiting queue in
            // whatever mode that queue chose.
            resolvedMode = existing.getMode();
        } else if (party.inParty()) {
            resolvedMode = TeamMode.TEAM;
        } else {
            resolvedMode = gameManager.resolveDefaultMode();
        }
        if (party.inParty() && resolvedMode == TeamMode.SOLO) {
            return JoinOutcome.failure(JoinResult.PARTY_MODE_CONFLICT);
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
                initiator.getPlayer()::hasPermission,
                idleFlags);
        if (!outcome.isSuccess()) return outcome;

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

        // ArcadeCore atomic lease acquisition: either the whole party receives a
        // QUEUED lease or nobody does. Nothing has been written to TowerWars'
        // queues yet, so a failure leaves the lobby untouched.
        UUID ticketId = UUID.randomUUID();
        LeaseAcquireResult acquired = arcade.tryAcquireQueued(party, ticketId);
        if (!acquired.success()) {
            return leaseFailure(acquired.denials());
        }
        for (TWPlayer member : members) {
            member.setLeaseTicket(ticketId);
        }

        UUID failed;
        try {
            failed = gameManager.joinQueueBatch(members, arenaName, resolvedMode, ticketId);
        } catch (RuntimeException ex) {
            failed = leader.getPlayer().getUniqueId();
        }
        if (failed != null) {
            // Compensate: the queue batch rolled back every queued member; make
            // sure no lease from this ticket survives.
            for (TWPlayer member : members) {
                if (member != null && member.getPlayer() != null) {
                    arcade.releasePlayer(member.getPlayer().getUniqueId(), ticketId);
                }
            }
            for (TWPlayer member : members) member.clearLeaseTicket(ticketId);
            return JoinOutcome.memberFailure(JoinResult.MEMBER_BUSY, failed);
        }
        return JoinOutcome.SUCCESS;
    }

    private JoinOutcome leaseFailure(List<LeaseDenial> denials) {
        for (LeaseDenial denial : denials) {
            if (denial == null) continue;
            if (denial.code() == io.github.arcadecore.api.LeaseDenialCode.OFFLINE) {
                return JoinOutcome.memberFailure(JoinResult.MEMBER_OFFLINE, denial.playerId());
            }
            if (denial.code() == io.github.arcadecore.api.LeaseDenialCode.ALREADY_LEASED) {
                return JoinOutcome.memberFailure(JoinResult.MEMBER_BUSY, denial.playerId());
            }
        }
        return JoinOutcome.failure(JoinResult.INTERNAL_ERROR);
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
