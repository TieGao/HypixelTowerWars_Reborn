package io.github.pako25.towerWars.player.Commands;

import io.github.pako25.towerWars.companion.CompanionLane;
import io.github.pako25.towerWars.companion.CompanionManager;
import io.github.pako25.towerWars.game.Game;
import io.github.pako25.towerWars.lang.Lang;
import io.github.pako25.towerWars.player.TWPlayer;
import org.bukkit.entity.Player;

/**
 * {@code /towerwars companion list}: live diagnostics of the companion lanes in
 * the caller's own match.
 *
 * <p>Read-only on purpose: companions are tuned through {@code settings.yml},
 * not through per-match commands, so there is nothing here that can change a
 * running game.</p>
 */
public final class CompanionCommand {

    private CompanionCommand() {
    }

    public static void run(TWPlayer twPlayer, String[] args) {
        Player player = twPlayer.getPlayer();
        if (args.length != 1 || !args[0].equalsIgnoreCase("list")) {
            player.sendMessage(Lang.c(player, "command.companion.usage", "towerwars"));
            return;
        }
        Game game = twPlayer.getGame();
        CompanionManager companions = game == null ? null : game.getCompanions();
        if (companions == null || companions.size() == 0) {
            player.sendMessage(Lang.c(player, "command.companion.list_empty"));
            return;
        }
        player.sendMessage(Lang.c(player, "command.companion.list_header"));
        for (CompanionLane lane : companions.all()) {
            var track = lane.getTrack();
            int towers = track == null ? 0 : track.getTowers().size();
            int gold = track == null || track.getTeamState() == null ? 0 : track.getTeamState().getCoin();
            int income = track == null || track.getTeamState() == null ? 0 : track.getTeamState().getIncome();
            player.sendMessage(Lang.c(player, "command.companion.list_line",
                    lane.getName(), towers, gold, income, lane.getSecondsUntilDecision()));
        }
    }
}
