package io.github.pako25.towerWars.Player.Commands;

import io.github.pako25.towerWars.Player.TWPlayer;
import io.github.pako25.towerWars.Skill.SkillManager;
import io.github.pako25.towerWars.Skill.SkillType;
import io.github.pako25.towerWars.lang.Lang;
import org.bukkit.entity.Player;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * /towerwars skill [fireball|freeze|nuke|cosmic_anomaly|overcharge]
 *
 * <p>With no argument it opens the selection menu. The selection is locked as
 * soon as the player is in a game; in a game the command only reports the
 * current skill.</p>
 */
public final class SkillCommand {

    private final SkillManager skillManager;

    public SkillCommand(SkillManager skillManager) {
        this.skillManager = skillManager;
    }

    public void run(TWPlayer twPlayer, String[] args) {
        if (twPlayer == null) return;
        Player player = twPlayer.getPlayer();
        if (!player.hasPermission("towerwars.skill")) {
            player.sendMessage(Lang.c(player, "skill.no_permission"));
            return;
        }
        if (args.length > 1) {
            player.sendMessage(Lang.c(player, "skill.usage"));
            return;
        }
        if (twPlayer.isInGame() || twPlayer.isSpectating()) {
            player.sendMessage(Lang.c(player, "skill.locked_in_game"));
            player.sendMessage(Lang.c(player, "skill.current",
                    Lang.c(player, skillManager.getActiveSkill(twPlayer).nameKey())));
            return;
        }
        if (args.length == 0) {
            skillManager.openMenu(twPlayer);
            return;
        }
        SkillType skill = SkillType.fromString(args[0]);
        if (skill == null) {
            player.sendMessage(Lang.c(player, "skill.unknown", args[0]));
            player.sendMessage(Lang.c(player, "skill.usage"));
            return;
        }
        skillManager.selectSkill(twPlayer, skill);
    }

    public List<String> tabComplete(TWPlayer twPlayer, String[] args) {
        if (twPlayer == null) return List.of();
        Player player = twPlayer.getPlayer();
        if (!player.hasPermission("towerwars.skill") || twPlayer.isInGame() || twPlayer.isSpectating()) return List.of();
        if (args.length > 1) return List.of();
        String prefix = args.length == 1 ? args[0].toLowerCase(Locale.ROOT) : "";
        return Arrays.stream(SkillType.values())
                .map(SkillType::configKey)
                .filter(key -> key.startsWith(prefix))
                .toList();
    }
}
