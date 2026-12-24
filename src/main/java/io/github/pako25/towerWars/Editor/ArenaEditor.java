package io.github.pako25.towerWars.Editor;

import io.github.pako25.towerWars.config.CustomConfig;
import io.github.pako25.towerWars.domain.session.SessionScope;
import io.github.pako25.towerWars.domain.session.SessionState;
import io.github.pako25.towerWars.GameManagment.GameManager;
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
import org.bukkit.conversations.Conversation;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BookMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.Vector;

import java.io.File;
import java.util.*;
import java.util.regex.Pattern;

public class ArenaEditor {
    private static final List<ArenaEditor> EditorList = new ArrayList<>();
    /** Arena names end up in file names and config.yml; keep them path-safe. */
    private static final Pattern ARENA_NAME_PATTERN = Pattern.compile("^[A-Za-z0-9_-]{1,64}$");
    private static boolean quitListenerRegistered = false;
    private static final int SLOT_INSTRUCTIONS_BOOK = 6;
    private static final int SLOT_OPTIONS = 7;
    private static final int SLOT_EXIT = 8;
    private CustomConfig config;
    private final List<NamedTextColor> availableColors;
    private final Vector[] trackBounds = new Vector[4];
    private final ArrayList<ArrayList<Vector>> paths = new ArrayList<ArrayList<Vector>>();
    private final List<Location> trackSpawns = new ArrayList<>();
    private final String arenaName;
    private final TWPlayer twPlayer;
    private final JavaPlugin plugin;
    /** True while this arena only exists as an in-memory draft. */
    private final boolean newArena;
    /** True once this draft has been written to config.yml's arenas list. */
    private boolean registeredInConfig = false;
    private boolean materialPromptActive = false;
    private Conversation materialConversation;
    private String worldName;
    private boolean enabled;
    private static final Map<String, ItemStack> instructionsBooks = new HashMap<>();
    private static final List<String> INSTRUCTIONS_PAGE_KEYS = List.of(
            "editor.book.page1", "editor.book.page2", "editor.book.page3", "editor.book.page4",
            "editor.book.page5", "editor.book.page6", "editor.book.page7");
    private int selectedPathIndex = 0;
    private Location lobbySpawn;
    private Material towerPlaceMaterial;
    private GameManager gameManager;

    public static void newInstance(String arenaName, TWPlayer twPlayer, GameManager gameManager) {
        if (arenaName == null || !ARENA_NAME_PATTERN.matcher(arenaName).matches()) {
            twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "arena.configure.usage"));
            return;
        }
        for (ArenaEditor arenaEditor : EditorList) {
            if (arenaEditor.getArenaName().equals(arenaName)) {
                twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "editor.arena.already_editing"));
                return;
            }
        }
        if (!gameManager.beginEditing(arenaName)) {
            twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "arena.configure.in_game"));
            return;
        }
        try {
            EditorList.add(new ArenaEditor(arenaName, twPlayer, gameManager));
        } catch (RuntimeException ex) {
            gameManager.endEditing(arenaName);
            throw ex;
        }
    }

    /**
     * Closes the editor without saving. Kept with the historical boolean parameter
     * for source compatibility: its value is deliberately ignored, because a
     * disconnect/server-shutdown close must never persist an unconfirmed draft.
     */
    @Deprecated
    public static void closeInstanceByPlayer(TWPlayer twPlayer, boolean ignoredSave) {
        closeInstanceByPlayer(twPlayer, false, true);
    }

    /** Explicit save action (command or editor exit item): validate, save, close. */
    public static void saveInstanceByPlayer(TWPlayer twPlayer) {
        closeInstanceByPlayer(twPlayer, true, true);
    }

    /** Explicit discard action (command or sneak-right-click exit item). */
    public static void discardInstanceByPlayer(TWPlayer twPlayer) {
        closeInstanceByPlayer(twPlayer, false, true);
    }

    /**
     * @param explicitSave true only for a caller-initiated save action.
     * @param notify send chat feedback; false on disconnect/server shutdown.
     */
    private static void closeInstanceByPlayer(TWPlayer twPlayer, boolean explicitSave, boolean notify) {
        UUID uuid = twPlayer.getPlayer().getUniqueId();

        List<ArenaEditor> targets = new ArrayList<>();
        for (ArenaEditor arenaEditor : EditorList) {
            if (arenaEditor.isPlayerEditor(uuid)) targets.add(arenaEditor);
        }
        if (targets.isEmpty()) return;

        boolean closed = false;
        for (ArenaEditor arenaEditor : targets) {
            if (explicitSave) {
                if (!arenaEditor.saveConfig()) {
                    if (notify) {
                        twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "editor.arena.invalid_config"));
                    }
                    // Keep the session open: the draft must not be lost/overwritten
                    // because a save attempt failed.
                    continue;
                }
                if (notify) twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "editor.arena.saved"));
            } else {
                arenaEditor.discardDraft();
                if (notify) twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "editor.arena.discarded"));
            }
            arenaEditor.detachFromPlayer();
            EditorList.remove(arenaEditor);
            closed = true;
        }

        if (!closed) return;
        twPlayer.setInEditor(false);
        twPlayer.setActiveArenaEditor(null);
        if (notify) twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "editor.arena.quit"));
    }

    public static void closeAllEditors() {
        // Plugin disable / server shutdown: never persist unconfirmed drafts.
        JavaPlugin plugin = CustomConfig.getPlugin();
        for (ArenaEditor arenaEditor : new ArrayList<>(EditorList)) {
            try {
                arenaEditor.discardDraft();
                arenaEditor.detachFromPlayer();
            } catch (RuntimeException e) {
                // One broken session must not leave the rest registered.
                plugin.getLogger().severe("Could not close editor for arena '" + arenaEditor.getArenaName()
                        + "': " + e.getMessage());
            }
        }
        EditorList.clear();
    }

    private ArenaEditor(String arenaName, TWPlayer twPlayer, GameManager gameManager) {
        this.arenaName = arenaName;
        this.twPlayer = twPlayer;
        this.plugin = CustomConfig.getPlugin();
        this.gameManager = gameManager;
        this.availableColors = gameManager.getAllColors();
        ensureQuitListener();

        List<String> allArenas = gameManager.getAllArenas();
        if (allArenas.contains(arenaName)) {
            this.newArena = false;
            twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "editor.arena.existing"));
            config = CustomConfig.getCustomConfig(arenaName);
            if (config == null) {
                CustomConfig.setup(arenaName);
                config = CustomConfig.getCustomConfig(arenaName);
            }
            config.reload();
            loadExistingArena();
        } else {
            this.newArena = true;
            twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "editor.arena.creating", arenaName));
            // Do not create <arena>.yml nor touch config.yml's arenas until an
            // explicit save passes validation (see saveConfig()).
        }

        enterEditingMode();
        showEditorOptions();
    }

    public void showEditorOptions() {
        twPlayer.openArenaEditorInventory(this);
    }

    private void enterEditingMode() {
        // P0-08: capture the player's pre-editor state once; every exit path
        // (explicit save/discard, disconnect, plugin disable) restores it.
        twPlayer.captureSessionSnapshot();
        twPlayer.transitionTo(SessionState.EDITING, SessionScope.forEditor(arenaName));
        twPlayer.setActiveArenaEditor(this);
        if (!trackSpawns.isEmpty()) {
            Location firstSpawn = trackSpawns.getFirst();
            if (firstSpawn.getWorld() != null) {
                twPlayer.getPlayer().teleport(firstSpawn.clone().add(0, 1, 0));
            } else {
                plugin.getLogger().warning("Arena '" + arenaName
                        + "' has a first track spawn without a loaded world; not teleporting the editor.");
            }
        }
        twPlayer.getPlayer().setGameMode(GameMode.CREATIVE);
        giveDefaultInventory();
    }

    private void loadExistingArena() {
        FileConfiguration cfg = config.getCustomFile();

        // ENABLED -- read the real value; saving an enabled arena must never
        // silently disable it.
        enabled = cfg.getBoolean("enabled", false);

        // WORLD NAME must be read before any coordinate: Locations must belong to
        // the arena's configured world, not to the admin's current world.
        worldName = cfg.getString("worldName");
        if (worldName != null) {
            worldName = worldName.trim();
            if (worldName.isEmpty()) worldName = null;
        }
        World world = resolveWorld(worldName);
        if (worldName != null && world == null) {
            plugin.getLogger().warning("Arena '" + arenaName + "' references world '" + worldName
                    + "' which is not loaded; coordinates are loaded without a world.");
        }

        // ARENA LOBBY SPAWN
        List<?> locationRaw = cfg.getList("lobbyLocation");
        if (locationRaw == null || locationRaw.size() != 3) {
            lobbySpawn = null;
        } else {
            Integer x = coordinateAt(locationRaw, 0);
            Integer y = coordinateAt(locationRaw, 1);
            Integer z = coordinateAt(locationRaw, 2);
            if (x == null || y == null || z == null) {
                plugin.getLogger().warning("Invalid lobbyLocation entry for arena '" + arenaName + "': " + locationRaw);
                lobbySpawn = null;
            } else {
                lobbySpawn = new Location(world, x, y, z);
            }
        }

        // SPAWNS
        List<?> spawnsRaw = cfg.getList("trackSpawns");
        if (spawnsRaw != null) {
            for (Object spawnObj : spawnsRaw) {
                if (!(spawnObj instanceof List<?> coords) || coords.size() != 3) {
                    plugin.getLogger().warning("Invalid trackSpawn entry, skipping: " + spawnObj);
                    continue;
                }
                Integer x = coordinateAt(coords, 0);
                Integer y = coordinateAt(coords, 1);
                Integer z = coordinateAt(coords, 2);
                if (x == null || y == null || z == null) {
                    plugin.getLogger().warning("Invalid trackSpawn entry, skipping: " + spawnObj);
                    continue;
                }
                trackSpawns.add(new Location(world, x, y, z));
            }
            // Truncate instead of returning: trackBounds/paths/towerPlaceMaterial
            // below still have to load, otherwise a later save can NPE or erase them.
            if (trackSpawns.size() > availableColors.size()) {
                plugin.getLogger().warning("Arena '" + arenaName + "' has more than " + availableColors.size()
                        + " track spawns! Extra entries will be removed.");
                while (trackSpawns.size() > availableColors.size()) {
                    trackSpawns.removeLast();
                }
            }
        }

        // BOUNDS
        List<?> boundsRaw = cfg.getList("trackBounds");
        if (boundsRaw != null) {
            if (boundsRaw.size() > trackBounds.length) {
                plugin.getLogger().warning("Arena '" + arenaName + "' has " + boundsRaw.size()
                        + " trackBounds entries; only the first " + trackBounds.length + " are loaded.");
            }
            int boundCount = Math.min(boundsRaw.size(), trackBounds.length);
            for (int i = 0; i < boundCount; i++) {
                if (!(boundsRaw.get(i) instanceof List<?> coords) || coords.size() != 3) {
                    plugin.getLogger().warning("Invalid trackBounds entry, skipping: " + boundsRaw.get(i));
                    continue;
                }
                Integer x = coordinateAt(coords, 0);
                Integer y = coordinateAt(coords, 1);
                Integer z = coordinateAt(coords, 2);
                if (x == null || y == null || z == null) {
                    plugin.getLogger().warning("Invalid trackBounds entry, skipping: " + boundsRaw.get(i));
                    continue;
                }
                trackBounds[i] = new Vector(x, y, z);
            }
        }

        // PATHS
        List<?> rawPaths = cfg.getList("paths");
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
                    Integer x = coordinateAt(coordList, 0);
                    Integer y = coordinateAt(coordList, 1);
                    Integer z = coordinateAt(coordList, 2);
                    if (x == null || y == null || z == null) {
                        plugin.getLogger().warning("Invalid coordinate, skipping: " + coordObj);
                        continue;
                    }
                    path.add(new Vector(x, y, z));
                }

                if (!path.isEmpty()) {
                    paths.add(path);
                }
            }
        }

        // TOWER PLACE MATERIAL
        String towerPlaceMaterialRaw = cfg.getString("towerPlaceMaterial");
        if (towerPlaceMaterialRaw != null) {
            towerPlaceMaterial = Material.matchMaterial(towerPlaceMaterialRaw, false);
        }
    }

    private World resolveWorld(String name) {
        return name == null ? null : plugin.getServer().getWorld(name);
    }

    private static Integer coordinateAt(List<?> coords, int index) {
        Object value = coords.get(index);
        return value instanceof Number number ? number.intValue() : null;
    }

    private boolean saveConfig() {
        if (!verifyConfigurationValidity()) {
            return false;
        }
        try {
            if (config == null) {
                CustomConfig.setup(arenaName);
                config = CustomConfig.getCustomConfig(arenaName);
            }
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

            if (towerPlaceMaterial == null) {
                cfg.set("towerPlaceMaterial", null);
            } else {
                cfg.set("towerPlaceMaterial", towerPlaceMaterial.name());
            }

            cfg.set("enabled", enabled);

            config.save();
        } catch (RuntimeException e) {
            plugin.getLogger().severe("Could not save arena '" + arenaName + "': " + e.getMessage());
            if (newArena && !registeredInConfig) deleteArenaFile();
            return false;
        }
        if (newArena && !registeredInConfig) {
            if (!registerInConfig()) {
                deleteArenaFile();
                return false;
            }
        }
        return true;
    }

    /** Writes a validated new arena into config.yml's arenas list exactly once. */
    private boolean registerInConfig() {
        List<String> allArenas = gameManager.getAllArenas();
        boolean added = !allArenas.contains(arenaName);
        if (added) allArenas.add(arenaName);
        try {
            CustomConfig mainConfig = CustomConfig.getCustomConfig("config");
            if (mainConfig == null) throw new IllegalStateException("config.yml is not loaded");
            mainConfig.getCustomFile().set("arenas", new ArrayList<>(allArenas));
            mainConfig.save();
            registeredInConfig = true;
            return true;
        } catch (RuntimeException e) {
            if (added) allArenas.remove(arenaName);
            plugin.getLogger().severe("Could not register arena '" + arenaName + "' in config.yml: " + e.getMessage());
            return false;
        }
    }

    /** Discards an unconfirmed draft and rolls back every trace of a new arena. */
    private void discardDraft() {
        if (!newArena || registeredInConfig) return;

        List<String> allArenas = gameManager.getAllArenas();
        if (allArenas.remove(arenaName)) {
            try {
                CustomConfig mainConfig = CustomConfig.getCustomConfig("config");
                if (mainConfig != null) {
                    mainConfig.getCustomFile().set("arenas", new ArrayList<>(allArenas));
                    mainConfig.save();
                }
            } catch (RuntimeException e) {
                plugin.getLogger().severe("Could not roll back arena '" + arenaName + "' from config.yml: " + e.getMessage());
            }
        }
        deleteArenaFile();
    }

    private void deleteArenaFile() {
        File arenaFile = new File(plugin.getDataFolder(), arenaName + ".yml");
        if (arenaFile.exists() && !arenaFile.delete()) {
            plugin.getLogger().warning("Could not delete discarded arena file " + arenaFile.getAbsolutePath());
        }
    }

    /** Clears per-session state without touching the saved configuration. */
    private void detachFromPlayer() {
        clearMaterialPrompt();
        gameManager.endEditing(arenaName);
        twPlayer.setInEditor(false);
        twPlayer.setActiveArenaEditor(null);
        Player player = twPlayer.getPlayer();
        if (player != null && player.isOnline()) {
            player.closeInventory();
        }
        if (twPlayer.hasSessionSnapshot()) {
            twPlayer.restoreSessionSnapshot();
        } else if (player != null && player.isOnline()) {
            // Legacy/partial session without a snapshot: at least drop editor items.
            player.getInventory().clear();
        }
    }

    /**
     * Disconnect safety net: close the draft as a discard before
     * TWPlayer.leaveServer() reaches its own close call. Registered at LOWEST so
     * it runs before the normal quit listener; P0-08's session snapshot then
     * restores the player's inventory/GameMode/location.
     */
    private static void ensureQuitListener() {
        if (quitListenerRegistered) return;
        quitListenerRegistered = true;
        JavaPlugin plugin = CustomConfig.getPlugin();
        plugin.getServer().getPluginManager().registerEvents(new Listener() {
            @EventHandler(priority = EventPriority.LOWEST)
            public void onPlayerQuit(PlayerQuitEvent event) {
                TWPlayer quitting = TWPlayer.getTWPlayer(event.getPlayer().getUniqueId());
                if (quitting == null || !quitting.isInEditor()) return;
                closeInstanceByPlayer(quitting, false, false);
            }
        }, plugin);
    }

    public void beginMaterialPrompt(Conversation conversation) {
        materialConversation = conversation;
        materialPromptActive = true;
    }

    public void endMaterialPrompt() {
        materialPromptActive = false;
        materialConversation = null;
    }

    /**
     * Releases the freeze applied for the material-name conversation. Safe to
     * call multiple times: only the first call restores invulnerability,
     * potion effects and GameMode.
     */
    public void endMaterialPromptAndUnfreeze() {
        if (!materialPromptActive) return;
        materialPromptActive = false;
        materialConversation = null;
        try {
            twPlayer.unfreeze();
        } catch (RuntimeException e) {
            plugin.getLogger().warning("Could not unfreeze " + twPlayer.getPlayer().getName()
                    + " after material input: " + e.getMessage());
        }
    }

    private void clearMaterialPrompt() {
        Conversation conversation = materialConversation;
        Player player = twPlayer.getPlayer();
        if (conversation != null && player != null && player.isOnline() && player.isConversing()) {
            player.abandonConversation(conversation);
        }
        endMaterialPromptAndUnfreeze();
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

        player.getInventory().setItem(SLOT_OPTIONS, optionsItem);
        player.getInventory().setItem(SLOT_INSTRUCTIONS_BOOK, getInstructionsBook(Lang.localeOf(player)));
        player.getInventory().setItem(SLOT_EXIT, saveItem);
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
            World spawnWorld = location.getWorld();
            if (spawnWorld == null || isWorldInvalid(spawnWorld.getName())) return false;
        }
        for (Vector v1 : trackBounds) {
            if (v1 == null) return false;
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
        if (enabled && !verifyConfigurationValidity()) {
            twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "editor.arena.invalid_config"));
            return;
        }
        this.enabled = enabled;
    }

    public void setWorldName(String worldName) {
        if (worldName == null || worldName.isBlank()) {
            this.worldName = null;
        } else {
            this.worldName = worldName.trim();
        }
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
