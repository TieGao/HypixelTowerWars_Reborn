package io.github.pako25.towerWars.GameManagment;

import io.github.pako25.towerWars.config.CustomConfig;
import io.github.pako25.towerWars.Player.Commands.JoinGame;
import io.github.pako25.towerWars.lang.Lang;
import io.github.pako25.towerWars.Player.TWPlayer;
import io.github.pako25.towerWars.application.match.MatchService;
import io.github.pako25.towerWars.domain.match.JoinOutcome;
import io.github.pako25.towerWars.domain.match.JoinResult;
import io.github.pako25.towerWars.domain.match.JoinSource;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.Sign;
import org.bukkit.block.sign.Side;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.SignChangeEvent;
import org.bukkit.event.player.PlayerInteractEvent;

import java.util.ArrayList;
import java.util.List;

public class SignManager implements Listener {

    private final List<Location> managedSigns = new ArrayList<>();
    private final GameManager gameManager;
    private final MatchService matchService;

    public SignManager(GameManager gameManager, MatchService matchService) {
        this.gameManager = gameManager;
        this.matchService = matchService;
    }

    /**
     * Loads managed signs from disk and refreshes their status lines.
     *
     * <p>Called explicitly from the plugin bootstrap after arena worlds are
     * loaded. A bad entry or missing world is logged and skipped; it must
     * never stop the server.</p>
     */
    public void start() {
        FileConfiguration cfg = CustomConfig.getFileConfiguration("managedSigns");
        managedSigns.clear();
        boolean parsed = true;
        try {
            List<Location> signLocations = new ArrayList<>();
            List<?> locationsRaw = cfg.getList("locations");
            if (locationsRaw == null) {
                updateSigns();
                return;
            }

            for (Object locationRaw : locationsRaw) {
                try {
                    if (!(locationRaw instanceof List<?> locationData) || locationData.size() != 4) {
                        CustomConfig.getPlugin().getLogger().warning(
                                "Skipping invalid managedSigns.yml entry: " + locationRaw);
                        continue;
                    }
                    String worldName = String.valueOf(locationData.get(0));
                    World world = CustomConfig.getPlugin().getServer().getWorld(worldName);
                    if (world == null) {
                        CustomConfig.getPlugin().getLogger().warning(
                                "Skipping managed sign in unloaded world '" + worldName + "'");
                        continue;
                    }
                    signLocations.add(new Location(world, toInt(locationData.get(1)),
                            toInt(locationData.get(2)), toInt(locationData.get(3))));
                } catch (RuntimeException ex) {
                    CustomConfig.getPlugin().getLogger().warning(
                            "Skipping bad managedSigns.yml entry " + locationRaw + ": " + ex.getMessage());
                }
            }
            for (Location location : signLocations) {
                try {
                    if (location.getBlock().getState() instanceof Sign) {
                        managedSigns.add(location);
                    } else {
                        CustomConfig.getPlugin().getLogger().warning("A sign seems to have been removed at: " + location);
                    }
                } catch (RuntimeException ex) {
                    CustomConfig.getPlugin().getLogger().warning("Could not read managed sign at " + location + ": " + ex);
                }
            }
        } catch (RuntimeException e) {
            parsed = false;
            CustomConfig.getPlugin().getLogger().severe(
                    "Could not parse managedSigns.yml; sign features are disabled until it is fixed: " + e);
        }
        updateSigns();
        // Never rewrite a file that failed to parse: an empty in-memory list
        // would permanently erase every managed-sign entry on disk.
        if (parsed) saveManagedSigns();
    }

    private static int toInt(Object value) {
        return value instanceof Number number ? number.intValue() : Integer.parseInt(String.valueOf(value));
    }

    public void saveManagedSigns() {
        List<List<Object>> saveList = new ArrayList<>();
        for (Location location : managedSigns) {
            if (location.getWorld() == null) continue;
            saveList.add(List.of(location.getWorld().getName(), location.getBlockX(), location.getBlockY(), location.getBlockZ()));
        }
        CustomConfig config = CustomConfig.getCustomConfig("managedSigns");
        config.getCustomFile().set("locations", saveList);
        config.save();
    }

    public void updateSigns() {
        ArrayList<Location> markedForRemoval = new ArrayList<>();
        for (Location location : managedSigns) {
            boolean success = updateSign(location);
            if (!success) markedForRemoval.add(location);
        }
        if (!markedForRemoval.isEmpty()) {
            managedSigns.removeAll(markedForRemoval);
            for (Location location : markedForRemoval) {
                if (location.getBlock().getType() != Material.AIR) location.getBlock().setType(Material.AIR);
            }
            saveManagedSigns();
        }
    }

    private boolean updateSign(Location location) {
        if (!(location.getBlock().getState() instanceof Sign sign)) return false;
        if (!sign.isPlaced()) return false;
        String arenaName = PlainTextComponentSerializer.plainText().serialize(sign.getSide(Side.FRONT).line(2));
        if (!gameManager.arenaExists(arenaName)) return false;

        if (!gameManager.isArenaEnabled(arenaName)) {
            sign.getSide(Side.FRONT).line(3, Lang.c(Lang.defaultLocale(), "misc.sign.status_disabled"));
            sign.update(true);
            return true;
        }

        if (!gameManager.isArenaFree(arenaName)) {
            sign.getSide(Side.FRONT).line(3, Lang.c(Lang.defaultLocale(), "misc.sign.status_full"));
            sign.update(true);
            return true;
        }

        List<?> spawnsRaw = CustomConfig.getFileConfiguration(arenaName).getList("trackSpawns");
        if (spawnsRaw == null) return false;
        // Shows the waiting queue's capacity (12 for a team queue) or the solo
        // lane count when nobody is queued yet.
        int maxPlayers = gameManager.getMaxPlayersForArena(arenaName);
        int queuedPeople = gameManager.getPeopleQueuedForArena(arenaName);
        sign.getSide(Side.FRONT).line(3, Component.text(queuedPeople + " / " + maxPlayers));
        sign.update(true);
        return true;
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onSignChange(SignChangeEvent e) {
        if (managedSigns.contains(e.getBlock().getLocation())) {
            e.setCancelled(true);
            e.getPlayer().sendMessage(Lang.c(e.getPlayer(), "misc.sign.protected"));
            return;
        }

        if (e.line(0) == null || e.line(1) == null) return;
        if (!PlainTextComponentSerializer.plainText().serialize(e.line(0)).equalsIgnoreCase("[TOWERWARS]")) return;

        if (!e.getPlayer().hasPermission("towerwars.placesign")) return;

        String arenaName = PlainTextComponentSerializer.plainText().serialize(e.line(1));
        if (!gameManager.arenaExists(arenaName)) {
            e.getPlayer().sendMessage(Lang.c(e.getPlayer(), "misc.sign.arena_missing", arenaName));
            return;
        }

        e.line(0, Component.text("[TOWERWARS]", NamedTextColor.BLACK));
        e.line(1, Component.empty());
        e.line(2, Component.text(arenaName, NamedTextColor.WHITE));
        managedSigns.add(e.getBlock().getLocation());
        saveManagedSigns();
        Bukkit.getScheduler().runTaskLater(CustomConfig.getPlugin(), () -> updateSign(e.getBlock().getLocation()), 1L);
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onPlayerInteract(PlayerInteractEvent e) {
        if (e.getClickedBlock() == null) return;
        Block clickedBlock = e.getClickedBlock();
        if (!managedSigns.contains(clickedBlock.getLocation())) return;
        if (e.getAction().isLeftClick()) {
            if (e.getPlayer().hasPermission("towerwars.placesign")) {
                managedSigns.remove(clickedBlock.getLocation());
                saveManagedSigns();
            } else {
                e.setCancelled(true);
            }
            return;
        }
        if (!e.getAction().isRightClick()) return;
        if (!(clickedBlock.getState() instanceof Sign sign)) {
            managedSigns.remove(clickedBlock.getLocation());
            return;
        }

        e.setCancelled(true);

        if (!e.getPlayer().hasPermission("towerwars.usesign")) {
            e.getPlayer().sendMessage(Lang.c(e.getPlayer(), "misc.sign.no_permission"));
            return;
        }

        TWPlayer twPlayer = TWPlayer.getTWPlayer(e.getPlayer().getUniqueId());
        if (twPlayer == null) return;
        String arenaName = PlainTextComponentSerializer.plainText().serialize(sign.getSide(Side.FRONT).line(2));
        // Signs share MatchService's idle/permission/arena gate; revoking
        // towerwars.play blocks sign joins just like command and party joins.
        JoinOutcome outcome = matchService.join(twPlayer, JoinSource.SIGN, arenaName, null);
        if (!outcome.isSuccess()) {
            if (outcome.result() == JoinResult.NO_PERMISSION) {
                e.getPlayer().sendMessage(Lang.c(e.getPlayer(), "misc.sign.no_permission"));
            } else if (outcome.result() == JoinResult.ARENA_OCCUPIED) {
                e.getPlayer().sendMessage(Lang.c(e.getPlayer(), "misc.sign.arena_full"));
            } else {
                JoinGame.sendFailure(twPlayer, outcome.result(), arenaName, matchService);
            }
        }
    }
}
