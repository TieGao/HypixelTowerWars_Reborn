package io.github.pako25.towerWars.GameManagment;

import io.github.pako25.towerWars.lang.Lang;
import org.bukkit.command.CommandSender;

import java.util.List;
import java.util.Locale;

/**
 * {@code /towerwars mapevent <arena> [type]} — manually triggers a registered
 * map event in the running game of that arena. Works from the console too and
 * regardless of {@code map_events.enabled} (useful for testing).
 *
 * <p>Valid types and Tab completions come dynamically from
 * {@link MapEventManager#registry()}; no event id is hardcoded here.</p>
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
        String requested = args.length == 2 ? args[1] : null;
        String type = requested == null ? mapEventManager.defaultTypeId() : requested.toLowerCase(Locale.ROOT);
        if (type == null || !mapEventManager.registry().contains(type)) {
            sender.sendMessage(Lang.c(sender, "events.unknown_type", requested == null ? "" : requested));
            return;
        }
        if (!gameManager.arenaExists(arena)) {
            sender.sendMessage(Lang.c(sender, "events.no_game", arena));
            return;
        }
        String error = mapEventManager.trigger(arena, type);
        if (error == null) {
            sender.sendMessage(Lang.c(sender, "events.triggered", type, arena));
        } else {
            switch (error) {
                case "unknown_type" -> sender.sendMessage(Lang.c(sender, "events.unknown_type", type));
                case "pending" -> sender.sendMessage(Lang.c(sender, "events.pending", arena));
                case "no_game" -> sender.sendMessage(Lang.c(sender, "events.no_game", arena));
                default -> sender.sendMessage(Lang.c(sender, "events.no_target"));
            }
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
            String prefix = args[1].toLowerCase(Locale.ROOT);
            return mapEventManager.registry().ids().stream()
                    .filter(id -> id.toLowerCase(Locale.ROOT).startsWith(prefix)).toList();
        }
        return List.of();
    }
}
