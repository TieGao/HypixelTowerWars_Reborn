package io.github.pako25.towerWars.Player.Commands;

import io.github.pako25.towerWars.config.CustomConfig;

import io.github.pako25.towerWars.GameManagment.GameManager;
import io.github.pako25.towerWars.GameManagment.Game;
import io.github.pako25.towerWars.GameManagment.MapEventManager;
import io.github.pako25.towerWars.Skill.SkillManager;
import io.github.pako25.towerWars.application.match.MatchPermissions;
import io.github.pako25.towerWars.application.match.MatchService;
import io.github.pako25.towerWars.application.party.PartyManager;
import io.github.pako25.towerWars.Player.TWPlayer;
import io.github.pako25.towerWars.lang.Lang;
import io.github.pako25.towerWars.util.ItemIdentity;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class MainCommand implements TabExecutor {

    private final GameManager gameManager;
    private final SkillManager skillManager;
    private final PartyManager partyManager;
    private final MapEventManager mapEventManager;
    private final MatchService matchService;
    private final JoinGame joinGameHandler;
    private final LeaveGame leaveGameHandler;
    private final ArenaCommand arenaCommandHandler;
    private final SkillCommand skillCommandHandler;
    private final MapEventCommand mapEventCommandHandler;
    private final PartyCommand partyCommandHandler;

    public MainCommand(GameManager gameManager, SkillManager skillManager,
                       PartyManager partyManager, MapEventManager mapEventManager,
                       MatchService matchService) {
        this.gameManager = gameManager;
        this.skillManager = skillManager;
        this.partyManager = partyManager;
        this.mapEventManager = mapEventManager;
        this.matchService = matchService;
        this.joinGameHandler = new JoinGame(gameManager, matchService);
        this.leaveGameHandler = new LeaveGame(matchService);
        this.arenaCommandHandler = new ArenaCommand(gameManager);
        this.skillCommandHandler = new SkillCommand(skillManager);
        this.mapEventCommandHandler = new MapEventCommand(gameManager, mapEventManager);
        this.partyCommandHandler = new PartyCommand(partyManager, gameManager, matchService);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {

        // /towerwars config works for players and the console alike.
        if (args.length >= 1 && args[0].equalsIgnoreCase("config")) {
            ConfigCommand.run(sender, Arrays.copyOfRange(args, 1, args.length));
            return true;
        }

        // Console-only diagnostic: the rest of this command needs a Player, so
        // without this branch there is no way to inspect an arena's bounds on a
        // live server without two clients joining. Read-only, no state change.
        if (!(sender instanceof Player)) {
            if (args.length == 2 && args[0].equalsIgnoreCase("boundscheck")) {
                BoundsCheckCommand.run(sender, args[1]);
                return true;
            }
            if (args.length >= 2 && args[0].equalsIgnoreCase("mapevent")) {
                mapEventCommandHandler.run(sender, Arrays.copyOfRange(args, 1, args.length));
                return true;
            }
            sender.sendMessage(Lang.c(sender, "command.console_only"));
            return true;
        }

        Player player = (Player) sender;

        if (args.length == 0) {
            player.sendMessage(Lang.c(player, "command.usage"));
            return true;
        }

        String subcommand = args[0].toLowerCase();
        TWPlayer twPlayer = TWPlayer.getTWPlayer(player.getUniqueId());
        if (twPlayer == null) {
            player.sendMessage(Lang.c(player, "common.error"));
            return true;
        }

        switch (subcommand) {
            case "join":
                joinGameHandler.onCommand(twPlayer, Arrays.copyOfRange(args, 1, args.length));
                break;

            case "leave":
                leaveGameHandler.onCommand(twPlayer, Arrays.copyOfRange(args, 1, args.length));
                break;

            case "arena":
                arenaCommandHandler.onCommand(twPlayer, Arrays.copyOfRange(args, 1, args.length));
                break;

            case "skill":
            case "skills":
                skillCommandHandler.run(twPlayer, Arrays.copyOfRange(args, 1, args.length));
                break;

            case "party":
                partyCommandHandler.run(twPlayer, Arrays.copyOfRange(args, 1, args.length));
                break;

            case "mapevent":
                mapEventCommandHandler.run(player, Arrays.copyOfRange(args, 1, args.length));
                break;

            case "forcestart":
                if (!MatchPermissions.canForceStart(twPlayer.getPlayer()::hasPermission)) {
                    twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "common.no_permission"));
                    return true;
                }
                if (twPlayer.isInEditor()) {
                    twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "command.in_editor"));
                    return true;
                }
                if (twPlayer.isInGame() || twPlayer.isSpectating()) {
                    twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "command.game_ongoing"));
                    return true;
                }
                if (args.length != 1) {
                    twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "command.forcestart.usage"));
                    return true;
                }
                matchService.forceStart(twPlayer, twPlayer.getPlayer()::hasPermission);
                break;

            case "endgame":
                // Admin self-rescue: force-release a stuck arena without
                // recording a win/loss for anyone.
                if (!twPlayer.getPlayer().hasPermission("towerwars.config")) {
                    twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "common.no_permission"));
                    return true;
                }
                if (args.length != 2) {
                    twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "command.endgame.usage"));
                    return true;
                }
                Game stuck = gameManager.getGame(args[1]);
                if (stuck == null) {
                    twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "command.endgame.not_found", args[1]));
                    return true;
                }
                stuck.endByAdmin();
                twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "command.endgame.done", args[1]));
                break;

            case "debug":
                if (!twPlayer.getPlayer().hasPermission("towerwars.debug")) {
                    twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "common.no_permission"));
                    return true;
                }
                if (args.length != 1) {
                    twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "command.debug.usage"));
                    return true;
                }
                ItemStack debugItem = new ItemStack(Material.STICK, 1);
                ItemMeta debugItemMeta = debugItem.getItemMeta();
                debugItemMeta.displayName(Lang.c(player, "command.debug.item_name"));
                debugItem.setItemMeta(debugItemMeta);
                ItemIdentity.mark(debugItem, CustomConfig.getPlugin(), ItemIdentity.DEBUG_STICK);
                player.getInventory().addItem(debugItem);
                break;

            case "increaseincome":
                if (!twPlayer.getPlayer().hasPermission("towerwars.debug")) {
                    twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "common.no_permission"));
                    return true;
                }
                if (args.length != 2) {
                    twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "command.increaseincome.usage"));
                    return true;
                }
                if (!twPlayer.isInGame()) {
                    twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "command.not_in_game"));
                    return true;
                }
                String incomeString = args[1];
                int income = Integer.parseInt(incomeString);
                twPlayer.increaseIncome(income);
                break;

            case "help":
                for (Component line : Lang.list(player, "command.help")) {
                    player.sendMessage(line);
                }
                break;

            default:
                player.sendMessage(Lang.c(player, "command.unknown_subcommand", subcommand));
                break;
        }

        return true;
    }

    @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String @NotNull [] args) {
        if (args.length >= 1 && args[0].equalsIgnoreCase("config")) {
            return ConfigCommand.tabComplete(sender, Arrays.copyOfRange(args, 1, args.length));
        }
        if (!(sender instanceof Player player)) return List.of();
        TWPlayer twPlayer = TWPlayer.getTWPlayer(player.getUniqueId());
        if (twPlayer == null) return List.of();

        return switch (args.length > 0 ? args[0] : "") {
            case "join" -> joinGameHandler.onTabComplete(twPlayer, Arrays.copyOfRange(args, 1, args.length));
            case "arena" -> arenaCommandHandler.onTabComplete(twPlayer, Arrays.copyOfRange(args, 1, args.length));
            case "skill", "skills" -> skillCommandHandler.tabComplete(twPlayer, Arrays.copyOfRange(args, 1, args.length));
            case "party" -> partyCommandHandler.tabComplete(twPlayer, Arrays.copyOfRange(args, 1, args.length));
            case "mapevent" -> mapEventCommandHandler.tabComplete(player, Arrays.copyOfRange(args, 1, args.length));
            default -> {
                List<String> availableSubcommands = new ArrayList<>(List.of("help"));
                if (player.hasPermission("towerwars.play")) availableSubcommands.addAll(List.of("join", "leave"));
                if (player.hasPermission("towerwars.skill")) availableSubcommands.add("skill");
                if (player.hasPermission("towerwars.play")) availableSubcommands.add("party");
                if (player.hasPermission("towerwars.forcestart")) availableSubcommands.add("forcestart");
                if (player.hasPermission("towerwars.config")) availableSubcommands.add("endgame");
                if (player.hasPermission("towerwars.config")) availableSubcommands.add("config");
                if (player.hasPermission("towerwars.config")) availableSubcommands.add("mapevent");
                if (player.hasPermission("towerwars.debug"))
                    availableSubcommands.addAll(List.of("debug", "increaseincome"));
                if (player.hasPermission("towerwars.configure") || player.hasPermission("towerwars.list"))
                    availableSubcommands.add("arena");
                yield availableSubcommands.stream().filter(s -> s.toLowerCase().startsWith(args[0].toLowerCase())).toList();
            }
        };
    }
}
