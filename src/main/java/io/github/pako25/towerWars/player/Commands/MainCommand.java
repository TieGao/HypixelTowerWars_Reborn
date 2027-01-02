package io.github.pako25.towerWars.player.Commands;

import io.github.pako25.towerWars.game.Game;
import io.github.pako25.towerWars.game.GameManager;
import io.github.pako25.towerWars.game.MapEventCommand;
import io.github.pako25.towerWars.game.MapEventManager;
import io.github.pako25.towerWars.skill.SkillManager;
import io.github.pako25.towerWars.application.command.CommandPermissions;
import io.github.pako25.towerWars.application.command.SubcommandRegistry;
import io.github.pako25.towerWars.application.command.SubcommandSpec;
import io.github.pako25.towerWars.application.match.MatchService;
import io.github.pako25.towerWars.player.TWPlayer;
import io.github.pako25.towerWars.config.CustomConfig;
import io.github.pako25.towerWars.lang.Lang;
import io.github.pako25.towerWars.util.ItemIdentity;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Registry-driven {@code /towerwars} dispatcher.
 *
 * <p>Every subcommand's name, aliases, permission, console availability and
 * usage key are declared once in {@link SubcommandRegistry#defaults()}. The
 * help text uses the actual command {@code label}; permission and Tab
 * completion matrices derive from the same specs.</p>
 */
public class MainCommand implements TabExecutor {

    private final SubcommandRegistry registry = SubcommandRegistry.defaults();
    private final GameManager gameManager;
    private final MatchService matchService;
    private final JoinGame joinGameHandler;
    private final LeaveGame leaveGameHandler;
    private final ArenaCommand arenaCommandHandler;
    private final SkillCommand skillCommandHandler;
    private final MapEventCommand mapEventCommandHandler;

    public MainCommand(GameManager gameManager, SkillManager skillManager,
                       MapEventManager mapEventManager, MatchService matchService) {
        this.gameManager = gameManager;
        this.matchService = matchService;
        this.joinGameHandler = new JoinGame(gameManager, matchService);
        this.leaveGameHandler = new LeaveGame(matchService);
        this.arenaCommandHandler = new ArenaCommand(gameManager);
        this.skillCommandHandler = new SkillCommand(skillManager);
        this.mapEventCommandHandler = new MapEventCommand(gameManager, mapEventManager);
    }

    /** Read-only view of the metadata driving this command. */
    public SubcommandRegistry registry() {
        return registry;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            sender.sendMessage(Lang.c(sender, "command.usage", label));
            return true;
        }

        SubcommandSpec spec = registry.resolve(args[0]);
        if (spec == null) {
            sender.sendMessage(Lang.c(sender, "command.unknown_subcommand", args[0]));
            return true;
        }
        boolean console = !(sender instanceof Player);
        if (!registry.canExecute(spec, console, sender::hasPermission)) {
            sender.sendMessage(Lang.c(sender, console ? "command.console_only" : "common.no_permission"));
            return true;
        }

        String[] subArgs = Arrays.copyOfRange(args, 1, args.length);
        switch (spec.name()) {
            case "config" -> ConfigCommand.run(sender, subArgs);
            case "boundscheck" -> {
                if (sender instanceof Player) {
                    sender.sendMessage(Lang.c(sender, "command.console_only"));
                    return true;
                }
                if (subArgs.length != 1) {
                    sender.sendMessage(Lang.c(sender, "bounds.unknown_arena", ""));
                    return true;
                }
                BoundsCheckCommand.run(sender, subArgs[0]);
            }
            case "mapevent" -> {
                if (subArgs.length < 1) {
                    sender.sendMessage(Lang.c(sender, "command.usage", label));
                    return true;
                }
                mapEventCommandHandler.run(sender, subArgs);
            }
            case "help" -> {
                for (Component line : Lang.list(sender, "command.help", label)) {
                    sender.sendMessage(line);
                }
            }
            default -> {
                Player player = (Player) sender;
                TWPlayer twPlayer = TWPlayer.getOrCreate(player);
                if (twPlayer == null) {
                    player.sendMessage(Lang.c(player, "common.error"));
                    return true;
                }
                dispatchPlayer(spec.name(), label, player, twPlayer, subArgs);
            }
        }
        return true;
    }

    private void dispatchPlayer(String name, String label, Player player, TWPlayer twPlayer, String[] subArgs) {
        switch (name) {
            case "join" -> joinGameHandler.onCommand(twPlayer, subArgs);
            case "leave" -> leaveGameHandler.onCommand(twPlayer, subArgs);
            case "arena" -> arenaCommandHandler.onCommand(twPlayer, subArgs);
            case "skill" -> skillCommandHandler.run(twPlayer, subArgs);
            case "companion" -> CompanionCommand.run(twPlayer, subArgs);
            case "party" -> forwardPartyCommand(player, subArgs);
            case "forcejoin" -> handleForceJoin(player, subArgs);
            case "forcestart" -> {
                if (twPlayer.isInEditor()) {
                    player.sendMessage(Lang.c(player, "command.in_editor"));
                    return;
                }
                if (twPlayer.isInGame() || twPlayer.isSpectating()) {
                    player.sendMessage(Lang.c(player, "command.game_ongoing"));
                    return;
                }
                if (subArgs.length != 0) {
                    player.sendMessage(Lang.c(player, "command.forcestart.usage"));
                    return;
                }
                matchService.forceStart(twPlayer, player::hasPermission);
            }
            case "endgame" -> {
                if (subArgs.length != 1) {
                    player.sendMessage(Lang.c(player, "command.endgame.usage"));
                    return;
                }
                Game stuck = gameManager.getGame(subArgs[0]);
                if (stuck == null) {
                    player.sendMessage(Lang.c(player, "command.endgame.not_found", subArgs[0]));
                    return;
                }
                stuck.endByAdmin();
                player.sendMessage(Lang.c(player, "command.endgame.done", subArgs[0]));
            }
            case "debug" -> {
                if (subArgs.length != 0) {
                    player.sendMessage(Lang.c(player, "command.debug.usage"));
                    return;
                }
                ItemStack debugItem = new ItemStack(Material.STICK, 1);
                ItemMeta debugItemMeta = debugItem.getItemMeta();
                debugItemMeta.displayName(Lang.c(player, "command.debug.item_name"));
                debugItem.setItemMeta(debugItemMeta);
                ItemIdentity.mark(debugItem, CustomConfig.getPlugin(), ItemIdentity.DEBUG_STICK);
                player.getInventory().addItem(debugItem);
            }
            case "increaseincome" -> {
                if (subArgs.length != 1) {
                    player.sendMessage(Lang.c(player, "command.increaseincome.usage"));
                    return;
                }
                int income;
                try {
                    income = Integer.parseInt(subArgs[0]);
                } catch (NumberFormatException ex) {
                    player.sendMessage(Lang.c(player, "command.increaseincome.usage"));
                    return;
                }
                if (!twPlayer.isInGame()) {
                    player.sendMessage(Lang.c(player, "command.not_in_game"));
                    return;
                }
                twPlayer.increaseIncome(income);
            }
            default -> player.sendMessage(Lang.c(player, "command.usage", label));
        }
    }

    @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command,
                                                @NotNull String label, @NotNull String @NotNull [] args) {
        if (args.length == 0) {
            return registry.visibleTo(sender::hasPermission, !(sender instanceof Player));
        }
        String prefix = args[0].toLowerCase(Locale.ROOT);
        SubcommandSpec spec = registry.resolve(prefix);
        if (spec == null || args.length == 1) {
            return registry.tabComplete(prefix, sender::hasPermission, !(sender instanceof Player));
        }
        boolean console = !(sender instanceof Player);
        if (!registry.canExecute(spec, console, sender::hasPermission)) return List.of();
        String[] subArgs = Arrays.copyOfRange(args, 1, args.length);
        return switch (spec.name()) {
            case "config" -> ConfigCommand.tabComplete(sender, subArgs);
            case "arena", "join", "skill", "mapevent" -> {
                if (console) yield List.of();
                TWPlayer twPlayer = TWPlayer.getTWPlayer(((Player) sender).getUniqueId());
                if (twPlayer == null) yield List.of();
                yield switch (spec.name()) {
                    case "arena" -> arenaCommandHandler.onTabComplete(twPlayer, subArgs);
                    case "join" -> joinGameHandler.onTabComplete(twPlayer, subArgs);
                    case "skill" -> skillCommandHandler.tabComplete(twPlayer, subArgs);
                    default -> mapEventCommandHandler.tabComplete(sender, subArgs);
                };
            }
            case "companion" -> List.of("list");
            case "forcejoin" -> forceJoinTabComplete(sender, subArgs);
            case "party" -> partyTabComplete(subArgs);
            default -> List.of();
        };
    }

    /**
     * ZombiesAA-style forcejoin: joins the sender (or the named player) into
     * the live preparation room or a running match. Targeting another player
     * requires {@code towerwars.forcejoin}; using it on yourself is free.
     */
    private void handleForceJoin(Player sender, String[] subArgs) {
        if (subArgs.length > 1) {
            sender.sendMessage(Lang.c(sender, "command.forcejoin.usage"));
            return;
        }
        Player target;
        if (subArgs.length == 1) {
            target = Bukkit.getPlayerExact(subArgs[0]);
            if (target == null || !target.isOnline()) {
                sender.sendMessage(Lang.c(sender, "command.forcejoin.not_online", subArgs[0]));
                return;
            }
            if (!target.getUniqueId().equals(sender.getUniqueId())
                    && !sender.hasPermission(CommandPermissions.FORCE_JOIN)) {
                sender.sendMessage(Lang.c(sender, "command.forcejoin.only_self"));
                return;
            }
        } else {
            target = sender;
        }
        TWPlayer targetTw = TWPlayer.getOrCreate(target);
        if (targetTw == null) {
            sender.sendMessage(Lang.c(sender, "common.error"));
            return;
        }
        MatchService.ForceJoinOutcome outcome = matchService.forceJoin(targetTw);
        switch (outcome) {
            case SUCCESS -> {
                if (target != sender) {
                    sender.sendMessage(Lang.c(sender, "command.forcejoin.success_sender",
                            target.displayName()));
                }
            }
            case TARGET_NOT_IDLE -> sender.sendMessage(Lang.c(sender,
                    "command.forcejoin.target_busy", target.getName()));
            case NO_ACTIVE_SESSION -> sender.sendMessage(Lang.c(sender,
                    "command.forcejoin.no_session"));
            case PREP_ROOM_FULL -> sender.sendMessage(Lang.c(sender,
                    "command.forcejoin.prep_full"));
            case MATCH_FULL -> sender.sendMessage(Lang.c(sender,
                    "command.forcejoin.match_full"));
            case LEASE_DENIED -> sender.sendMessage(Lang.c(sender,
                    "command.forcejoin.lease_denied"));
            default -> sender.sendMessage(Lang.c(sender, "command.forcejoin.failed"));
        }
    }

    /** Suggests online player names for /towerwars forcejoin (admin perm only). */
    private List<String> forceJoinTabComplete(CommandSender sender, String[] subArgs) {
        if (subArgs.length != 1 || !sender.hasPermission(CommandPermissions.FORCE_JOIN)) {
            return List.of();
        }
        String prefix = subArgs[0].toLowerCase(Locale.ROOT);
        return Bukkit.getOnlinePlayers().stream()
                .map(Player::getName)
                .filter(name -> name.toLowerCase(Locale.ROOT).startsWith(prefix))
                .toList();
    }

    /**
     * Forwards the legacy {@code /towerwars party ...} path to ArcadeCore's
     * shared {@code /party ...}. TowerWars keeps no second party state.
     */
    private void forwardPartyCommand(Player player, String[] subArgs) {
        String suffix = subArgs.length == 0 ? "" : " " + String.join(" ", subArgs);
        if (!player.performCommand("party" + suffix)) {
            player.sendMessage(Lang.c(player, "common.error"));
        }
    }

    /** Suggests ArcadeCore's shared party subcommands (first argument only). */
    private List<String> partyTabComplete(String[] subArgs) {
        if (subArgs.length > 1) return List.of();
        String prefix = subArgs.length == 0 ? "" : subArgs[0].toLowerCase(Locale.ROOT);
        return List.of("invite", "accept", "leave", "kick", "list", "disband", "join", "help").stream()
                .filter(name -> name.startsWith(prefix))
                .toList();
    }
}
