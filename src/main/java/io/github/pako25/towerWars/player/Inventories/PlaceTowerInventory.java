package io.github.pako25.towerWars.player.Inventories;

import io.github.pako25.towerWars.config.CustomConfig;
import io.github.pako25.towerWars.player.TWPlayer;
import io.github.pako25.towerWars.tower.TowerType;
import io.github.pako25.towerWars.player.DisplayNames;
import io.github.pako25.towerWars.lang.Lang;
import io.github.pako25.towerWars.presentation.menu.MenuClickContext;
import io.github.pako25.towerWars.presentation.menu.PaginatedMenu;
import io.github.pako25.towerWars.util.ItemIdentity;
import io.github.pako25.towerWars.util.PdcKeys;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Paginated tower shop. Each tower occupies one vertical column of up to five
 * icons (levels I-III and prestiges 1-2), so 9 towers fit on a page of 45
 * content slots and the 10th tower starts cleanly on page 2.
 */
public class PlaceTowerInventory extends PaginatedMenu {

    private static final int ROWS_PER_TOWER = 5;

    private final Inventory inventory;
    private final TWPlayer twPlayer;
    private final JavaPlugin plugin;
    private final UUID ownerUuid;

    public PlaceTowerInventory(JavaPlugin plugin, TWPlayer twPlayer) {
        this.twPlayer = twPlayer;
        this.plugin = plugin;
        this.ownerUuid = twPlayer.getPlayer().getUniqueId();
        this.inventory = plugin.getServer().createInventory(this, INVENTORY_SIZE,
                Lang.c(twPlayer.getPlayer(), "inv.place.title"));
    }

    @Override
    public void loadInventory() {
        // Read the live config object on every open: CustomConfig.setup()
        // replaces its FileConfiguration instance on reload, so caching this in
        // the inventory would keep showing stale prices after /config reload.
        FileConfiguration cfg = CustomConfig.getFileConfiguration("towerConfig");
        if (cfg == null || twPlayer.getTrack() == null) return;
        List<List<ItemStack>> columns = new ArrayList<>();

        for (String key : cfg.getKeys(false)) {
            String type = cfg.getString(key + ".type");
            if (type == null) continue;
            List<ItemStack> column = new ArrayList<>();
            if (type.equals("normal")) {
                Material levelsMaterial = Material.valueOf(cfg.getString(key + ".shop_material"));
                int income = twPlayer.getIncome();
                boolean level1Unlocked = cfg.getInt(key + ".levels.1.cost") < (income * 5);
                boolean level2Unlocked = cfg.getInt(key + ".levels.2.cost") < (income * 5);
                boolean level3Unlocked = cfg.getInt(key + ".levels.3.cost") < (income * 5);
                boolean prestige1Unlocked = cfg.getInt(key + ".prestiges.1.cost") < (income * 5);
                boolean prestige2Unlocked = cfg.getInt(key + ".prestiges.2.cost") < (income * 5);

                ItemStack level1Item = new ItemStack(level1Unlocked ? levelsMaterial : Material.BARRIER, 1);
                applyLevelsMeta(level1Item, cfg, key, 1);
                ItemStack level2Item = new ItemStack(level2Unlocked ? levelsMaterial : Material.BARRIER, 2);
                applyLevelsMeta(level2Item, cfg, key, 2);
                ItemStack level3Item = new ItemStack(level3Unlocked ? levelsMaterial : Material.BARRIER, 3);
                applyLevelsMeta(level3Item, cfg, key, 3);

                Material prestige1Material = Material.valueOf(cfg.getString(key + ".prestiges.1.shop_material"));
                ItemStack prestige1Item = new ItemStack(prestige1Unlocked ? prestige1Material : Material.BARRIER, 1);
                applyPrestigeLore(prestige1Item, cfg, key, 1);

                Material prestige2Material = Material.valueOf(cfg.getString(key + ".prestiges.2.shop_material"));
                ItemStack prestige2Item = new ItemStack(prestige2Unlocked ? prestige2Material : Material.BARRIER, 1);
                applyPrestigeLore(prestige2Item, cfg, key, 2);

                column.add(level1Item);
                column.add(level2Item);
                column.add(level3Item);
                column.add(prestige1Item);
                column.add(prestige2Item);
            }
            if (type.equals("support")) {
                int income = twPlayer.getIncome();
                boolean level1Unlocked = cfg.getInt(key + ".levels.1.cost") < (income * 5);
                boolean level2Unlocked = cfg.getInt(key + ".levels.2.cost") < (income * 5);

                Material levelsMaterial = Material.valueOf(cfg.getString(key + ".shop_material"));
                ItemStack level1Item = new ItemStack(level1Unlocked ? levelsMaterial : Material.BARRIER, 1);
                applyLevelsMeta(level1Item, cfg, key, 1);
                ItemStack level2Item = new ItemStack(level2Unlocked ? levelsMaterial : Material.BARRIER, 2);
                applyLevelsMeta(level2Item, cfg, key, 2);

                column.add(level1Item);
                column.add(level2Item);
            }
            if (!column.isEmpty()) columns.add(column);
        }
        renderColumns(columns, ROWS_PER_TOWER);
    }

    private void applyLevelsMeta(ItemStack item, FileConfiguration cfg, String key, int level) {
        Player player = twPlayer.getPlayer();
        String levelRoman = "I";
        if (level == 2) levelRoman = "II";
        if (level == 3) levelRoman = "III";

        ItemMeta meta = item.getItemMeta();
        TowerType towerType = TowerType.valueOf(key);
        meta.displayName(Lang.c(player, "inv.place.level_name",
                DisplayNames.tower(player, towerType, cfg.getString(key + ".name")),
                Component.text(levelRoman, NamedTextColor.YELLOW)));
        List<Component> lore = new ArrayList<>(List.of(
                Lang.c(player, "inv.place.damage", yellow(cfg.getString(key + ".levels." + level + ".damage"))),
                Lang.c(player, "inv.place.reload", yellow(cfg.getString(key + ".levels." + level + ".reload"))),
                Lang.c(player, "inv.place.range", yellow(cfg.getString(key + ".levels." + level + ".range"))),
                Lang.c(player, "inv.place.splash", yellow(cfg.getString(key + ".levels." + level + ".splash"))),
                Component.text(" "),
                Lang.c(player, "inv.place.cost", gold(cfg.getString(key + ".levels." + level + ".cost")))
        ));
        String rawSpecial = cfg.getString(key + ".levels." + level + ".special");
        if (rawSpecial != null && !rawSpecial.isEmpty()) {
            lore.add(Component.text(" "));
            lore.add(Lang.c(player, "inv.place.special"));
            lore.addAll(DisplayNames.towerSpecial(player, towerType, "levels", level, rawSpecial));
        }
        meta.lore(io.github.pako25.towerWars.util.ItemText.plainLore(lore));
        applyMetaStorage(meta, key, level, 0);
        item.setItemMeta(meta);
        PdcKeys.Storage.tag(item, plugin, PdcKeys.ACTION_PLACE_TOWER, ownerUuid, getMenuId());
    }

    private void applyPrestigeLore(ItemStack item, FileConfiguration cfg, String key, int prestige) {
        Player player = twPlayer.getPlayer();
        ItemMeta meta = item.getItemMeta();
        TowerType towerType = TowerType.valueOf(key);
        meta.displayName(Lang.c(player, "inv.place.prestige_name",
                DisplayNames.towerPrestige(player, towerType, prestige,
                        cfg.getString(key + ".prestiges." + prestige + ".name"))));
        List<Component> lore = new ArrayList<>(List.of(
                Lang.c(player, "inv.place.damage", yellow(cfg.getString(key + ".prestiges." + prestige + ".damage"))),
                Lang.c(player, "inv.place.reload", yellow(cfg.getString(key + ".prestiges." + prestige + ".reload"))),
                Lang.c(player, "inv.place.range", yellow(cfg.getString(key + ".prestiges." + prestige + ".range"))),
                Lang.c(player, "inv.place.splash", yellow(cfg.getString(key + ".prestiges." + prestige + ".splash"))),
                Component.text(" "),
                Lang.c(player, "inv.place.cost", gold(cfg.getString(key + ".prestiges." + prestige + ".cost"))),
                Component.text(" "),
                Lang.c(player, "inv.place.special")
        ));
        String rawSpecial = cfg.getString(key + ".prestiges." + prestige + ".special");
        lore.addAll(DisplayNames.towerSpecial(player, towerType, "prestiges", prestige, rawSpecial));
        meta.lore(io.github.pako25.towerWars.util.ItemText.plainLore(lore));
        applyMetaStorage(meta, key, 4, prestige);
        item.setItemMeta(meta);
        PdcKeys.Storage.tag(item, plugin, PdcKeys.ACTION_PLACE_TOWER, ownerUuid, getMenuId());
    }

    private static Component yellow(Object value) {
        return Component.text(String.valueOf(value), NamedTextColor.YELLOW);
    }

    private static Component gold(Object value) {
        return Component.text(String.valueOf(value), NamedTextColor.GOLD);
    }

    private void applyMetaStorage(ItemMeta meta, String key, int level, int prestige) {
        PdcKeys.Storage.writeString(meta.getPersistentDataContainer(), plugin, PdcKeys.TOWER_TYPE, key);
        PdcKeys.Storage.writeInt(meta.getPersistentDataContainer(), plugin, PdcKeys.LEVEL, level);
        PdcKeys.Storage.writeInt(meta.getPersistentDataContainer(), plugin, PdcKeys.PRESTIGE, prestige);
    }

    @Override
    public @NotNull Inventory getInventory() {
        return inventory;
    }

    @Override
    public @NotNull UUID getOwnerUuid() {
        return ownerUuid;
    }

    @Override
    public @NotNull JavaPlugin getPlugin() {
        return plugin;
    }

    @Override
    public @NotNull String getMenuId() {
        return PdcKeys.MENU_PLACE_TOWER;
    }

    @Override
    public void onClick(@NotNull MenuClickContext context) {
        if (handleNavigation(context)) return;
        ItemStack item = context.getClickedItem();
        if (item == null) return;
        if (context.isRightClick()) {
            itemRightClick(item);
        } else {
            itemClick(item);
        }
    }

    public void itemClick(@Nullable ItemStack item) {
        if (item == null || item.getType() == Material.BARRIER) return;

        ItemMeta meta = item.getItemMeta();
        if (meta == null) return;
        String storedType = PdcKeys.Storage.readString(meta.getPersistentDataContainer(), plugin, PdcKeys.TOWER_TYPE);
        Integer level = PdcKeys.Storage.readInt(meta.getPersistentDataContainer(), plugin, PdcKeys.LEVEL);
        Integer prestige = PdcKeys.Storage.readInt(meta.getPersistentDataContainer(), plugin, PdcKeys.PRESTIGE);
        if (storedType == null || level == null || prestige == null) return;
        TowerType towerType;
        try {
            towerType = TowerType.valueOf(storedType);
        } catch (IllegalArgumentException e) {
            return;
        }

        boolean success = twPlayer.placeTower(towerType, level, prestige, meta.displayName());
        if (success) {
            inventory.close();
        }
    }

    /**
     * Right-click on a placeable tower entry: instead of placing the tower,
     * give the player a reusable shortcut item. The shortcut is a clone of the
     * menu entry (same material/amount/display name/lore and the same
     * TowerType/Level/Prestige tags) with a hint line appended and the
     * {@link ItemIdentity#TOWER_SHORTCUT} identity written to its PDC.
     *
     * @return true when the shortcut was added to the player's inventory
     */
    public boolean itemRightClick(@Nullable ItemStack item) {
        if (item == null || item.getType() == Material.BARRIER) return false;
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return false;
        String storedType = PdcKeys.Storage.readString(meta.getPersistentDataContainer(), plugin, PdcKeys.TOWER_TYPE);
        if (storedType == null) return false;
        try {
            TowerType.valueOf(storedType);
        } catch (IllegalArgumentException e) {
            return false;
        }

        Player player = twPlayer.getPlayer();
        ItemStack shortcut = item.clone();
        // The menu uses the stack amount to show the level (I/II/III); a
        // shortcut is a single reusable item, so always give exactly one.
        shortcut.setAmount(1);
        ItemMeta shortcutMeta = shortcut.getItemMeta();
        if (shortcutMeta == null) return false;
        List<Component> lore = shortcutMeta.lore();
        lore = lore == null ? new ArrayList<>() : new ArrayList<>(lore);
        lore.add(Component.text(" "));
        lore.add(Lang.c(player, "inv.place.shortcut_hint"));
        shortcutMeta.lore(io.github.pako25.towerWars.util.ItemText.plainLore(lore));
        shortcut.setItemMeta(shortcutMeta);
        ItemIdentity.mark(shortcut, plugin, ItemIdentity.TOWER_SHORTCUT);

        Map<Integer, ItemStack> leftover = player.getInventory().addItem(shortcut);
        if (!leftover.isEmpty()) {
            // Drop nothing on the ground: discard whatever did not fit.
            for (ItemStack remaining : leftover.values()) {
                remaining.setAmount(0);
            }
            player.sendMessage(Lang.c(player, "inv.place.shortcut_inventory_full"));
            return false;
        }
        player.sendMessage(Lang.c(player, "inv.place.shortcut_added"));
        return true;
    }
}
