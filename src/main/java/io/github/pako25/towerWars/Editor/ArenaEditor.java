package io.github.pako25.towerWars.Editor;

import io.github.pako25.towerWars.CustomConfig;
import io.github.pako25.towerWars.GameManagment.GameManager;
import io.github.pako25.towerWars.Main;
import io.github.pako25.towerWars.Player.TWPlayer;
import io.github.pako25.towerWars.lang.Lang;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.JoinConfiguration;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BookMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.Vector;

import java.util.*;

public class ArenaEditor {
    private static final List<ArenaEditor> EditorList = new ArrayList<>();
    private final CustomConfig config;
    private final List<NamedTextColor> availableColors;
    private final Vector[] trackBounds = new Vector[4];
    private final ArrayList<ArrayList<Vector>> paths = new ArrayList<ArrayList<Vector>>();
    private final List<Location> trackSpawns = new ArrayList<>();
    private final String arenaName;
    private final TWPlayer twPlayer;
    private final JavaPlugin plugin;
    private String worldName;
    private boolean enabled;
    private static final Map<String, ItemStack> instructionsBooks = new HashMap<>();
    private static final List<String> INSTRUCTIONS_PAGE_KEYS = List.of(
            "editor.book.page1", "editor.book.page2", "editor.book.page3", "editor.book.page4",
            "editor.book.page5", "editor.book.page6", "editor.book.page7");
    private int selectedPathIndex = 0;
    private Location lobbySpawn;
    private Material towerPlaceMaterial;

    public static void newInstance(String arenaName, TWPlayer twPlayer) {
        for (ArenaEditor arenaEditor : EditorList) {
            if (arenaEditor.getArenaName().equals(arenaName)) {
                twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "editor.arena.already_editing"));
                return;
            }
        }
        EditorList.add(new ArenaEditor(arenaName, twPlayer));
    }

    public static void closeInstanceByPlayer(TWPlayer twPlayer, boolean save) {
        Iterator<ArenaEditor> iterator = EditorList.iterator();
        while (iterator.hasNext()) {
            ArenaEditor arenaEditor = iterator.next();
            if (arenaEditor.isPlayerEditor(twPlayer.getPlayer().getUniqueId())) {
                if (save) {
                    arenaEditor.saveConfig();
                    twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "editor.arena.saved"));
                } else {
                    twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "editor.arena.discarded"));
                }
                iterator.remove();
            }
        }

        twPlayer.setInEditor(false);
        twPlayer.setActiveArenaEditor(null);
        twPlayer.getPlayer().getInventory().clear();
        twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "editor.arena.quit"));
    }

    public static void closeAllEditors() {
        for (ArenaEditor arenaEditor : EditorList) {
            arenaEditor.saveConfig();
        }
        EditorList.clear();
    }

    private ArenaEditor(String arenaName, TWPlayer twPlayer) {
        this.arenaName = arenaName;
        this.twPlayer = twPlayer;
        this.plugin = JavaPlugin.getPlugin(Main.class);
        this.availableColors = GameManager.getInstance().getAllColors();

        List<String> allArenas = GameManager.getInstance().getAllArenas();
        if (allArenas.contains(arenaName)) {
            twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "editor.arena.existing"));
            config = CustomConfig.getCustomConfig(arenaName);
            config.reload();
            loadExistingArena();
        } else {
            twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "editor.arena.creating", arenaName));
            CustomConfig.setup(arenaName);
            config = CustomConfig.getCustomConfig(arenaName);
            GameManager.getInstance().addArenaToAllArenas(arenaName);
        }

        enterEditingMode();
        showEditorOptions();
    }

    public void showEditorOptions() {
        twPlayer.openArenaEditorInventory(this);
    }

    private void enterEditingMode() {
        twPlayer.setInEditor(true);
        twPlayer.setActiveArenaEditor(this);
        if (!trackSpawns.isEmpty()) {
            twPlayer.getPlayer().teleport(trackSpawns.getFirst().clone().add(0, 1, 0));
        }
        twPlayer.getPlayer().setGameMode(GameMode.CREATIVE);
        giveDefaultInventory();
    }

    private void loadExistingArena() {
        //ENABLED
        enabled = false; //config.getCustomFile().getBoolean("enabled");

        //ARENA LOBBY SPAWN
        List<?> locationRaw = config.getCustomFile().getList("lobbyLocation");
        if (locationRaw == null || locationRaw.size() != 3) {
            lobbySpawn = null;
        } else {
            lobbySpawn = new Location(twPlayer.getPlayer().getWorld(), (int) locationRaw.get(0), (int) locationRaw.get(1), (int) locationRaw.get(2));
        }

        //WORLD NAME
        worldName = config.getCustomFile().getString("worldName");

        //SPAWNS
        List<?> spawnsRaw = config.getCustomFile().getList("trackSpawns");
        if (spawnsRaw != null) {
            for (Object spawnObj : spawnsRaw) {
                if (!(spawnObj instanceof List<?> coords) || coords.size() != 3) {
                    plugin.getLogger().warning("Invalid trackSpawn entry, removing: " + spawnObj);
                    continue;
                }
                World world = twPlayer.getPlayer().getWorld();
                trackSpawns.add(new Location(world, (int) coords.get(0), (int) coords.get(1), (int) coords.get(2)));
            }

            if (trackSpawns.size() > availableColors.size()) {
                plugin.getLogger().warning("You can't have more than " + availableColors.size() + " track spawns! Some will be removed!");
                return;
            }
        }

        //BOUNDS
        List<?> boundsRaw = config.getCustomFile().getList("trackBounds");
        if (boundsRaw != null) {
            for (int i = 0; i < boundsRaw.size(); i++) {
                if (!(boundsRaw.get(i) instanceof List<?> coords) || coords.size() != 3) {
                    plugin.getLogger().warning("Invalid trackBounds entry, removing: " + boundsRaw.get(i));
                    continue;
                }
                trackBounds[i] = (new Vector((int) coords.get(0), (int) coords.get(1), (int) coords.get(2)));
            }
        }

        //PATHS
        List<?> rawPaths = config.getCustomFile().getList("paths");
        if (rawPaths != null) {
            for (Object rawPathObj : rawPaths) {
                if (!(rawPathObj instanceof List<?> rawPathList)) {
                    plugin.getLogger().warning("Invalid path entry, skipping: " + rawPathObj);
                    continue;
                }

                ArrayList<Vector> path = new ArrayList<>();
                for (Object coordObj : rawPathList) {
                    if (!(coordObj instanceof List<?> coordList) || coordList.size() != 3) {
                        plugin.getLogger().warning("Invalid coordinate, skipping: " + coordObj);
                        continue;
                    }

                    path.add(new Vector((int) coordList.get(0), (int) coordList.get(1), (int) coordList.get(2)));
                }

                if (!path.isEmpty()) {
                    paths.add(path);
                }
            }
        }

        //TOWER PLACE MATERIAL
        String towerPlaceMaterialRaw = config.getCustomFile().getString("towerPlaceMaterial");
        if (towerPlaceMaterialRaw != null) {
            towerPlaceMaterial = Material.matchMaterial(towerPlaceMaterialRaw, false);
        }
    }

    private void saveConfig() {
        FileConfiguration cfg = config.getCustomFile();
        cfg.set("worldName", worldName);

        List<List<Integer>> trackSpawnsFormattedList = new ArrayList<>();
        for (Location trackSpawn : trackSpawns) {
            trackSpawnsFormattedList.add(List.of(trackSpawn.getBlockX(), trackSpawn.getBlockY(), trackSpawn.getBlockZ()));
        }
        cfg.set("trackSpawns", trackSpawnsFormattedList);

        List<List<Integer>> trackBoundsFormattedList = new ArrayList<>();
        for (Vector trackBound : trackBounds) {
            if (trackBound == null) continue;
            trackBoundsFormattedList.add(List.of(trackBound.getBlockX(), trackBound.getBlockY(), trackBound.getBlockZ()));
        }
        cfg.set("trackBounds", trackBoundsFormattedList);

        // The editor only ever edits the single shared rectangle. When an arena was
        // authored with per-lane bounds (generated offline, e.g. by
        // tools/build_real_arena.py for mirrored maps), saving from the editor must
        // not silently drop that section -- Track prefers trackBoundsPerLane, so
        // removing it would quietly move every lane's tower area.
        if (cfg.getList("trackBoundsPerLane") != null) {
            plugin.getLogger().info("Keeping existing trackBoundsPerLane in " + config.getCustomFile().getName()
                    + "; the editor only edits the shared trackBounds.");
        }

        List<List<List<Integer>>> pathsFormattedList = new ArrayList<>();
        for (ArrayList<Vector> path : paths) {
            List<List<Integer>> pathFormattedList = new ArrayList<>();
            for (Vector waypoint : path) {
                pathFormattedList.add(List.of(waypoint.getBlockX(), waypoint.getBlockY(), waypoint.getBlockZ()));
            }
            pathsFormattedList.add(pathFormattedList);
        }
        cfg.set("paths", pathsFormattedList);

        // Same rule as trackBoundsPerLane above: per-lane paths are generated
        // offline for mirrored/rotated maps and Track prefers them over the
        // shared list. The editor only edits the shared paths, so it must leave
        // pathsPerLane in place and say so instead of appearing to "not save".
        if (cfg.getList("pathsPerLane") != null) {
            plugin.getLogger().info("Keeping existing pathsPerLane in " + config.getCustomFile().getName()
                    + "; the editor only edits shared paths, pathsPerLane stays unchanged.");
        }

        if (lobbySpawn == null) {
            cfg.set("lobbyLocation", null);
        } else {
            List<Integer> lobbySpawnList = new ArrayList<>(List.of(lobbySpawn.getBlockX(), lobbySpawn.getBlockY(), lobbySpawn.getBlockZ()));
            cfg.set("lobbyLocation", lobbySpawnList);
        }

        cfg.set("towerPlaceMaterial", towerPlaceMaterial.name());

        cfg.set("enabled", enabled);

        config.save();
    }

    public void giveDefaultInventory() {
        Player player = twPlayer.getPlayer();
        player.getInventory().clear();

        ItemStack optionsItem = new ItemStack(Material.COMPASS, 1);
        ItemMeta optionsItemMeta = optionsItem.getItemMeta();
        optionsItemMeta.displayName(Lang.c(player, "editor.item.options.name"));
        optionsItem.setItemMeta(optionsItemMeta);

        ItemStack saveItem = new ItemStack(Material.CLOCK);
        ItemMeta saveItemMeta = saveItem.getItemMeta();
        saveItemMeta.displayName(Lang.c(player, "editor.item.exit.name"));
        saveItemMeta.lore(Lang.list(player, "editor.item.exit.lore"));
        saveItem.setItemMeta(saveItemMeta);

        player.getInventory().setItem(7, optionsItem);
        player.getInventory().setItem(6, getInstructionsBook(Lang.localeOf(player)));
        player.getInventory().setItem(8, saveItem);
    }

    public Location removeLastTrackSpawn() {
        return trackSpawns.removeLast();
    }

    public void addNewTrackSpawn(Location location) {
        if (isWorldInvalid(location.getWorld().getName())) return;
        Player player = twPlayer.getPlayer();
        if (trackSpawns.contains(location)) {
            player.sendMessage(Lang.c(player, "editor.track_spawns.already_exists"));
            return;
        }
        trackSpawns.add(location);
        player.sendMessage(Lang.c(player, "editor.track_spawns.added", location.toVector()));
    }

    public Location removeTrackSpawn(Location location) {
        Iterator<Location> iterator = trackSpawns.iterator();
        while (iterator.hasNext()) {
            Location trackSpawn = iterator.next();
            if (trackSpawn.equals(location)) {
                iterator.remove();
                return trackSpawn;
            }
        }
        return null;
    }

    public void addNewTrackBound(Location location) {
        if (isWorldInvalid(location.getWorld().getName())) return;
        Player player = twPlayer.getPlayer();
        try {
            Location trackSpawn = trackSpawns.getFirst();
            Vector trackBound = location.clone().subtract(trackSpawn).toVector();
            for (int i = 0; i < trackBounds.length; i++) {
                if (trackBounds[i] != null) {
                    if (trackBounds[i].equals(trackBound)) {
                        player.sendMessage(Lang.c(player, "editor.track_bounds.already_exists"));
                        return;
                    }
                    continue;
                }
                trackBounds[i] = trackBound;
                break;
            }
        } catch (NoSuchElementException e) {
            player.sendMessage(Lang.c(player, "editor.track_spawns.configure_first"));
        }
    }

    public Vector removeLastTrackBound() {
        for (int i = trackBounds.length - 1; i > -1; i--) {
            if (trackBounds[i] != null) {
                Vector removed = trackBounds[i];
                trackBounds[i] = null;
                return removed;
            }
        }
        return null;
    }

    public Vector removeTrackBound(Location location) {
        Player player = twPlayer.getPlayer();
        try {
            Location trackSpawn = trackSpawns.getFirst();
            Vector trackBound = location.clone().subtract(trackSpawn).toVector();
            for (int i = 0; i < trackBounds.length; i++) {
                if (trackBounds[i] == null) continue;
                if (trackBounds[i].equals(trackBound)) {
                    trackBounds[i] = null;
                    return trackBound;
                }
            }
        } catch (NoSuchElementException e) {
            player.sendMessage(Lang.c(player, "editor.track_spawns.configure_first"));
        }
        return null;
    }

    public void removeSelectedPath() {
        Player player = twPlayer.getPlayer();
        if (paths.isEmpty()) {
            player.sendMessage(Lang.c(player, "editor.paths.none_left"));
            return;
        }

        try {
            int pathSize = paths.get(selectedPathIndex).size();
            paths.remove(selectedPathIndex);
            player.sendMessage(Lang.c(player, "editor.paths.removed", pathSize));
        } catch (IndexOutOfBoundsException e) {
            selectedPathIndex = 0;
        }

        selectedPathIndex--;
        if (selectedPathIndex < 0) selectedPathIndex = 0;
    }

    public void addNewWaypoint(Location location) {
        if (isWorldInvalid(location.getWorld().getName())) return;
        Player player = twPlayer.getPlayer();
        if (paths.isEmpty()) {
            player.sendMessage(Lang.c(player, "editor.paths.make_first"));
            return;
        }
        try {
            Location trackSpawn = trackSpawns.getFirst();
            Vector waypoint = location.clone().subtract(trackSpawn).toVector();
            if (paths.get(selectedPathIndex).contains(waypoint)) {
                player.sendMessage(Lang.c(player, "editor.paths.waypoint_already"));
                return;
            }
            paths.get(selectedPathIndex).add(waypoint);
            player.sendMessage(Lang.c(player, "editor.paths.waypoint_added"));
        } catch (NoSuchElementException e) {
            player.sendMessage(Lang.c(player, "editor.track_spawns.configure_first"));
        } catch (IndexOutOfBoundsException e) {
            player.sendMessage(Lang.c(player, "editor.error.index_out_of_bounds_add"));
        }
    }

    public void removeWaypoint(Location location) {
        if (paths.isEmpty()) return;
        if (isWorldInvalid(location.getWorld().getName())) return;
        Player player = twPlayer.getPlayer();
        try {
            Location trackSpawn = trackSpawns.getFirst();
            Vector waypoint = location.clone().subtract(trackSpawn).toVector();
            boolean existed = paths.get(selectedPathIndex).remove(waypoint);
            if (existed)
                player.sendMessage(Lang.c(player, "editor.paths.waypoint_removed", waypoint));
        } catch (NoSuchElementException e) {
            player.sendMessage(Lang.c(player, "editor.track_spawns.configure_first"));
        } catch (IndexOutOfBoundsException e) {
            player.sendMessage(Lang.c(player, "editor.error.index_out_of_bounds_remove"));
        }
    }

    private boolean isWorldInvalid(String worldName) {
        Player player = twPlayer.getPlayer();
        if (this.worldName == null) {
            player.sendMessage(Lang.c(player, "editor.world.not_set"));
            return true;
        }
        if (!this.worldName.equals(worldName)) {
            player.sendMessage(Lang.c(player, "editor.world.mismatch", Component.text(this.worldName, NamedTextColor.RED)));
            return true;
        }
        return false;
    }

    public void changeSelectedPathIndex() {
        if (paths.isEmpty()) {
            selectedPathIndex = 0;
            return;
        }
        if (selectedPathIndex == paths.size() - 1) {
            selectedPathIndex = 0;
        } else {
            selectedPathIndex++;
        }
        Player player = twPlayer.getPlayer();
        player.sendMessage(Lang.c(player, "editor.paths.selected", selectedPathIndex, paths.get(selectedPathIndex).size()));
    }

    private boolean verifyConfigurationValidity() {
        Player player = twPlayer.getPlayer();
        if (worldName == null) return false;
        if (towerPlaceMaterial == null) return false;
        if (plugin.getServer().getWorld(worldName) == null) {
            player.sendMessage(Lang.c(player, "editor.world.does_not_exist"));
            return false;
        }
        if (trackSpawns.size() > availableColors.size() || trackSpawns.size() < 2) return false;
        if (getTrackBoundsLength() != 4) return false;
        if (paths.isEmpty()) return false;
        for (Location location : trackSpawns) {
            if (isWorldInvalid(location.getWorld().getName())) return false;
        }
        for (Vector v1 : trackBounds) {
            int inlineCounter = 0;
            for (Vector v2 : trackBounds) {
                if (!v1.equals(v2)) {
                    if (areVectorsDifferentInOneDimension(v1, v2)) inlineCounter++;
                }
            }
            if (inlineCounter != 2) {
                player.sendMessage(Lang.c(player, "editor.track_bounds.not_rectangle"));
                return false;
            }
        }
        for (List<Vector> path : paths) {
            if (path.size() < 3) {
                player.sendMessage(Lang.c(player, "editor.paths.too_short"));
                return false;
            }
            for (int i = 1; i < path.size() - 1; i++) {
                if (!areVectorsDifferentInOneDimension(path.get(i), path.get(i - 1)) || !areVectorsDifferentInOneDimension(path.get(i), path.get(i + 1))) {
                    player.sendMessage(Lang.c(player, "editor.paths.consecutive_invalid"));
                    return false;
                }
            }
        }
        return true;
    }

    private boolean isPlayerEditor(UUID uuid) {
        return uuid.equals(twPlayer.getPlayer().getUniqueId());
    }

    public List<NamedTextColor> getAvailableColors() {
        return availableColors;
    }

    public Vector[] getTrackBounds() {
        return trackBounds;
    }

    public ArrayList<ArrayList<Vector>> getPaths() {
        return paths;
    }

    public List<Location> getTrackSpawns() {
        return trackSpawns;
    }

    public int getSelectedPathIndex() {
        return selectedPathIndex;
    }

    public String getWorldName() {
        return worldName;
    }

    public Location getLobbySpawn() {
        return lobbySpawn;
    }

    public Material getTowerPlaceMaterial() {
        return towerPlaceMaterial;
    }

    public void setTowerPlaceMaterial(Material material) {
        towerPlaceMaterial = material;
    }

    public void setLobbySpawn(Location lobbySpawn) {
        this.lobbySpawn = lobbySpawn;
    }

    public boolean isArenaEnabled() {
        return enabled;
    }

    private boolean areVectorsDifferentInOneDimension(Vector v1, Vector v2) {
        //excluding Y
        int differentDimensions = 0;
        if (v1.getX() != v2.getX()) differentDimensions++;
        if (v1.getZ() != v2.getZ()) differentDimensions++;
        return differentDimensions == 1;
    }

    public void setEnabled(boolean enabled) {
        if (enabled) {
            enabled = verifyConfigurationValidity();
            if (!enabled) {
                twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "editor.arena.invalid_config"));
            }
        }
        this.enabled = enabled;
    }

    public void setWorldName(String worldName) {
        this.worldName = worldName;
    }

    public String getArenaName() {
        return arenaName;
    }

    public int getTrackBoundsLength() {
        int counter = 0;
        for (Vector bound : trackBounds) {
            if (bound != null) counter++;
        }
        return counter;
    }

    public static void generateInstructionsBook() {
        instructionsBooks.clear();
        for (String locale : Lang.locales()) {
            getInstructionsBook(locale);
        }
    }

    private static ItemStack getInstructionsBook(String locale) {
        return instructionsBooks.computeIfAbsent(locale, ArenaEditor::buildInstructionsBook);
    }

    private static ItemStack buildInstructionsBook(String locale) {
        ItemStack book = new ItemStack(Material.WRITTEN_BOOK);
        BookMeta bookMeta = (BookMeta) book.getItemMeta();
        bookMeta.author(Lang.c(locale, "editor.book.author"));
        bookMeta.title(Lang.c(locale, "editor.book.title"));
        List<Component> pages = new ArrayList<>();
        for (String pageKey : INSTRUCTIONS_PAGE_KEYS) {
            pages.add(Component.join(JoinConfiguration.newlines(), Lang.list(locale, pageKey)));
        }
        bookMeta.addPages(pages.toArray(new Component[0]));
        book.setItemMeta(bookMeta);
        return book;
    }
}
