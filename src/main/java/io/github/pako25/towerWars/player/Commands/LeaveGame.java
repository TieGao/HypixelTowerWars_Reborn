package io.github.pako25.towerWars.player.Commands;

import io.github.pako25.towerWars.player.TWPlayer;
import io.github.pako25.towerWars.application.match.MatchPermissions;
import io.github.pako25.towerWars.application.match.MatchService;
import io.github.pako25.towerWars.domain.session.SessionState;
import io.github.pako25.towerWars.lang.Lang;

import java.util.List;

public class LeaveGame implements SubcommandHandler {
    private final MatchService matchService;

    public LeaveGame(MatchService matchService) {
        this.matchService = matchService;
    }

    @Override
    public void onCommand(TWPlayer twPlayer, String[] args) {
        if (!twPlayer.getPlayer().hasPermission(MatchPermissions.PLAY)) {
            twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "common.no_permission"));
            return;
        }

        if (twPlayer.state() == SessionState.EDITING) {
            twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "command.in_editor"));
            return;
        }
        if (twPlayer.isIdle()) {
            twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "leave.not_in_game"));
            return;
        }

        if (args.length != 0) {
            twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "leave.usage"));
            return;
        }
        matchService.leave(twPlayer, twPlayer.getPlayer()::hasPermission);
    }

    @Override
    public List<String> onTabComplete(TWPlayer twPlayer, String[] args) {
        return List.of();
    }
}
