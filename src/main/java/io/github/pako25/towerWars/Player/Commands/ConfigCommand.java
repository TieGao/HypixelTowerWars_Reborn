package io.github.pako25.towerWars.Player.Commands;

import io.github.pako25.towerWars.config.CustomConfig;
import io.github.pako25.towerWars.config.Settings;
import io.github.pako25.towerWars.infrastructure.config.ConfigLoadReport;
import io.github.pako25.towerWars.infrastructure.config.ConfigReloadReport;
import io.github.pako25.towerWars.Audio.GameSounds;
import io.github.pako25.towerWars.lang.Lang;
import io.github.pako25.towerWars.util.SettingGuards;
import org.bukkit.command.CommandSender;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * /towerwars config <list|get|set|reload> [key] [value]
 *
 * Works from both player chat and the server console. Only touches settings.yml
 * (comment-preserving), so it is safe to run while a game is in progress: most
 * values are read when the next game / summon / sale happens.
 */
public final class ConfigCommand {

    private static final int PAGE_SIZE = 10;

    private ConfigCommand() {
    }

    public static void run(CommandSender sender, String[] args) {
        if (!sender.hasPermission("towerwars.config")) {
            sender.sendMessage(Lang.c(sender, "common.no_permission"));
            return;
        }
        if (args.length == 0) {
            sender.sendMessage(Lang.c(sender, "config.usage"));
            return;
        }
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "list" -> list(sender, args);
            case "get" -> {
                if (args.length != 2) {
                    sender.sendMessage(Lang.c(sender, "config.usage"));
                    return;
                }
                String key = args[1];
                if (!Settings.keys().contains(key)) {
                    sender.sendMessage(Lang.c(sender, "config.unknown_key", key));
                    return;
                }
                sender.sendMessage(Lang.c(sender, "config.get_result", key, display(key)));
            }
            case "set" -> {
                if (args.length < 3) {
                    sender.sendMessage(Lang.c(sender, "config.usage"));
                    return;
                }
                String key = args[1];
                String value = String.join(" ", java.util.Arrays.copyOfRange(args, 2, args.length));
                if (!Settings.keys().contains(key)) {
                    sender.sendMessage(Lang.c(sender, "config.unknown_key", key));
                    return;
                }
                Object current = Settings.raw(key);
                String error = Settings.set(key, value);
                if (error == null) {
                    sender.sendMessage(Lang.c(sender, "config.set_done", key, Settings.raw(key)));
                } else if (error.equals("unknown-key")) {
                    sender.sendMessage(Lang.c(sender, "config.unknown_key", key));
                } else if (error.equals("bad-type")) {
                    sender.sendMessage(Lang.c(sender, "config.bad_type", key, typeName(current)));
                } else if (error.equals("out-of-range")) {
                    String range = SettingGuards.describe(key);
                    sender.sendMessage(Lang.c(sender, "config.bad_type", key,
                            range != null ? range : typeName(current)));
                } else if (error.equals("invariant-failed")) {
                    sender.sendMessage(Lang.c(sender, "config.invariant_failed", key, value));
                } else {
                    sender.sendMessage(Lang.c(sender, "config.save_failed", key));
                }
            }
            case "reload" -> {
                ConfigReloadReport report = CustomConfig.reloadGrouped();
                for (ConfigLoadReport failure : report.failures()) {
                    sender.sendMessage(Lang.c(sender, "config.reload_failed",
                            failure.fileName(), String.valueOf(failure.errorCode())));
                }
                GameSounds.reload();
                Lang.configure(Settings.getString("language.default"), Settings.getBoolean("language.auto_detect"));
                Lang.reload();
                sender.sendMessage(Lang.c(sender, "config.reloaded",
                        report.successCount(), report.failureCount()));
            }
            default -> sender.sendMessage(Lang.c(sender, "config.usage"));
        }
    }

    private static void list(CommandSender sender, String[] args) {
        List<String> keys = new ArrayList<>(Settings.keys());
        int pages = Math.max(1, (keys.size() + PAGE_SIZE - 1) / PAGE_SIZE);
        int page = 1;
        if (args.length >= 2) {
            try {
                page = Integer.parseInt(args[1]);
            } catch (NumberFormatException e) {
                sender.sendMessage(Lang.c(sender, "config.invalid_page"));
                return;
            }
        }
        if (page < 1 || page > pages) {
            sender.sendMessage(Lang.c(sender, "config.invalid_page"));
            return;
        }
        sender.sendMessage(Lang.c(sender, "config.list_header"));
        sender.sendMessage(Lang.c(sender, "config.keys_count", keys.size(), page, pages));
        int from = (page - 1) * PAGE_SIZE;
        int to = Math.min(keys.size(), from + PAGE_SIZE);
        for (int i = from; i < to; i++) {
            String key = keys.get(i);
            sender.sendMessage(Lang.c(sender, "config.list_entry", key, display(key)));
        }
    }

    private static String display(String key) {
        Object value = Settings.raw(key);
        return value == null ? "<unset>" : String.valueOf(value);
    }

    private static String typeName(Object value) {
        if (value instanceof Boolean) return "true|false";
        if (value instanceof Integer || value instanceof Long) return "integer";
        if (value instanceof Double || value instanceof Float) return "number";
        return "text";
    }

    public static List<String> tabComplete(CommandSender sender, String[] args) {
        if (!sender.hasPermission("towerwars.config")) return List.of();
        if (args.length == 0) {
            return List.of("list", "get", "set", "reload");
        }
        if (args.length == 1) {
            return List.of("list", "get", "set", "reload").stream()
                    .filter(s -> s.startsWith(args[0].toLowerCase(Locale.ROOT))).toList();
        }
        if ((args[0].equalsIgnoreCase("get") || args[0].equalsIgnoreCase("set")) && args.length == 2) {
            String prefix = args[1].toLowerCase(Locale.ROOT);
            Set<String> keys = Settings.keys();
            return keys.stream().filter(k -> k.toLowerCase(Locale.ROOT).startsWith(prefix)).toList();
        }
        return List.of();
    }
}
