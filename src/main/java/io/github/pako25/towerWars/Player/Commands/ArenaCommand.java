package io.github.pako25.towerWars.Player.Commands;

import io.github.pako25.towerWars.CustomConfig;
import io.github.pako25.towerWars.Editor.ArenaEditor;
import io.github.pako25.towerWars.GameManagment.GameManager;
import io.github.pako25.towerWars.Player.TWPlayer;
import io.github.pako25.towerWars.lang.Lang;
import net.kyori.adventure.text.Component;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

public class ArenaCommand implements SubcommandHandler {
    @Override
    public void onCommand(TWPlayer twPlayer, String[] args) {

        if (args.length == 0) {
            twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "arena.usage"));
            return;
        }

        String subcommand = args[0].toLowerCase();

        switch (subcommand) {
            case "list":
                if (!twPlayer.getPlayer().hasPermission("towerwars.list")) {
                    twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "common.no_permission"));
                    return;
                }
                if (args.length != 1) {
                    twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "arena.list.usage"));
                    return;
                }
                List<String> allArenas = GameManager.getInstance().getAllArenas();
                Player player = twPlayer.getPlayer();
                Component message = Lang.c(player, "arena.list.header");
                for (String arenaName : allArenas) {
                    FileConfiguration cfg = CustomConfig.getFileConfiguration(arenaName);
                    boolean enabled = cfg.getBoolean("enabled");
                    boolean available = GameManager.getInstance().isArenaFree(arenaName);
                    Component enabledText = Lang.c(player, enabled ? "arena.status.enabled" : "arena.status.disabled");
                    Component availableText = Lang.c(player, available ? "arena.status.free" : "arena.status.occupied");
                    message = message.append(Component.newline())
                            .append(Lang.c(player, "arena.list.entry", arenaName, enabledText, availableText));
                }
                player.sendMessage(message);
                break;

            case "configure":
                if (!twPlayer.getPlayer().hasPermission("towerwars.configure")) {
                    twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "common.no_permission"));
                    return;
                }
                if (twPlayer.isInGame() || twPlayer.isInLobby() || twPlayer.isSpectating()) {
                    twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "arena.configure.in_game"));
                    return;
                }
                if (twPlayer.isInEditor()) {
                    twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "arena.configure.already_editing"));
                    return;
                }
                if (args.length != 2) {
                    twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "arena.configure.usage"));
                    return;
                }
                ArenaEditor.newInstance(args[1], twPlayer);
                break;

            case "saveconfiguration":
                if (twPlayer.getPlayer().isConversing()) {
                    twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "arena.answer_first"));
                    return;
                }
                if (!twPlayer.getPlayer().hasPermission("towerwars.configure")) {
                    twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "common.no_permission"));
                    return;
                }
                if (args.length != 1) {
                    twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "arena.list.usage"));
                    return;
                }
                if (!twPlayer.isInEditor()) {
                    twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "arena.not_editing"));
                    return;
                }
                ArenaEditor.closeInstanceByPlayer(twPlayer, true);
                break;

            case "discardconfiguration":
                if (twPlayer.getPlayer().isConversing()) {
                    twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "arena.answer_first"));
                    return;
                }
                if (!twPlayer.getPlayer().hasPermission("towerwars.configure")) {
                    twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "common.no_permission"));
                    return;
                }
                if (args.length != 1) {
                    twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "arena.list.usage"));
                    return;
                }
                if (!twPlayer.isInEditor()) {
                    twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "arena.not_editing"));
                    return;
                }
                ArenaEditor.closeInstanceByPlayer(twPlayer, false);
                break;

            default:
                twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "arena.unknown_subcommand", subcommand));
                break;
        }

    }

    @Override
    public List<String> onTabComplete(TWPlayer twPlayer, String[] args) {

        if (args.length == 1) {
            List<String> availableSubcommands = new ArrayList<>();
            if (twPlayer.getPlayer().hasPermission("towerwars.configure")) {
                availableSubcommands.addAll(List.of("configure", "saveconfiguration", "discardconfiguration"));
            }
            if (twPlayer.getPlayer().hasPermission("towerwars.list")) {
                availableSubcommands.add("list");
            }
            return availableSubcommands.stream().filter(s -> s.toLowerCase().startsWith(args[0].toLowerCase())).toList();
        }

        if (args.length != 0 && args[0].equals("configure") && twPlayer.getPlayer().hasPermission("towerwars.configure"))
            return GameManager.getInstance().getAllArenas().stream().filter(arenaName -> GameManager.getInstance().isArenaFree(arenaName) && arenaName.toLowerCase().startsWith(args[1].toLowerCase())).toList();

        return List.of();
    }
}
