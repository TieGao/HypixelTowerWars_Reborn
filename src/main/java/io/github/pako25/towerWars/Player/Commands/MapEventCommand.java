package io.github.pako25.towerWars.Player.Commands;

import io.github.pako25.towerWars.GameManagment.GameManager;
import io.github.pako25.towerWars.GameManagment.MapEventManager;
import io.github.pako25.towerWars.lang.Lang;
import org.bukkit.command.CommandSender;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * {@code /towerwars mapevent <arena> [fall]} — manually triggers a replica-only
 * map event in the running game of that arena. Works from the console too and
 * regardless of {@code map_events.enabled} (useful for testing).
 */
public final class MapEventCommand {

    private final GameManager gameManager;
    private final MapEventManager mapEventManager;

    public MapEventCommand(GameManager gameManager, MapEventManager mapEventManager) {
        this.gameManager = gameManager;
        this.mapEventManager = mapEventManager;
    }

    public void run(CommandSender sender, String[] args) {
        if (!sender.hasPermission("towerwars.config")) {
            sender.sendMessage(Lang.c(sender, "common.no_permission"));
            return;
        }
        if (args.length < 1 || args.length > 2) {
            sender.sendMessage(Lang.c(sender, "events.usage"));
            return;
        }
        String arena = args[0];
        String type = args.length == 2 ? args[1].toLowerCase(Locale.ROOT) : "fall";
        if (!type.equals("fall")) {
            sender.sendMessage(Lang.c(sender, "events.unknown_type", type));
            return;
        }
        if (!gameManager.arenaExists(arena)) {
            sender.sendMessage(Lang.c(sender, "events.no_game", arena));
            return;
        }
        String error = mapEventManager.trigger(arena);
        if (error == null) {
            sender.sendMessage(Lang.c(sender, "events.triggered", type, arena));
        } else if (error.equals("pending")) {
            sender.sendMessage(Lang.c(sender, "events.pending", arena));
        } else if (error.equals("no_game")) {
            sender.sendMessage(Lang.c(sender, "events.no_game", arena));
        } else {
            sender.sendMessage(Lang.c(sender, "events.no_target"));
        }
    }

    public List<String> tabComplete(CommandSender sender, String[] args) {
        if (!sender.hasPermission("towerwars.config")) return List.of();
        if (args.length == 1) {
            String prefix = args[0].toLowerCase(Locale.ROOT);
            return gameManager.getAllArenas().stream()
                    .filter(name -> name.toLowerCase(Locale.ROOT).startsWith(prefix)).toList();
        }
        if (args.length == 2) {
            List<String> types = new ArrayList<>();
            if ("fall".startsWith(args[1].toLowerCase(Locale.ROOT))) types.add("fall");
            return types;
        }
        return List.of();
    }
}
