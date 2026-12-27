package io.github.pako25.towerWars.Player.Commands;

import io.github.pako25.towerWars.GameManagment.GameManager;
import io.github.pako25.towerWars.GameManagment.GameQueue;
import io.github.pako25.towerWars.Player.TWPlayer;
import io.github.pako25.towerWars.config.Settings;
import io.github.pako25.towerWars.lang.Lang;
import io.github.pako25.towerWars.application.match.MatchPermissions;
import io.github.pako25.towerWars.application.match.MatchService;
import io.github.pako25.towerWars.domain.match.JoinOutcome;
import io.github.pako25.towerWars.domain.match.JoinResult;
import io.github.pako25.towerWars.domain.match.JoinSource;
import io.github.pako25.towerWars.application.party.PartyManager;
import io.github.pako25.towerWars.application.party.PartyManager.Result;
import io.github.pako25.towerWars.team.TeamMode;
import io.github.pako25.towerWars.team.TeamRules;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * /towerwars party <invite|accept|leave|kick|list|disband|join>
 *
 * <p>Free team formation for the TEAM queue: the leader invites players, the
 * invitee accepts, and the leader then takes the whole (online) party into an
 * arena's TEAM queue with {@code join}. All state lives in
 * {@link PartyManager}; this class only validates command arguments, calls the
 * manager and sends the localized messages.</p>
 */
public final class PartyCommand {

    private static final List<String> SUBCOMMANDS =
            List.of("invite", "accept", "leave", "kick", "list", "disband", "join");

    private final PartyManager partyManager;
    private final GameManager gameManager;
    private final MatchService matchService;

    public PartyCommand(PartyManager partyManager, GameManager gameManager, MatchService matchService) {
        this.partyManager = partyManager;
        this.gameManager = gameManager;
        this.matchService = matchService;
    }

    public void run(TWPlayer twPlayer, String[] args) {
        if (twPlayer == null) return;
        Player player = twPlayer.getPlayer();
        if (player == null) return;
        if (!player.hasPermission(MatchPermissions.PLAY)) {
            player.sendMessage(Lang.c(player, "common.no_permission"));
            return;
        }
        if (args == null || args.length == 0) {
            sendUsage(player);
            return;
        }

        String subcommand = args[0].toLowerCase(Locale.ROOT);
        switch (subcommand) {
            case "invite" -> invite(twPlayer, args);
            case "accept" -> accept(twPlayer, args);
            case "leave" -> leave(twPlayer, args);
            case "kick" -> kick(twPlayer, args);
            case "list" -> list(twPlayer, args);
            case "disband" -> disband(twPlayer, args);
            case "join" -> join(twPlayer, args);
            default -> {
                player.sendMessage(Lang.c(player, "party.unknown_subcommand", args[0]));
                sendUsage(player);
            }
        }
    }

    // ------------------------------------------------------------------
    // Subcommands
    // ------------------------------------------------------------------

    private void invite(TWPlayer twPlayer, String[] args) {
        Player player = twPlayer.getPlayer();
        if (notNow(twPlayer)) return;
        if (args.length != 2) {
            player.sendMessage(Lang.c(player, "party.invite.usage"));
            return;
        }

        String targetName = args[1];
        Player target = Bukkit.getPlayerExact(targetName);
        if (target == null) {
            player.sendMessage(Lang.c(player, "party.invite.target_offline", targetName));
            return;
        }
        if (target.getUniqueId().equals(player.getUniqueId())) {
            player.sendMessage(Lang.c(player, "party.invite.self"));
            return;
        }

        PartyManager manager = partyManager;
        Result result = manager.invite(player.getUniqueId(), target.getUniqueId());
        long seconds = PartyManager.INVITE_TIMEOUT_MILLIS / 1000L;
        switch (result) {
            case OK -> {
                player.sendMessage(Lang.c(player, "party.invite.sent", target.getName(), seconds));
                target.sendMessage(Lang.c(target, "party.invite.received", player.getName(), seconds));
            }
            case SELF -> player.sendMessage(Lang.c(player, "party.invite.self"));
            case NOT_LEADER -> player.sendMessage(Lang.c(player, "party.invite.not_leader"));
            case TARGET_IN_PARTY -> player.sendMessage(Lang.c(player, "party.invite.target_in_party", target.getName()));
            case PARTY_FULL -> player.sendMessage(Lang.c(player, "party.invite.full",
                    manager.getPartyMembers(player.getUniqueId()).size(), manager.getMaxPartySize()));
            default -> player.sendMessage(Lang.c(player, "party.generic_error"));
        }
    }

    private void accept(TWPlayer twPlayer, String[] args) {
        Player player = twPlayer.getPlayer();
        if (notNow(twPlayer)) return;
        if (args.length != 1) {
            player.sendMessage(Lang.c(player, "party.accept.usage"));
            return;
        }

        PartyManager manager = partyManager;
        UUID playerId = player.getUniqueId();
        Result result = manager.accept(playerId);
        switch (result) {
            case OK -> {
                UUID leaderId = manager.getLeader(playerId);
                player.sendMessage(Lang.c(player, "party.accept.joined", nameOf(leaderId)));
                for (UUID member : manager.getPartyMembers(playerId)) {
                    if (member.equals(playerId)) continue;
                    send(member, "party.accept.member_joined", player.getName());
                }
            }
            case ALREADY_IN_PARTY -> player.sendMessage(Lang.c(player, "party.accept.already_in_party"));
            case NO_INVITE -> player.sendMessage(Lang.c(player, "party.accept.no_invite"));
            case INVITE_EXPIRED -> player.sendMessage(Lang.c(player, "party.accept.expired"));
            case PARTY_GONE -> player.sendMessage(Lang.c(player, "party.accept.party_gone"));
            case PARTY_FULL -> player.sendMessage(Lang.c(player, "party.accept.party_full"));
            default -> player.sendMessage(Lang.c(player, "party.generic_error"));
        }
    }

    private void leave(TWPlayer twPlayer, String[] args) {
        Player player = twPlayer.getPlayer();
        if (notNow(twPlayer)) return;
        if (args.length != 1) {
            player.sendMessage(Lang.c(player, "party.leave.usage"));
            return;
        }

        PartyManager manager = partyManager;
        UUID playerId = player.getUniqueId();
        List<UUID> before = manager.getPartyMembers(playerId);
        if (before.isEmpty()) {
            player.sendMessage(Lang.c(player, "party.leave.not_in_party"));
            return;
        }
        boolean wasLeader = before.get(0).equals(playerId);
        if (manager.leave(playerId) != Result.OK) {
            player.sendMessage(Lang.c(player, "party.leave.not_in_party"));
            return;
        }
        player.sendMessage(Lang.c(player, "party.leave.left"));

        List<UUID> remaining = new ArrayList<>(before);
        remaining.remove(playerId);
        for (UUID member : remaining) {
            send(member, "party.leave.member_left", player.getName());
        }
        if (remaining.size() < 2) {
            // Only one player was left behind: the party is dissolved.
            for (UUID member : remaining) {
                send(member, "party.disbanded_single");
            }
        } else if (wasLeader) {
            UUID newLeader = remaining.get(0);
            send(newLeader, "party.leave.new_leader", nameOf(newLeader));
        }
    }

    private void kick(TWPlayer twPlayer, String[] args) {
        Player player = twPlayer.getPlayer();
        if (notNow(twPlayer)) return;
        if (args.length != 2) {
            player.sendMessage(Lang.c(player, "party.kick.usage"));
            return;
        }

        PartyManager manager = partyManager;
        UUID leaderId = player.getUniqueId();
        List<UUID> before = manager.getPartyMembers(leaderId);
        if (before.isEmpty()) {
            player.sendMessage(Lang.c(player, "party.kick.not_in_party"));
            return;
        }
        if (!before.get(0).equals(leaderId)) {
            player.sendMessage(Lang.c(player, "party.kick.not_leader"));
            return;
        }

        String targetName = args[1];
        Player target = Bukkit.getPlayerExact(targetName);
        if (target == null) {
            player.sendMessage(Lang.c(player, "party.kick.target_not_found", targetName));
            return;
        }
        if (target.getUniqueId().equals(leaderId)) {
            player.sendMessage(Lang.c(player, "party.kick.self"));
            return;
        }
        if (!before.contains(target.getUniqueId())) {
            player.sendMessage(Lang.c(player, "party.kick.target_not_found", target.getName()));
            return;
        }

        Result result = manager.kick(leaderId, target.getUniqueId());
        switch (result) {
            case OK -> {
                target.sendMessage(Lang.c(target, "party.kick.kicked_target", player.getName()));
                for (UUID member : before) {
                    if (member.equals(target.getUniqueId())) continue;
                    send(member, "party.kick.kicked", target.getName());
                }
                if (before.size() < 3) {
                    // Two-member party: after the kick only the leader is left.
                    player.sendMessage(Lang.c(player, "party.disbanded_single"));
                }
            }
            case NOT_IN_PARTY -> player.sendMessage(Lang.c(player, "party.kick.not_in_party"));
            case NOT_LEADER -> player.sendMessage(Lang.c(player, "party.kick.not_leader"));
            case SELF -> player.sendMessage(Lang.c(player, "party.kick.self"));
            case TARGET_NOT_IN_PARTY -> player.sendMessage(Lang.c(player, "party.kick.target_not_found", target.getName()));
            default -> player.sendMessage(Lang.c(player, "party.generic_error"));
        }
    }

    private void list(TWPlayer twPlayer, String[] args) {
        Player player = twPlayer.getPlayer();
        if (args.length != 1) {
            player.sendMessage(Lang.c(player, "party.list.usage"));
            return;
        }

        PartyManager manager = partyManager;
        List<UUID> members = manager.getPartyMembers(player.getUniqueId());
        if (members.isEmpty()) {
            player.sendMessage(Lang.c(player, "party.list.not_in_party"));
            return;
        }
        player.sendMessage(Lang.c(player, "party.list.header", members.size(), manager.getMaxPartySize()));
        UUID leaderId = members.get(0);
        for (UUID member : members) {
            String name = nameOf(member);
            if (member.equals(leaderId)) {
                player.sendMessage(Lang.c(player, "party.list.leader", name));
            } else {
                player.sendMessage(Lang.c(player, "party.list.member", name));
            }
        }
    }

    private void disband(TWPlayer twPlayer, String[] args) {
        Player player = twPlayer.getPlayer();
        if (notNow(twPlayer)) return;
        if (args.length != 1) {
            player.sendMessage(Lang.c(player, "party.disband.usage"));
            return;
        }

        PartyManager manager = partyManager;
        UUID playerId = player.getUniqueId();
        List<UUID> before = manager.getPartyMembers(playerId);
        if (before.isEmpty()) {
            player.sendMessage(Lang.c(player, "party.disband.not_in_party"));
            return;
        }
        if (!before.get(0).equals(playerId)) {
            player.sendMessage(Lang.c(player, "party.disband.not_leader"));
            return;
        }

        Result result = manager.disband(playerId);
        switch (result) {
            case OK -> {
                player.sendMessage(Lang.c(player, "party.disband.done"));
                for (UUID member : before) {
                    if (member.equals(playerId)) continue;
                    send(member, "party.disband.notice");
                }
            }
            case NOT_IN_PARTY -> player.sendMessage(Lang.c(player, "party.disband.not_in_party"));
            case NOT_LEADER -> player.sendMessage(Lang.c(player, "party.disband.not_leader"));
            default -> player.sendMessage(Lang.c(player, "party.generic_error"));
        }
    }

    private void join(TWPlayer twPlayer, String[] args) {
        Player player = twPlayer.getPlayer();
        if (notNow(twPlayer)) return;
        if (args.length != 2) {
            player.sendMessage(Lang.c(player, "party.join.usage"));
            return;
        }

        PartyManager manager = partyManager;
        UUID leaderId = player.getUniqueId();
        List<UUID> members = manager.getPartyMembers(leaderId);
        if (members.isEmpty()) {
            player.sendMessage(Lang.c(player, "party.join.not_in_party"));
            return;
        }
        if (!members.get(0).equals(leaderId)) {
            player.sendMessage(Lang.c(player, "party.join.not_leader"));
            return;
        }
        if (!gameManager.isTeamModeEnabled()) {
            player.sendMessage(Lang.c(player, "party.join.team_disabled"));
            return;
        }

        String arena = args[1];
        if (!gameManager.arenaExists(arena)) {
            player.sendMessage(Lang.c(player, "party.join.arena_not_found"));
            return;
        }
        if (!gameManager.isArenaEnabled(arena)) {
            player.sendMessage(Lang.c(player, "party.join.arena_disabled"));
            return;
        }
        if (!gameManager.isArenaFree(arena)) {
            player.sendMessage(Lang.c(player, "party.join.arena_occupied"));
            return;
        }

        // An existing queue for the arena must be a TEAM queue; a solo queue
        // blocks the arena for the team mode.
        GameQueue existing = gameManager.getQueueForArena(arena);
        if (existing != null && existing.getMode() != TeamMode.TEAM) {
            Component modeName = Lang.c(player,
                    existing.getMode() == TeamMode.SOLO ? "teams.mode_solo" : "teams.mode_team");
            player.sendMessage(Lang.c(player, "party.join.arena_other_mode", modeName));
            return;
        }

        // A waiting TEAM queue already fixed its team size; otherwise the
        // current setting applies.
        int teamSize = existing != null
                ? existing.getTeamSize()
                : TeamRules.effectiveTeamSize(Settings.getInt("teams.team_size"));
        if (members.size() < teamSize) {
            player.sendMessage(Lang.c(player, "party.join.too_few", teamSize, members.size()));
            return;
        }
        if (members.size() > teamSize) {
            player.sendMessage(Lang.c(player, "party.join.too_many", members.size(), teamSize));
            return;
        }

        // Pre-check every member before adding anyone, because joinQueue()
        // returns void and a failure halfway would leave the party split
        // between the queue and the lobby.
        for (UUID member : members) {
            Player online = Bukkit.getPlayer(member);
            if (online == null) {
                player.sendMessage(Lang.c(player, "party.join.member_offline", nameOf(member)));
                return;
            }
            TWPlayer twMember = TWPlayer.getTWPlayer(member);
            if (twMember == null || !twMember.isIdle()) {
                player.sendMessage(Lang.c(player, "party.join.member_busy", online.getName()));
                return;
            }
        }
        if (existing != null) {
            int remainingSlots = existing.getMaxPlayers() - existing.getPlayers().size();
            if (remainingSlots < members.size()) {
                player.sendMessage(Lang.c(player, "party.join.no_space", remainingSlots));
                return;
            }
        }

        // Every party-specific check passed; delegate the shared permission,
        // state and arena gates to MatchService and its atomic batch entry.
        List<TWPlayer> batch = new ArrayList<>();
        for (UUID member : members) {
            TWPlayer twMember = TWPlayer.getTWPlayer(member);
            if (twMember != null) batch.add(twMember);
        }
        JoinOutcome outcome = matchService.join(batch, JoinSource.PARTY, arena, TeamMode.TEAM);
        if (!outcome.isSuccess()) {
            UUID failed = outcome.failedMember();
            if (outcome.result() == JoinResult.CANCELLED) {
                // A third-party plugin cancelled one member's queue join; the
                // whole batch was rejected before anyone was queued.
                player.sendMessage(Lang.c(player, "queue.join_cancelled"));
            } else if (failed != null) {
                player.sendMessage(Lang.c(player, "party.join.member_busy", nameOf(failed)));
            } else {
                JoinGame.sendFailure(twPlayer, outcome.result(), arena, matchService);
            }
            return;
        }
        for (UUID member : members) {
            send(member, "party.join.started", arena, members.size());
        }
    }

    // ------------------------------------------------------------------
    // Tab completion
    // ------------------------------------------------------------------

    public List<String> tabComplete(TWPlayer twPlayer, String[] args) {
        if (twPlayer == null) return List.of();
        Player player = twPlayer.getPlayer();
        if (player == null || !player.hasPermission("towerwars.play")) return List.of();
        if (args == null || args.length == 0) return SUBCOMMANDS;

        if (args.length == 1) {
            String prefix = args[0].toLowerCase(Locale.ROOT);
            return SUBCOMMANDS.stream().filter(sub -> sub.startsWith(prefix)).toList();
        }
        if (args.length > 2) return List.of();

        String subcommand = args[0].toLowerCase(Locale.ROOT);
        String prefix = args[1].toLowerCase(Locale.ROOT);
        switch (subcommand) {
            case "invite" -> {
                return Bukkit.getOnlinePlayers().stream()
                        .filter(online -> !online.getUniqueId().equals(player.getUniqueId()))
                        .map(online -> online.getName())
                        .filter(name -> name.toLowerCase(Locale.ROOT).startsWith(prefix))
                        .toList();
            }
            case "kick" -> {
                PartyManager manager = partyManager;
                List<UUID> members = manager.getPartyMembers(player.getUniqueId());
                if (members.isEmpty() || !members.get(0).equals(player.getUniqueId())) return List.of();
                return members.stream()
                        .skip(1)
                        .map(this::nameOf)
                        .filter(name -> name.toLowerCase(Locale.ROOT).startsWith(prefix))
                        .toList();
            }
            case "join" -> {
                return gameManager.getAvailableArenas().stream()
                        .filter(arena -> arena.toLowerCase(Locale.ROOT).startsWith(prefix))
                        .toList();
            }
            default -> {
                return List.of();
            }
        }
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    /** Party management is refused while the player is in a game or lobby. */
    private boolean notNow(TWPlayer twPlayer) {
        if (twPlayer.isInGame() || twPlayer.isInLobby() || twPlayer.isPreparing() || twPlayer.isSpectating()) {
            twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "party.not_now"));
            return true;
        }
        return false;
    }

    private void sendUsage(Player player) {
        for (Component line : Lang.list(player, "party.usage")) {
            player.sendMessage(line);
        }
    }

    private void send(UUID playerId, String key, Object... args) {
        Player online = Bukkit.getPlayer(playerId);
        if (online != null) online.sendMessage(Lang.c(online, key, args));
    }

    private String nameOf(UUID playerId) {
        if (playerId == null) return "";
        Player online = Bukkit.getPlayer(playerId);
        return online != null ? online.getName() : playerId.toString();
    }
}
