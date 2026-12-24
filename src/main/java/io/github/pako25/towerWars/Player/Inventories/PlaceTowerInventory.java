package io.github.pako25.towerWars.Player.Inventories;

import io.github.pako25.towerWars.config.CustomConfig;
import io.github.pako25.towerWars.Player.TWPlayer;
import io.github.pako25.towerWars.Tower.TowerType;
import io.github.pako25.towerWars.Player.DisplayNames;
import io.github.pako25.towerWars.lang.Lang;
import io.github.pako25.towerWars.util.ItemIdentity;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class PlaceTowerInventory implements InventoryHolder {

    private final Inventory inventory;
    private final TWPlayer twPlayer;
    private final JavaPlugin plugin;

    public PlaceTowerInventory(JavaPlugin plugin, TWPlayer twPlayer) {
        this.twPlayer = twPlayer;
        this.plugin = plugin;
        this.inventory = plugin.getServer().createInventory(this, 54,
                Lang.c(twPlayer.getPlayer(), "inv.place.title"));
    }

    public void loadInventory() {
        // Read the live config object on every open: CustomConfig.setup()
        // replaces its FileConfiguration instance on reload, so caching this in
        // the inventory would keep showing stale prices after /config reload.
        FileConfiguration cfg = CustomConfig.getFileConfiguration("towerConfig");
        int i = 0;
        for (String key : cfg.getKeys(false)) {
            String type = cfg.getString(key + ".type");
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

                inventory.setItem(i, level1Item);
                inventory.setItem(i + 9, level2Item);
                inventory.setItem(i + 18, level3Item);
                inventory.setItem(i + 36, prestige1Item);
                inventory.setItem(i + 45, prestige2Item);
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

                inventory.setItem(i, level1Item);
                inventory.setItem(i + 9, level2Item);
            }
            i++;
        }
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
        meta.lore(lore);
        applyMetaStorage(meta, key, level, 0);
        item.setItemMeta(meta);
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
        meta.lore(lore);
        applyMetaStorage(meta, key, 4, prestige);
        item.setItemMeta(meta);
    }

    private static Component yellow(Object value) {
        return Component.text(String.valueOf(value), NamedTextColor.YELLOW);
    }

    private static Component gold(Object value) {
        return Component.text(String.valueOf(value), NamedTextColor.GOLD);
    }

    private void applyMetaStorage(ItemMeta meta, String key, int level, int prestige) {
        meta.getPersistentDataContainer().set(new NamespacedKey(plugin, "TowerType"), PersistentDataType.STRING, key);
        meta.getPersistentDataContainer().set(new NamespacedKey(plugin, "Level"), PersistentDataType.INTEGER, level);
        meta.getPersistentDataContainer().set(new NamespacedKey(plugin, "Prestige"), PersistentDataType.INTEGER, prestige);
    }

    @Override
    public @NotNull Inventory getInventory() {
        return inventory;
    }

    public void itemClick(ItemStack item) {
        if (item.getType() == Material.BARRIER) return;

        ItemMeta meta = item.getItemMeta();
        TowerType towerType = TowerType.valueOf(meta.getPersistentDataContainer().get(new NamespacedKey(plugin, "TowerType"), PersistentDataType.STRING));
        int level = meta.getPersistentDataContainer().get(new NamespacedKey(plugin, "Level"), PersistentDataType.INTEGER);
        int prestige = meta.getPersistentDataContainer().get(new NamespacedKey(plugin, "Prestige"), PersistentDataType.INTEGER);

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
    public boolean itemRightClick(ItemStack item) {
        if (item == null || item.getType() == Material.BARRIER) return false;
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return false;
        String storedType = meta.getPersistentDataContainer().get(new NamespacedKey(plugin, "TowerType"), PersistentDataType.STRING);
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
        shortcutMeta.lore(lore);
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
