package io.github.pako25.towerWars.Player.Commands;

import io.github.pako25.towerWars.config.CustomConfig;
import io.github.pako25.towerWars.Editor.ArenaEditor;
import io.github.pako25.towerWars.GameManagment.GameManager;
import io.github.pako25.towerWars.Player.TWPlayer;
import io.github.pako25.towerWars.lang.Lang;
import net.kyori.adventure.text.Component;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

public class ArenaCommand implements SubcommandHandler {
    /** Arena names are used as config file names; allow no path separators or dots. */
    private static final Pattern ARENA_NAME_PATTERN = Pattern.compile("^[A-Za-z0-9_-]{1,64}$");
    private final GameManager gameManager;

    public ArenaCommand(GameManager gameManager) {
        this.gameManager = gameManager;
    }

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
                List<String> allArenas = gameManager.getAllArenas();
                Player player = twPlayer.getPlayer();
                Component message = Lang.c(player, "arena.list.header");
                for (String arenaName : allArenas) {
                    FileConfiguration cfg = CustomConfig.getFileConfiguration(arenaName);
                    boolean enabled = cfg.getBoolean("enabled");
                    boolean available = gameManager.isArenaFree(arenaName);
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
                // P0-01: the editor is an idle-state action. Reject every non-idle
                // session before anything mutates flags, inventory or position.
                if (twPlayer.isInEditor()) {
                    twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "arena.configure.already_editing"));
                    return;
                }
                if (twPlayer.isInGame() || twPlayer.isInLobby() || twPlayer.isPreparing()
                        || twPlayer.isSpectating() || twPlayer.isReconnecting()) {
                    twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "join.already_in_game"));
                    return;
                }
                if (args.length != 2) {
                    twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "arena.configure.usage"));
                    return;
                }
                String arenaName = args[1];
                if (!ARENA_NAME_PATTERN.matcher(arenaName).matches()) {
                    twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "arena.configure.usage"));
                    return;
                }
                // Refuse to edit a running match or an arena that already has a
                // queue waiting for it.
                if (!gameManager.isArenaFree(arenaName)
                        || gameManager.getQueueForArena(arenaName) != null) {
                    twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "join.arena_occupied"));
                    return;
                }
                ArenaEditor.newInstance(arenaName, twPlayer, gameManager);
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
                ArenaEditor.saveInstanceByPlayer(twPlayer);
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
                ArenaEditor.discardInstanceByPlayer(twPlayer);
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
            return gameManager.getAllArenas().stream().filter(arenaName -> gameManager.isArenaFree(arenaName) && arenaName.toLowerCase().startsWith(args[1].toLowerCase())).toList();

        return List.of();
    }
}
