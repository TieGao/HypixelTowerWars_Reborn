package io.github.pako25.towerWars.Player.Commands;

import io.github.pako25.towerWars.GameManagment.GameManager;
import io.github.pako25.towerWars.Player.TWPlayer;
import io.github.pako25.towerWars.lang.Lang;

import java.util.List;

public class LeaveGame implements SubcommandHandler {
    private final GameManager gameManager;

    public LeaveGame(GameManager gameManager) {
        this.gameManager = gameManager;
    }

    @Override
    public void onCommand(TWPlayer twPlayer, String[] args) {
        if (!twPlayer.getPlayer().hasPermission("towerwars.play")) {
            twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "common.no_permission"));
            return;
        }

        if (twPlayer.isInEditor()) {
            twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "command.in_editor"));
            return;
        }
        if (!twPlayer.isInGame() && !twPlayer.isInLobby() && !twPlayer.isPreparing() && !twPlayer.isSpectating()) {
            twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "leave.not_in_game"));
            return;
        }

        if (args.length != 0) {
            twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "leave.usage"));
            return;
        }
        gameManager.leaveQueue(twPlayer);
    }

    @Override
    public List<String> onTabComplete(TWPlayer twPlayer, String[] args) {
        return List.of();
    }
}
