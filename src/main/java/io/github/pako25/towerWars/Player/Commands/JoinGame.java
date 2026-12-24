package io.github.pako25.towerWars.Player.Commands;

import io.github.pako25.towerWars.GameManagment.GameManager;
import io.github.pako25.towerWars.Player.TWPlayer;
import io.github.pako25.towerWars.lang.Lang;
import io.github.pako25.towerWars.team.TeamMode;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class JoinGame implements SubcommandHandler {
    private final GameManager gameManager;

    public JoinGame(GameManager gameManager) {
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

        if (twPlayer.isInGame() || twPlayer.isInLobby() || twPlayer.isSpectating()) {
            twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "join.already_in_game"));
            return;
        }

        // /towerwars join <arena> [solo|team]
        if (args.length != 1 && args.length != 2) {
            twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "teams.join_usage"));
            return;
        }
        String arena = args[0];
        GameManager queue = gameManager;

        TeamMode mode;
        if (args.length == 2) {
            mode = TeamMode.parse(args[1]);
            if (mode == null) {
                twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "teams.invalid_mode", args[1]));
                return;
            }
            if (mode == TeamMode.TEAM && !queue.isTeamModeEnabled()) {
                twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "teams.disabled"));
                return;
            }
        } else {
            // No mode argument: teams.default_mode (team falls back to solo while
            // teams.enabled is false).
            mode = queue.resolveDefaultMode();
        }

        if (!queue.arenaExists(arena)) {
            twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "join.arena_not_found"));
            return;
        }

        if (!gameManager.isArenaEnabled(arena)) {
            twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "join.arena_disabled"));
            return;
        }

        if (!queue.isArenaFree(arena)) {
            twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "join.arena_occupied"));
            return;
        }

        queue.joinQueue(twPlayer, arena, mode);
    }

    @Override
    public List<String> onTabComplete(TWPlayer twPlayer, String[] args) {
        if (!twPlayer.getPlayer().hasPermission("towerwars.play")) return List.of();
        if (twPlayer.isInEditor() || twPlayer.isInGame() || twPlayer.isInLobby() || twPlayer.isSpectating()) return List.of();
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
