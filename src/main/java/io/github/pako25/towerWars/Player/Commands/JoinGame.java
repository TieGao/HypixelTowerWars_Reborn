package io.github.pako25.towerWars.Player.Commands;

import io.github.pako25.towerWars.GameManagment.GameManager;
import io.github.pako25.towerWars.Player.TWPlayer;
import io.github.pako25.towerWars.application.match.MatchPermissions;
import io.github.pako25.towerWars.application.match.MatchService;
import io.github.pako25.towerWars.domain.match.JoinOutcome;
import io.github.pako25.towerWars.domain.match.JoinResult;
import io.github.pako25.towerWars.domain.match.JoinSource;
import io.github.pako25.towerWars.lang.Lang;
import io.github.pako25.towerWars.team.TeamMode;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class JoinGame implements SubcommandHandler {
    private final GameManager gameManager;
    private final MatchService matchService;

    public JoinGame(GameManager gameManager, MatchService matchService) {
        this.gameManager = gameManager;
        this.matchService = matchService;
    }

    @Override
    public void onCommand(TWPlayer twPlayer, String[] args) {
        if (!twPlayer.getPlayer().hasPermission(MatchPermissions.PLAY)) {
            twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "common.no_permission"));
            return;
        }
        if (twPlayer.isInEditor()) {
            twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "command.in_editor"));
            return;
        }

        // /towerwars join <arena> [solo|team]
        if (args.length != 1 && args.length != 2) {
            twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "teams.join_usage"));
            return;
        }
        String arena = args[0];
        TeamMode mode;
        if (args.length == 2) {
            mode = TeamMode.parse(args[1]);
            if (mode == null) {
                twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "teams.invalid_mode", args[1]));
                return;
            }
        } else {
            mode = gameManager.resolveDefaultMode();
        }

        // All state, permission and arena gates are evaluated once by MatchService.
        JoinOutcome outcome = matchService.join(twPlayer, JoinSource.COMMAND, arena, mode);
        sendFailure(twPlayer, outcome.result(), arena, matchService);
    }

    /** Maps a structured join failure onto the existing localised messages. */
    public static void sendFailure(TWPlayer twPlayer, JoinResult result, String arenaName,
                                   MatchService matchService) {
        if (result == JoinResult.SUCCESS) return;
        switch (result) {
            case NO_PERMISSION ->
                    twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "common.no_permission"));
            case NOT_IDLE -> twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "join.already_in_game"));
            case ARENA_NOT_FOUND ->
                    twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "join.arena_not_found"));
            case ARENA_DISABLED ->
                    twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "join.arena_disabled"));
            case ARENA_OCCUPIED ->
                    twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "join.arena_occupied"));
            case TEAMS_DISABLED ->
                    twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "teams.disabled"));
            case MODE_CONFLICT -> {
                var existing = matchService.gameManager().getQueueForArena(arenaName);
                if (existing != null) {
                    var modeName = Lang.c(twPlayer.getPlayer(),
                            existing.getMode() == TeamMode.TEAM ? "teams.mode_team" : "teams.mode_solo");
                    twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "teams.arena_other_mode", modeName));
                } else {
                    twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "join.arena_occupied"));
                }
            }
            case ALREADY_IN_QUEUE ->
                    twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "queue.already_in_queue"));
            case QUEUE_FULL ->
                    twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "queue.arena_unavailable"));
            case CANCELLED ->
                    twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "queue.join_cancelled"));
            case MEMBER_OFFLINE, MEMBER_BUSY, INTERNAL_ERROR ->
                    twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "common.error"));
        }
    }

    @Override
    public List<String> onTabComplete(TWPlayer twPlayer, String[] args) {
        if (!twPlayer.getPlayer().hasPermission(MatchPermissions.PLAY)) return List.of();
        if (!twPlayer.isIdle()) return List.of();
        if (args.length > 2) return List.of();
        if (args.length == 2) {
            List<String> modes = new ArrayList<>();
            modes.add(TeamMode.SOLO.key());
            if (gameManager.isTeamModeEnabled()) modes.add(TeamMode.TEAM.key());
            String prefix = args[1].toLowerCase(Locale.ROOT);
            return modes.stream().filter(s -> s.startsWith(prefix)).toList();
        }
        return gameManager.getAvailableArenas();
    }
}
