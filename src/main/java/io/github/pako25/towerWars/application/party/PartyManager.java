package io.github.pako25.towerWars.application.party;

import io.github.pako25.towerWars.Player.TWPlayer;
import io.github.pako25.towerWars.api.PartyDisbandCause;
import io.github.pako25.towerWars.api.event.TowerWarsPartyCreateEvent;
import io.github.pako25.towerWars.api.event.TowerWarsPartyDisbandEvent;
import io.github.pako25.towerWars.application.event.GameEvents;
import io.github.pako25.towerWars.config.Settings;
import io.github.pako25.towerWars.lang.Lang;
import io.github.pako25.towerWars.domain.match.TeamOfflineRules;
import io.github.pako25.towerWars.team.PartyRules;
import io.github.pako25.towerWars.team.TeamMode;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Stateful bookkeeping for free team formation ("parties").
 *
 * <p>Only UUIDs are stored; online {@link Player} objects are looked up on
 * demand for messages. A party always has at least two members: the moment a
 * party would drop to one member it is dissolved, and a solo inviter does not
 * get a party until the first invite is accepted. The leader is always the
 * first entry of the member list, so when the leader leaves the next member in
 * join order becomes leader.</p>
 *
 * <p>Disconnect handling is invoked by the single {@code PlayerConnectionListener}
 * so party seats can be held across a reconnect grace window. No Bukkit listener
 * is registered here.</p>
 */
public final class PartyManager {

    /** How long an invite stays acceptable: 60 seconds. */
    public static final long INVITE_TIMEOUT_MILLIS = 60_000L;

    private static PartyManager instance;

    /** Party id -> party. A party exists only while it has at least two members. */
    private final Map<UUID, Party> partiesById = new HashMap<>();
    /** Member -> party id. */
    private final Map<UUID, UUID> partyIdByMember = new HashMap<>();
    /** Target -> the latest invite they received. Only one invite per target is kept. */
    private final Map<UUID, Invite> invitesByTarget = new HashMap<>();

    private PartyManager() {
    }

    public static synchronized PartyManager getInstance() {
        if (instance == null) instance = new PartyManager();
        return instance;
    }

    public static synchronized void resetInstance() {
        instance = null;
    }

    /** Outcome of a party operation; {@code PartyCommand} turns it into a message. */
    public enum Result {
        OK,
        INVALID,
        NOT_IN_PARTY,
        NOT_LEADER,
        ALREADY_IN_PARTY,
        TARGET_IN_PARTY,
        TARGET_NOT_IN_PARTY,
        SELF,
        PARTY_FULL,
        NO_INVITE,
        INVITE_EXPIRED,
        PARTY_GONE
    }

    private static final class Party {
        private final UUID id;
        /** Leader first, then the other members in join order. */
        private final List<UUID> members = new ArrayList<>();

        private Party(UUID id, UUID leader) {
            this.id = id;
            this.members.add(leader);
        }
    }

    /**
     * @param partyId id of the inviter's party, or {@code null} when the
     *                inviter was solo and the party will be created on accept
     */
    private record Invite(UUID inviter, UUID partyId, long expiresAt) {
    }

    // ------------------------------------------------------------------
    // Configuration
    // ------------------------------------------------------------------

    /** Maximum party size from {@code teams.team_size} (validated, never below 2). */
    public int getMaxPartySize() {
        return PartyRules.maxPartySize(Settings.getInt("teams.team_size"));
    }

    // ------------------------------------------------------------------
    // Invites
    // ------------------------------------------------------------------

    /**
     * Invites {@code target} to the inviter's party. A solo inviter is allowed
     * (the party is created when the invite is accepted); a member of an
     * existing party must be its leader. Any previous invite held by the same
     * target is replaced.
     */
    public Result invite(UUID inviter, UUID target) {
        if (inviter == null || target == null) return Result.INVALID;
        if (inviter.equals(target)) return Result.SELF;

        Party party = partyOf(inviter);
        if (party != null && !party.members.get(0).equals(inviter)) return Result.NOT_LEADER;
        if (inParty(target)) return Result.TARGET_IN_PARTY;

        int currentSize = party == null ? 0 : party.members.size();
        if (!PartyRules.canInvite(currentSize, Settings.getInt("teams.team_size"))) return Result.PARTY_FULL;

        invitesByTarget.put(target, new Invite(
                inviter,
                party == null ? null : party.id,
                System.currentTimeMillis() + INVITE_TIMEOUT_MILLIS));
        return Result.OK;
    }

    /**
     * Accepts the latest invite of {@code target}. The invite must not be
     * expired, the target must not already be in a party, and the target's
     * party must still exist and have room.
     */
    public Result accept(UUID target) {
        if (target == null) return Result.INVALID;
        if (inParty(target)) return Result.ALREADY_IN_PARTY;

        Invite invite = invitesByTarget.get(target);
        if (invite == null) return Result.NO_INVITE;
        if (invite.expiresAt() <= System.currentTimeMillis()) {
            invitesByTarget.remove(target);
            return Result.INVITE_EXPIRED;
        }

        int maxSize = getMaxPartySize();
        if (invite.partyId() != null) {
            Party party = partiesById.get(invite.partyId());
            if (party == null) {
                invitesByTarget.remove(target);
                return Result.PARTY_GONE;
            }
            return addToParty(party, target, maxSize);
        }

        // The inviter was solo when inviting. If they are still solo, create
        // the party now with them as leader. If they have joined a party in the
        // meantime, the invitee joins that party as long as it has room.
        UUID inviterPartyId = partyIdByMember.get(invite.inviter());
        if (inviterPartyId != null) {
            Party inviterParty = partiesById.get(inviterPartyId);
            if (inviterParty != null) return addToParty(inviterParty, target, maxSize);
            partyIdByMember.remove(invite.inviter());
        }
        if (maxSize < 2) return Result.PARTY_FULL;

        Party party = new Party(UUID.randomUUID(), invite.inviter());
        party.members.add(target);
        partiesById.put(party.id, party);
        partyIdByMember.put(invite.inviter(), party.id);
        partyIdByMember.put(target, party.id);
        invitesByTarget.remove(target);
        clearInvitesFrom(target);
        GameEvents.fire(new TowerWarsPartyCreateEvent(party.id, party.members.get(0),
                List.copyOf(party.members)));
        return Result.OK;
    }

    private Result addToParty(Party party, UUID target, int maxSize) {
        if (party.members.size() >= maxSize) return Result.PARTY_FULL;
        party.members.add(target);
        partyIdByMember.put(target, party.id);
        invitesByTarget.remove(target);
        // Invites the new member had sent while solo no longer apply.
        clearInvitesFrom(target);
        return Result.OK;
    }

    // ------------------------------------------------------------------
    // Membership
    // ------------------------------------------------------------------

    /**
     * Removes {@code player} from their party. When the leader leaves, the next
     * member in join order becomes leader; when fewer than two members would
     * remain, the party is dissolved.
     */
    public Result leave(UUID player) {
        if (player == null) return Result.INVALID;
        Party party = partyOf(player);
        if (party == null) {
            partyIdByMember.remove(player);
            return Result.NOT_IN_PARTY;
        }
        List<UUID> membersBefore = List.copyOf(party.members);
        party.members.remove(player);
        partyIdByMember.remove(player);
        clearInvitesFrom(player);
        if (party.members.size() < 2) {
            dissolve(party, PartyDisbandCause.MEMBER_LEFT, membersBefore);
        }
        return Result.OK;
    }

    /** Kicks {@code target} from the party led by {@code leader}. */
    public Result kick(UUID leader, UUID target) {
        if (leader == null || target == null) return Result.INVALID;
        Party party = partyOf(leader);
        if (party == null) return Result.NOT_IN_PARTY;
        if (!party.members.get(0).equals(leader)) return Result.NOT_LEADER;
        if (leader.equals(target)) return Result.SELF;
        if (!party.members.contains(target)) return Result.TARGET_NOT_IN_PARTY;

        List<UUID> membersBefore = List.copyOf(party.members);
        party.members.remove(target);
        partyIdByMember.remove(target);
        clearInvitesFrom(target);
        if (party.members.size() < 2) {
            dissolve(party, PartyDisbandCause.MEMBER_KICKED, membersBefore);
        }
        return Result.OK;
    }

    /** Disbands the whole party. Only its leader may do this. */
    public Result disband(UUID leader) {
        if (leader == null) return Result.INVALID;
        Party party = partyOf(leader);
        if (party == null) return Result.NOT_IN_PARTY;
        if (!party.members.get(0).equals(leader)) return Result.NOT_LEADER;
        dissolve(party, PartyDisbandCause.DISBANDED, List.copyOf(party.members));
        return Result.OK;
    }

    private void dissolve(Party party, PartyDisbandCause cause, List<UUID> formerMembers) {
        partiesById.remove(party.id);
        for (UUID member : party.members) {
            partyIdByMember.remove(member);
            clearInvitesFrom(member);
        }
        party.members.clear();
        invitesByTarget.entrySet().removeIf(entry -> party.id.equals(entry.getValue().partyId()));
        // Notification after the party and every membership/invite entry is gone.
        UUID leaderId = formerMembers.isEmpty() ? null : formerMembers.get(0);
        if (leaderId != null) {
            GameEvents.fire(new TowerWarsPartyDisbandEvent(party.id, leaderId, formerMembers, cause));
        }
    }

    /**
     * Members of the party containing {@code anyMember}, leader first and the
     * rest in join order. Returns an empty list when the player is not in a
     * party.
     */
    public List<UUID> getPartyMembers(UUID anyMember) {
        if (anyMember == null) return List.of();
        Party party = partyOf(anyMember);
        if (party == null || party.members.size() < 2) return List.of();
        return List.copyOf(party.members);
    }

    /** Leader of the party containing {@code member}, or {@code null}. */
    public UUID getLeader(UUID member) {
        List<UUID> members = getPartyMembers(member);
        return members.isEmpty() ? null : members.get(0);
    }

    public boolean isLeader(UUID member) {
        if (member == null) return false;
        UUID leader = getLeader(member);
        return member.equals(leader);
    }

    public boolean inParty(UUID member) {
        return member != null && !getPartyMembers(member).isEmpty();
    }

    /**
     * Stable id of the party {@code member} belongs to, or {@code null} when
     * they are not in a party of at least two players. The id is created with
     * the party and does not change when the leader changes.
     */
    public String partyIdOf(UUID member) {
        if (member == null) return null;
        Party party = partyOf(member);
        if (party == null || party.members.size() < 2) return null;
        return party.id.toString();
    }

    // ------------------------------------------------------------------
    // Queue ordering
    // ------------------------------------------------------------------

    /**
     * Orders the queue for team assignment: full parties are moved to the
     * front (see {@link PartyRules#orderForTeams}) so {@link TeamRules#partition}
     * puts each of them on one lane. Solo mode and team sizes below 2 return a
     * copy of the input unchanged.
     */
    public List<TWPlayer> orderForTeams(List<TWPlayer> queueOrder, TeamMode mode, int teamSize) {
        if (queueOrder == null) return new ArrayList<>();
        if (mode != TeamMode.TEAM || teamSize < 2) return new ArrayList<>(queueOrder);
        return PartyRules.orderForTeams(queueOrder, twPlayer -> {
            if (twPlayer == null) return null;
            Player player = twPlayer.getPlayer();
            return player == null ? null : partyIdOf(player.getUniqueId());
        }, teamSize);
    }

    // ------------------------------------------------------------------
    // Disconnect cleanup
    // ------------------------------------------------------------------

    /**
     * Central disconnect hook called exactly once by {@code PlayerConnectionListener}.
     *
     * @param keepSeat true when the player entered the mid-match reconnect grace;
     *                 their party seat is preserved until they reconnect or the
     *                 shared lane deadline expires
     */
    public void onPlayerDisconnect(UUID playerId, String playerName, boolean keepSeat) {
        if (playerId == null) return;
        // Drop invites this player sent or received, even when they are solo.
        invitesByTarget.remove(playerId);
        clearInvitesFrom(playerId);
        if (TeamOfflineRules.shouldPreservePartySeat(keepSeat)) return;

        List<UUID> before = getPartyMembers(playerId);
        if (before.isEmpty()) {
            partyIdByMember.remove(playerId);
            return;
        }
        boolean wasLeader = before.get(0).equals(playerId);
        if (leave(playerId) != Result.OK) return;

        List<UUID> remaining = new ArrayList<>(before);
        remaining.remove(playerId);
        for (UUID member : remaining) {
            send(member, "party.leave.member_left", playerName);
        }
        if (remaining.size() < 2) {
            for (UUID member : remaining) {
                send(member, "party.disbanded_single");
            }
        } else if (wasLeader) {
            send(remaining.get(0), "party.leave.new_leader", nameOf(remaining.get(0)));
        }
    }

    /** Called when a reconnect-grace member's shared lane deadline expires. */
    public void onReconnectGraceExpired(UUID playerId, String playerName) {
        onPlayerDisconnect(playerId, playerName, false);
    }

    // ------------------------------------------------------------------
    // Internal helpers
    // ------------------------------------------------------------------

    private Party partyOf(UUID member) {
        if (member == null) return null;
        UUID partyId = partyIdByMember.get(member);
        return partyId == null ? null : partiesById.get(partyId);
    }

    private void clearInvitesFrom(UUID inviter) {
        invitesByTarget.entrySet().removeIf(entry -> inviter.equals(entry.getValue().inviter()));
    }

    private void send(UUID playerId, String key, Object... args) {
        Player player = Bukkit.getPlayer(playerId);
        if (player != null) player.sendMessage(Lang.c(player, key, args));
    }

    private String nameOf(UUID playerId) {
        Player player = Bukkit.getPlayer(playerId);
        return player != null ? player.getName() : String.valueOf(playerId);
    }
}
