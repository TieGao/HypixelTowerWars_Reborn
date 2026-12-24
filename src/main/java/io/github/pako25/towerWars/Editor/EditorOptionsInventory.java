package io.github.pako25.towerWars.Editor;

import io.github.pako25.towerWars.Player.TWPlayer;
import io.github.pako25.towerWars.lang.Lang;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.title.Title;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.conversations.Conversation;
import org.bukkit.conversations.ConversationContext;
import org.bukkit.conversations.Prompt;
import org.bukkit.conversations.StringPrompt;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.NoSuchElementException;

public class EditorOptionsInventory implements InventoryHolder {

    private static final String MATERIAL_LIST_URL = "https://hub.spigotmc.org/javadocs/spigot/org/bukkit/Material.html";
    private static final int INVENTORY_SIZE = 45;
    private static final int SLOT_WORLD_NAME = 11;
    private static final int SLOT_TRACK_SPAWNS = 13;
    private static final int SLOT_TRACK_BOUNDS = 15;
    private static final int SLOT_TRACK_PATHS = 28;
    private static final int SLOT_ENABLED = 34;
    private static final int SLOT_LOBBY_SPAWN = 30;
    private static final int SLOT_TOWER_BLOCK = 32;

    private final Inventory inventory;
    private final TWPlayer twPlayer;
    private final JavaPlugin plugin;
    private final ArenaEditor arenaEditor;

    public EditorOptionsInventory(JavaPlugin plugin, TWPlayer twPlayer, ArenaEditor arenaEditor) {
        this.arenaEditor = arenaEditor;
        this.twPlayer = twPlayer;
        this.plugin = plugin;
        this.inventory = plugin.getServer().createInventory(this, INVENTORY_SIZE,
                Lang.c(twPlayer.getPlayer(), "editor.item.options.name"));
        loadInventory();
    }

    private void loadInventory() {
        Player player = twPlayer.getPlayer();

        //WORLD NAME
        ItemStack worldNameItem = new ItemStack(Material.OAK_SIGN, 1);
        ItemMeta worldNameItemMeta = worldNameItem.getItemMeta();
        String worldName = arenaEditor.getWorldName();
        worldNameItemMeta.displayName(Lang.c(player, "editor.options.world_name.name"));

        Component worldNameValue = worldName == null
                ? Lang.c(player, "editor.options.world_name.value_unset")
                : Lang.c(player, "editor.options.world_name.value_set", Component.text(worldName, NamedTextColor.GREEN));

        List<Component> worldNameLoreComponents = List.of(
                Component.empty(),
                worldNameValue,
                Lang.c(player, "editor.options.world_name.hint")
        );

        worldNameItemMeta.lore(worldNameLoreComponents);
        worldNameItem.setItemMeta(worldNameItemMeta);
        inventory.setItem(SLOT_WORLD_NAME, worldNameItem);

        //TRACK SPAWNS
        ItemStack trackSpawnsItem = new ItemStack(Material.GOLD_BLOCK, 1);
        ItemMeta trackSpawnsItemMeta = trackSpawnsItem.getItemMeta();
        boolean trackSpawnsConfigured = arenaEditor.getTrackSpawns().size() <= arenaEditor.getAvailableColors().size() && arenaEditor.getTrackSpawns().size() > 1;
        trackSpawnsItemMeta.displayName(Lang.c(player, "editor.options.track_spawns.name"));

        List<Component> trackSpawnsLoreComponents = new ArrayList<>();
        trackSpawnsLoreComponents.add(Component.empty());
        trackSpawnsLoreComponents.add(Lang.c(player,
                trackSpawnsConfigured ? "editor.options.track_spawns.configured_ok" : "editor.options.track_spawns.configured_bad",
                Component.text(arenaEditor.getTrackSpawns().size() + "/" + arenaEditor.getAvailableColors().size(),
                        trackSpawnsConfigured ? NamedTextColor.GREEN : NamedTextColor.RED)));
        trackSpawnsLoreComponents.addAll(Lang.list(player, "editor.options.track_spawns.lore"));
        for (Location trackSpawn : arenaEditor.getTrackSpawns()) {
            trackSpawnsLoreComponents.add(Lang.c(player, "editor.options.track_spawns.entry",
                    trackSpawn.getBlockX() + " " + trackSpawn.getBlockY() + " " + trackSpawn.getBlockZ()));
        }

        trackSpawnsItemMeta.lore(trackSpawnsLoreComponents);
        trackSpawnsItem.setItemMeta(trackSpawnsItemMeta);
        inventory.setItem(SLOT_TRACK_SPAWNS, trackSpawnsItem);

        //TRACK BOUNDS
        ItemStack trackBoundsItem = new ItemStack(Material.OAK_FENCE);
        ItemMeta trackBoundsItemMeta = trackBoundsItem.getItemMeta();
        trackBoundsItemMeta.displayName(Lang.c(player, "editor.options.track_bounds.name"));

        boolean trackBoundsConfigured = arenaEditor.getTrackBoundsLength() == 4;
        List<Component> trackBoundsLoreComponents = new ArrayList<>();
        trackBoundsLoreComponents.add(Component.empty());
        trackBoundsLoreComponents.add(Lang.c(player,
                trackBoundsConfigured ? "editor.options.track_bounds.configured_ok" : "editor.options.track_bounds.configured_bad",
                Component.text(arenaEditor.getTrackBoundsLength() + "/4",
                        trackBoundsConfigured ? NamedTextColor.GREEN : NamedTextColor.RED)));
        trackBoundsLoreComponents.addAll(Lang.list(player, "editor.options.track_bounds.lore"));
        Location firstTrackSpawn;
        try {
            firstTrackSpawn = arenaEditor.getTrackSpawns().getFirst().clone();
        } catch (NoSuchElementException e) {
            firstTrackSpawn = null;
        }

        if (firstTrackSpawn == null) {
            trackBoundsLoreComponents.add(Lang.c(player, "editor.options.track_bounds.first_spawn"));
        } else {
            for (Vector trackBound : arenaEditor.getTrackBounds()) {
                if (trackBound == null) continue;
                Location trackBoundLocation = firstTrackSpawn.clone().add(trackBound);
                trackBoundsLoreComponents.add(Lang.c(player, "editor.options.track_bounds.entry",
                        trackBoundLocation.getBlockX() + " " + trackBoundLocation.getBlockY() + " " + trackBoundLocation.getBlockZ()));
            }
        }

        trackBoundsItemMeta.lore(trackBoundsLoreComponents);
        trackBoundsItem.setItemMeta(trackBoundsItemMeta);
        inventory.setItem(SLOT_TRACK_BOUNDS, trackBoundsItem);

        //TRACK PATHS
        ItemStack trackPathsItem = new ItemStack(Material.RAIL);
        ItemMeta trackPathsItemMeta = trackPathsItem.getItemMeta();

        trackPathsItemMeta.displayName(Lang.c(player, "editor.options.track_paths.name"));
        boolean pathsConfigurationValid = !arenaEditor.getPaths().isEmpty();
        for (List<Vector> path : arenaEditor.getPaths()) {
            if (path.size() < 3) {
                pathsConfigurationValid = false;
                break;
            }
        }

        List<Component> trackPathsLoreComponents = new ArrayList<>();
        trackPathsLoreComponents.add(Component.empty());
        trackPathsLoreComponents.add(Lang.c(player, pathsConfigurationValid
                ? "editor.options.track_paths.configured_yes"
                : "editor.options.track_paths.configured_no"));
        trackPathsLoreComponents.addAll(Lang.list(player, "editor.options.track_paths.lore"));
        int pathCount = 0;
        for (List<Vector> path : arenaEditor.getPaths()) {
            trackPathsLoreComponents.add(Lang.c(player, "editor.path.entry",
                    Component.text(pathCount, NamedTextColor.GRAY),
                    Component.text(path.size(), NamedTextColor.GRAY)));
            pathCount++;
        }

        trackPathsItemMeta.lore(trackPathsLoreComponents);
        trackPathsItem.setItemMeta(trackPathsItemMeta);
        inventory.setItem(SLOT_TRACK_PATHS, trackPathsItem);

        //ENABLED
        ItemStack trackEnabledItem = new ItemStack(arenaEditor.isArenaEnabled() ? Material.GREEN_WOOL : Material.RED_WOOL);
        ItemMeta trackEnabledItemMeta = trackEnabledItem.getItemMeta();
        trackEnabledItemMeta.displayName(Lang.c(player, "editor.options.enabled.name"));
        trackEnabledItemMeta.lore(List.of(Lang.c(player, arenaEditor.isArenaEnabled()
                ? "editor.options.enabled.lore_enabled"
                : "editor.options.enabled.lore_disabled")));
        trackEnabledItem.setItemMeta(trackEnabledItemMeta);
        inventory.setItem(SLOT_ENABLED, trackEnabledItem);

        //LOBBY SPAWN
        ItemStack arenaLobbySpawnItem = new ItemStack(Material.GLASS);
        ItemMeta arenaLobbySpawnItemMeta = arenaLobbySpawnItem.getItemMeta();
        boolean configuredLobbySpawn = arenaEditor.getLobbySpawn() != null;
        arenaLobbySpawnItemMeta.displayName(Lang.c(player, "editor.options.lobby_spawn.name"));
        arenaLobbySpawnItemMeta.lore(List.of(
                Lang.c(player, "editor.options.lobby_spawn.warning"),
                Lang.c(player, "editor.options.lobby_spawn.left_click"),
                configuredLobbySpawn
                        ? Lang.c(player, "editor.options.lobby_spawn.location_set",
                        Component.text(arenaEditor.getLobbySpawn().toVector().toString(), NamedTextColor.GREEN))
                        : Lang.c(player, "editor.options.lobby_spawn.location_unset")
        ));
        arenaLobbySpawnItem.setItemMeta(arenaLobbySpawnItemMeta);
        inventory.setItem(SLOT_LOBBY_SPAWN, arenaLobbySpawnItem);

        //TOWER BLOCK
        ItemStack towerBlockItem = new ItemStack(Material.COBBLESTONE);
        ItemMeta towerBlockItemMeta = towerBlockItem.getItemMeta();
        towerBlockItemMeta.displayName(Lang.c(player, "editor.options.tower_block.name"));
        boolean towerPlaceMaterialSet = arenaEditor.getTowerPlaceMaterial() != null;
        List<Component> towerBlockLoreComponents = new ArrayList<>();
        towerBlockLoreComponents.add(Lang.c(player, "editor.options.tower_block.left_click"));
        towerBlockLoreComponents.add(towerPlaceMaterialSet
                ? Lang.c(player, "editor.options.tower_block.material_set",
                Component.text(arenaEditor.getTowerPlaceMaterial().toString(), NamedTextColor.GREEN))
                : Lang.c(player, "editor.options.tower_block.material_unset"));
        towerBlockLoreComponents.add(Component.empty());
        towerBlockLoreComponents.addAll(Lang.list(player, "editor.options.tower_block.description"));
        towerBlockItemMeta.lore(towerBlockLoreComponents);
        towerBlockItem.setItemMeta(towerBlockItemMeta);
        inventory.setItem(SLOT_TOWER_BLOCK, towerBlockItem);
    }

    @Override
    public @NotNull Inventory getInventory() {
        return inventory;
    }

    public void itemClick(ItemStack item, boolean isLeftClick, boolean isRightClick) {
        Player player = twPlayer.getPlayer();
        switch (item.getType()) {
            case OAK_SIGN:
                arenaEditor.setWorldName(player.getWorld().getName());
                break;
            case GOLD_BLOCK:
                if (isRightClick) {
                    if (arenaEditor.getTrackSpawns().isEmpty()) {
                        player.sendMessage(Lang.c(player, "editor.track_spawns.none_left"));
                        return;
                    }
                    Location removed = arenaEditor.removeLastTrackSpawn();
                    player.sendMessage(Lang.c(player, "editor.track_spawns.removed_last", removed.toVector()));
                }
                if (isLeftClick) {
                    ItemStack trackSpawnStick = new ItemStack(Material.STICK, 1);
                    ItemMeta trackSpawnStickMeta = trackSpawnStick.getItemMeta();
                    trackSpawnStickMeta.displayName(Lang.c(player, "editor.item.track_spawn_stick.name"));
                    trackSpawnStickMeta.lore(Lang.list(player, "editor.item.track_spawn_stick.lore"));
                    trackSpawnStick.setItemMeta(trackSpawnStickMeta);

                    arenaEditor.giveDefaultInventory();
                    player.getInventory().addItem(trackSpawnStick);
                }
                break;
            case OAK_FENCE:
                if (isRightClick) {
                    if (arenaEditor.getTrackBoundsLength() == 0) {
                        player.sendMessage(Lang.c(player, "editor.track_bounds.none_left"));
                        return;
                    }
                    Vector removed = arenaEditor.removeLastTrackBound();
                    player.sendMessage(Lang.c(player, "editor.track_bounds.removed_last", removed.toString()));
                }
                if (isLeftClick) {
                    try {
                        Location trackSpawn = arenaEditor.getTrackSpawns().getFirst();
                        player.teleport(trackSpawn.clone().add(0, 2, 0));
                    } catch (NoSuchElementException e) {
                        player.sendMessage(Lang.c(player, "editor.track_spawns.configure_first"));
                        return;
                    }
                    ItemStack trackBoundsFence = new ItemStack(Material.OAK_FENCE, 1);
                    ItemMeta trackBoundsFenceMeta = trackBoundsFence.getItemMeta();
                    trackBoundsFenceMeta.displayName(Lang.c(player, "editor.item.track_bounds_fence.name"));
                    trackBoundsFenceMeta.lore(Lang.list(player, "editor.item.track_bounds_fence.lore"));
                    trackBoundsFence.setItemMeta(trackBoundsFenceMeta);

                    arenaEditor.giveDefaultInventory();
                    player.getInventory().addItem(trackBoundsFence);
                }
                break;
            case RAIL:
                if (isRightClick) {
                    arenaEditor.getPaths().add(new ArrayList<>());
                }
                if (isLeftClick || (isRightClick && player.getInventory().contains(Material.RAIL))) {
                    if (isLeftClick) {
                        try {
                            Location trackSpawn = arenaEditor.getTrackSpawns().getFirst();
                            player.teleport(trackSpawn.clone().add(0, 2, 0));
                        } catch (NoSuchElementException e) {
                            player.sendMessage(Lang.c(player, "editor.track_spawns.configure_first"));
                            return;
                        }
                    }
                    ItemStack rail = new ItemStack(Material.RAIL);
                    ItemMeta railMeta = rail.getItemMeta();
                    railMeta.displayName(Lang.c(player, "editor.item.waypoint_configurator.name"));
                    railMeta.lore(Lang.list(player, "editor.item.waypoint_configurator.lore"));
                    rail.setItemMeta(railMeta);

                    ItemStack repeater = new ItemStack(Material.REPEATER);
                    ItemMeta repeaterMeta = repeater.getItemMeta();
                    repeaterMeta.displayName(Lang.c(player, "editor.item.path_selection.name"));
                    List<Component> repeaterMetaLoreComponents = new ArrayList<>(Lang.list(player, "editor.item.path_selection.lore"));
                    int pathCount = 0;
                    for (List<Vector> path : arenaEditor.getPaths()) {
                        NamedTextColor pathColorInLore = pathCount == arenaEditor.getSelectedPathIndex() ? NamedTextColor.YELLOW : NamedTextColor.GRAY;
                        repeaterMetaLoreComponents.add(Lang.c(player,
                                pathCount == arenaEditor.getSelectedPathIndex() ? "editor.path.entry_selected" : "editor.path.entry",
                                Component.text(pathCount, pathColorInLore),
                                Component.text(path.size(), pathColorInLore)));
                        pathCount++;
                    }
                    repeaterMeta.lore(repeaterMetaLoreComponents);
                    repeater.setItemMeta(repeaterMeta);

                    arenaEditor.giveDefaultInventory();
                    player.getInventory().addItem(rail);
                    player.getInventory().addItem(repeater);
                }
                break;
            case GREEN_WOOL:
                arenaEditor.setEnabled(false);
                break;
            case RED_WOOL:
                arenaEditor.setEnabled(true);
                break;
            case GLASS:
                arenaEditor.setLobbySpawn(player.getLocation());
                break;
            case COBBLESTONE:
                StringPrompt prompt = new StringPrompt() {
                    @Override
                    public @NotNull String getPromptText(@NotNull ConversationContext context) {
                        return Lang.legacy(player, "editor.material.prompt");
                    }

                    @Override
                    public @Nullable Prompt acceptInput(@NotNull ConversationContext context, @Nullable String input) {
                        try {
                            if (input == null) throw new IllegalArgumentException();
                            Material newMaterial = Material.matchMaterial(input, false);
                            if (newMaterial == null || !newMaterial.isBlock()) throw new IllegalArgumentException();
                            arenaEditor.setTowerPlaceMaterial(newMaterial);
                            player.sendMessage(Lang.c(player, "editor.material.success"));
                        } catch (IllegalArgumentException e) {
                            player.sendMessage(Lang.c(player, "editor.material.invalid"));
                            Component materialLink = Lang.c(player, "editor.material.invalid_list_link")
                                    .clickEvent(ClickEvent.openUrl(MATERIAL_LIST_URL))
                                    .hoverEvent(HoverEvent.showText(Component.text(MATERIAL_LIST_URL)));
                            player.sendMessage(Lang.c(player, "editor.material.invalid_list", materialLink));
                        }
                        arenaEditor.endMaterialPromptAndUnfreeze();
                        return END_OF_CONVERSATION;
                    }
                };
                Conversation conversation = new Conversation(plugin, player, prompt);
                // Also fires for /quit, plugin disable and any other abandonment;
                // normal completion is handled by acceptInput above. The guard in
                // endMaterialPromptAndUnfreeze() makes the second call a no-op.
                conversation.addConversationAbandonedListener(event -> arenaEditor.endMaterialPromptAndUnfreeze());
                arenaEditor.beginMaterialPrompt(conversation);
                if (!player.beginConversation(conversation)) {
                    arenaEditor.endMaterialPrompt();
                    player.sendMessage(Lang.c(player, "common.error"));
                    break;
                }
                player.closeInventory();
                player.showTitle(Title.title(Lang.c(player, "editor.material.title"), Component.empty(), Title.DEFAULT_TIMES));
                twPlayer.freeze();
                break;
        }
        inventory.clear();
        loadInventory();
    }
}
