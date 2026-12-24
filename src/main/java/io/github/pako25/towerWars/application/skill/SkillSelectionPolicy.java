package io.github.pako25.towerWars.application.skill;

import io.github.pako25.towerWars.Player.TWPlayer;
import io.github.pako25.towerWars.lang.Lang;
import org.bukkit.entity.Player;

/** Guards shared by the skill menu, /towerwars skill and skill selection. */
public final class SkillSelectionPolicy {

    private SkillSelectionPolicy() {
    }

    public static boolean canSelect(TWPlayer twPlayer, String activeNameKey) {
        Player player = twPlayer.getPlayer();
        if (!player.hasPermission("towerwars.skill")) {
            player.sendMessage(Lang.c(player, "skill.no_permission"));
            return false;
        }
        if (twPlayer.isInGame() || twPlayer.isSpectating()) {
            player.sendMessage(Lang.c(player, "skill.locked_in_game"));
            player.sendMessage(Lang.c(player, "skill.current", Lang.c(player, activeNameKey)));
            return false;
        }
        if (twPlayer.isInEditor()) {
            player.sendMessage(Lang.c(player, "command.in_editor"));
            return false;
        }
        return true;
    }
}
