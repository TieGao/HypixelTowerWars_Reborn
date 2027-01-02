package io.github.pako25.towerWars.player.Inventories;

import io.github.pako25.towerWars.arena.Track;
import io.github.pako25.towerWars.config.CustomConfig;
import io.github.pako25.towerWars.player.TWPlayer;
import io.github.pako25.towerWars.config.Settings;
import io.github.pako25.towerWars.tower.Tower;
import io.github.pako25.towerWars.player.DisplayNames;
import io.github.pako25.towerWars.lang.Lang;
import io.github.pako25.towerWars.presentation.menu.Menu;
import io.github.pako25.towerWars.presentation.menu.MenuClickContext;
import io.github.pako25.towerWars.util.RefundPolicy;
import io.github.pako25.towerWars.util.PdcKeys;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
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
import java.util.UUID;

public class UpgradeTowerInventory implements Menu {

    /** The game runs at 4 ticks per second (see Track#cleanupSoldTower). */
    private static final int TICKS_PER_SECOND = 4;

    private final Inventory inventory;
    private final TWPlayer twPlayer;
    private final FileConfiguration cfg;
    private final JavaPlugin plugin;
    private final Tower tower;
    private final Location location;
    private final UUID ownerUuid;

    public UpgradeTowerInventory(JavaPlugin plugin, TWPlayer twPlayer, Tower tower, Location location) {
        this.twPlayer = twPlayer;
        this.plugin = plugin;
        this.tower = tower;
        this.location = location;
        this.ownerUuid = twPlayer.getPlayer().getUniqueId();
        this.inventory = plugin.getServer().createInventory(this, 27,
                Lang.c(twPlayer.getPlayer(), "inv.upgrade.title"));
        cfg = CustomConfig.getFileConfiguration("towerConfig");
        loadInventory();
    }

    private ItemStack tag(ItemStack item, String action) {
        return PdcKeys.Storage.tag(item, plugin, action, ownerUuid, getMenuId());
    }

    public void loadInventory() {
        Player player = twPlayer.getPlayer();
        String key = tower.getTowerType().name();
        String type = cfg.getString(key + ".type");
        int maxLevel = 3;
        if (type.equals("support")) maxLevel = 2;
        int level = tower.getLevel();
        int prestige = tower.getPrestige();

        ItemStack showRangeItem = new ItemStack(Material.REDSTONE, 1);
        ItemMeta showRangeItemMeta = showRangeItem.getItemMeta();
        showRangeItemMeta.displayName(Lang.c(player, "inv.upgrade.show_range"));
        showRangeItemMeta.lore(io.github.pako25.towerWars.util.ItemText.plainLore(Lang.list(player, "inv.upgrade.show_range_lore")));
        showRangeItem.setItemMeta(showRangeItemMeta);
        tag(showRangeItem, PdcKeys.ACTION_SHOW_RANGE);

        ItemStack statsItem = new ItemStack(Material.PAPER, 1);
        ItemMeta statsItemMeta = statsItem.getItemMeta();
        statsItemMeta.displayName(Lang.c(player, "inv.upgrade.stats"));
        statsItemMeta.lore(io.github.pako25.towerWars.util.ItemText.plainLore(List.of(
                Lang.c(player, "inv.upgrade.shots", tower.getShots()),
                Lang.c(player, "inv.upgrade.damage_dealt", tower.getDamageDealt()),
                Lang.c(player, "inv.upgrade.kills", tower.getKills())
        )));
        statsItem.setItemMeta(statsItemMeta);
        tag(statsItem, PdcKeys.ACTION_TOWER_STATS);

        ItemStack upgradeItem = new ItemStack(Material.EXPERIENCE_BOTTLE, 1);
        ItemMeta upgradeItemMeta = upgradeItem.getItemMeta();
        upgradeItemMeta.displayName(Lang.c(player, "inv.upgrade.level_title",
                DisplayNames.tower(player, tower.getTowerType(), tower.getTowerType().name()),
                intToRoman(level)));
        if (level < maxLevel) {
            int upgradeCost = Tower.getTowerBuyCost(tower.getTowerType(), level + 1, prestige) - Tower.getTowerBuyCost(tower.getTowerType(), level, prestige);
            int newDPS = (int) (cfg.getInt(key + ".levels." + (level + 1) + ".damage") / cfg.getDouble(key + ".levels." + (level + 1) + ".reload"));
            List<Component> lore = new ArrayList<>(List.of(
                    Component.text(" "),
                    Lang.c(player, "inv.upgrade.upgrade_cost", gold(upgradeCost)),
                    Component.text(" "),
                    Lang.c(player, "inv.upgrade.upgrade_damage", yellow(tower.getDamage()), green(cfg.getString(key + ".levels." + (level + 1) + ".damage"))),
                    Lang.c(player, "inv.upgrade.upgrade_reload", yellow(tower.getReload()), green(cfg.getString(key + ".levels." + (level + 1) + ".reload"))),
                    Lang.c(player, "inv.upgrade.upgrade_dps", yellow(tower.getDamage() / tower.getReload()), green(newDPS)),
                    Lang.c(player, "inv.upgrade.upgrade_range", yellow(tower.getRange()), green(cfg.getString(key + ".levels." + (level + 1) + ".range"))),
                    Lang.c(player, "inv.upgrade.upgrade_splash", yellow(tower.getSplash()), green(cfg.getString(key + ".levels." + (level + 1) + ".splash")))
            ));
            String rawSpecial = cfg.getString(key + ".levels." + (level + 1) + ".special");
            if (rawSpecial != null && !rawSpecial.isEmpty()) {
                lore.add(Component.text(" "));
                lore.add(Lang.c(player, "inv.upgrade.special"));
                lore.addAll(DisplayNames.towerSpecial(player, tower.getTowerType(), "levels", level + 1, rawSpecial));
            }
            upgradeItemMeta.lore(io.github.pako25.towerWars.util.ItemText.plainLore(lore));
        } else {
            List<Component> lore = new ArrayList<>(List.of(
                    Component.text(""),
                    Lang.c(player, "inv.upgrade.max_level"),
                    Component.text(" "),
                    Lang.c(player, "inv.upgrade.stat_damage", yellow(tower.getDamage())),
                    Lang.c(player, "inv.upgrade.stat_reload", yellow(tower.getReload())),
                    Lang.c(player, "inv.upgrade.stat_dps", yellow(tower.getDamage() / tower.getReload())),
                    Lang.c(player, "inv.upgrade.stat_range", yellow(tower.getRange())),
                    Lang.c(player, "inv.upgrade.stat_splash", yellow(tower.getSplash()))
            ));
            if (level == maxLevel) {
                //ni prestiga
                String rawSpecial = cfg.getString(key + ".levels." + level + ".special");
                if (rawSpecial != null && !rawSpecial.isEmpty()) {
                    lore.add(Component.text(" "));
                    lore.add(Lang.c(player, "inv.upgrade.special"));
                    lore.addAll(DisplayNames.towerSpecial(player, tower.getTowerType(), "levels", level, rawSpecial));
                }
                upgradeItemMeta.lore(io.github.pako25.towerWars.util.ItemText.plainLore(lore));
            } else {
                //prestige zakupljen
                String rawSpecial = cfg.getString(key + ".prestiges." + prestige + ".special");
                if (rawSpecial != null && !rawSpecial.isEmpty()) {
                    lore.add(Component.text(" "));
                    lore.add(Lang.c(player, "inv.upgrade.special"));
                    lore.addAll(DisplayNames.towerSpecial(player, tower.getTowerType(), "prestiges", prestige, rawSpecial));
                }
                upgradeItemMeta.lore(io.github.pako25.towerWars.util.ItemText.plainLore(lore));
            }
        }
        upgradeItem.setItemMeta(upgradeItemMeta);
        tag(upgradeItem, PdcKeys.ACTION_UPGRADE);

        ItemStack sellItem = new ItemStack(Material.EMERALD, 1);
        ItemMeta sellItemMeta = sellItem.getItemMeta();
        sellItemMeta.displayName(Lang.c(player, "inv.upgrade.sell"));
        sellItemMeta.lore(io.github.pako25.towerWars.util.ItemText.plainLore(buildSellLore(player)));
        sellItem.setItemMeta(sellItemMeta);
        tag(sellItem, PdcKeys.ACTION_SELL);

        ItemStack replaceItem = new ItemStack(Material.CRAFTING_TABLE, 1);
        ItemMeta replaceItemMeta = replaceItem.getItemMeta();
        replaceItemMeta.displayName(Lang.c(player, "inv.upgrade.replace"));
        replaceItemMeta.lore(io.github.pako25.towerWars.util.ItemText.plainLore(List.of(
                Lang.c(player, "inv.upgrade.replace_lore")
        )));
        replaceItem.setItemMeta(replaceItemMeta);
        tag(replaceItem, PdcKeys.ACTION_REPLACE);

        inventory.setItem(9, showRangeItem);
        inventory.setItem(10, statsItem);
        inventory.setItem(13, upgradeItem);
        inventory.setItem(16, sellItem);
        inventory.setItem(17, replaceItem);

        if (level >= maxLevel && type.equals("normal") && prestige == 0) {
            Material prestige1ItemMaterial = Material.valueOf(cfg.getString(key + ".prestiges.1.shop_material"));
            ItemStack prestige1Item = new ItemStack(prestige1ItemMaterial, 1);
            ItemMeta prestige1ItemMeta = prestige1Item.getItemMeta();
            prestige1ItemMeta.displayName(Lang.c(player, "inv.upgrade.prestige_name",
                    DisplayNames.towerPrestige(player, tower.getTowerType(), 1,
                            cfg.getString(key + ".prestiges.1.name"))));
            int upgradeCost1 = cfg.getInt(key + ".prestiges.1.cost") - Tower.getTowerBuyCost(tower.getTowerType(), 3, 0);
            int newDPS1 = (int) (cfg.getInt(key + ".prestiges.1.damage") / cfg.getDouble(key + ".prestiges.1.reload"));
            List<Component> lore1 = new ArrayList<>();
            lore1.add(Component.text(" "));
            lore1.addAll(Lang.list(player, "inv.upgrade.prestige_only_one"));
            lore1.add(Component.text(" "));
            lore1.add(Lang.c(player, "inv.upgrade.upgrade_cost", gold(upgradeCost1)));
            lore1.add(Component.text(" "));
            lore1.add(Lang.c(player, "inv.upgrade.upgrade_damage", yellow(tower.getDamage()), green(cfg.getString(key + ".prestiges.1.damage"))));
            lore1.add(Lang.c(player, "inv.upgrade.upgrade_reload", yellow(tower.getReload()), green(cfg.getString(key + ".prestiges.1.reload"))));
            lore1.add(Lang.c(player, "inv.upgrade.upgrade_dps", yellow(tower.getDamage() / tower.getReload()), green(newDPS1)));
            lore1.add(Lang.c(player, "inv.upgrade.upgrade_range", yellow(tower.getRange()), green(cfg.getString(key + ".prestiges.1.range"))));
            lore1.add(Lang.c(player, "inv.upgrade.upgrade_splash", yellow(tower.getSplash()), green(cfg.getString(key + ".prestiges.1.splash"))));
            String rawSpecial1 = cfg.getString(key + ".prestiges.1.special");
            if (rawSpecial1 != null && !rawSpecial1.isEmpty()) {
                lore1.add(Component.text(" "));
                lore1.add(Lang.c(player, "inv.upgrade.special"));
                lore1.addAll(DisplayNames.towerSpecial(player, tower.getTowerType(), "prestiges", 1, rawSpecial1));
            }
            prestige1ItemMeta.lore(io.github.pako25.towerWars.util.ItemText.plainLore(lore1));
            prestige1Item.setItemMeta(prestige1ItemMeta);
            tagPrestige(prestige1Item, 1);

            Material prestige2ItemMaterial = Material.valueOf(cfg.getString(key + ".prestiges.2.shop_material"));
            ItemStack prestige2Item = new ItemStack(prestige2ItemMaterial, 1);
            ItemMeta prestige2ItemMeta = prestige2Item.getItemMeta();
            prestige2ItemMeta.displayName(Lang.c(player, "inv.upgrade.prestige_name",
                    DisplayNames.towerPrestige(player, tower.getTowerType(), 2,
                            cfg.getString(key + ".prestiges.2.name"))));
            int upgradeCost2 = cfg.getInt(key + ".prestiges.2.cost") - Tower.getTowerBuyCost(tower.getTowerType(), 3, 0);
            int newDPS2 = (int) (cfg.getInt(key + ".prestiges.2.damage") / cfg.getDouble(key + ".prestiges.2.reload"));
            List<Component> lore2 = new ArrayList<>();
            lore2.add(Component.text(" "));
            lore2.addAll(Lang.list(player, "inv.upgrade.prestige_only_one"));
            lore2.add(Component.text(" "));
            lore2.add(Lang.c(player, "inv.upgrade.upgrade_cost", gold(upgradeCost2)));
            lore2.add(Component.text(" "));
            lore2.add(Lang.c(player, "inv.upgrade.upgrade_damage", yellow(tower.getDamage()), green(cfg.getString(key + ".prestiges.2.damage"))));
            lore2.add(Lang.c(player, "inv.upgrade.upgrade_reload", yellow(tower.getReload()), green(cfg.getString(key + ".prestiges.2.reload"))));
            lore2.add(Lang.c(player, "inv.upgrade.upgrade_dps", yellow(tower.getDamage() / tower.getReload()), green(newDPS2)));
            lore2.add(Lang.c(player, "inv.upgrade.upgrade_range", yellow(tower.getRange()), green(cfg.getString(key + ".prestiges.2.range"))));
            lore2.add(Lang.c(player, "inv.upgrade.upgrade_splash", yellow(tower.getSplash()), green(cfg.getString(key + ".prestiges.2.splash"))));
            String rawSpecial2 = cfg.getString(key + ".prestiges.2.special");
            if (rawSpecial2 != null && !rawSpecial2.isEmpty()) {
                lore2.add(Component.text(" "));
                lore2.add(Lang.c(player, "inv.upgrade.special"));
                lore2.addAll(DisplayNames.towerSpecial(player, tower.getTowerType(), "prestiges", 2, rawSpecial2));
            }
            prestige2ItemMeta.lore(io.github.pako25.towerWars.util.ItemText.plainLore(lore2));
            prestige2Item.setItemMeta(prestige2ItemMeta);
            tagPrestige(prestige2Item, 2);

            inventory.setItem(21, prestige1Item);
            inventory.setItem(23, prestige2Item);
        }
    }

    private void tagPrestige(ItemStack item, int tier) {
        tag(item, PdcKeys.ACTION_PRESTIGE);
        PdcKeys.Storage.writeItemInt(item, plugin, PdcKeys.PRESTIGE_TIER, tier);
        PdcKeys.Storage.writeItemInt(item, plugin, PdcKeys.PRESTIGE, tier);
    }

    /**
     * Sell-tower lore: the amount shown is the refund the player will actually
     * receive right now, computed with {@link RefundPolicy} exactly like
     * {@code Track#cleanupSoldTower}. It also tells the player whether the
     * tower is still inside the full-price window and how many full-price
     * sales are left this game.
     */
    private List<Component> buildSellLore(Player player) {
        boolean fullPriceEnabled = Settings.getBoolean("economy.sell_full_price_enabled");
        int windowSeconds = Settings.getInt("economy.sell_full_price_window_seconds");
        int maxUses = Settings.getInt("economy.sell_full_price_uses_per_game");
        double refundRatio = Settings.getDouble("economy.sell_refund_ratio");

        int used = 0;
        boolean fullPrice = false;
        boolean windowExpired = false;
        Track track = twPlayer.getTrack();
        if (track != null && track.getGame() != null) {
            used = track.getFullPriceSalesUsed();
            int nowTick = track.getGame().getTickCounter();
            fullPrice = RefundPolicy.canFullPrice(fullPriceEnabled, tower.getPlacedTick(), nowTick,
                    windowSeconds, TICKS_PER_SECOND, used, maxUses);
            windowExpired = !RefundPolicy.withinWindow(tower.getPlacedTick(), nowTick,
                    windowSeconds, TICKS_PER_SECOND);
        }
        int refund = RefundPolicy.refund(tower.getCost(), fullPrice, refundRatio);

        List<Component> lore = new ArrayList<>();
        lore.add(Lang.c(player, "inv.upgrade.sell_lore", yellow(refund)));
        if (fullPriceEnabled) {
            int remaining = Math.max(0, maxUses - used);
            if (fullPrice) {
                lore.add(Lang.c(player, "inv.upgrade.sell_full_price_active"));
                lore.add(Lang.c(player, "inv.upgrade.sell_full_price_remaining", yellow(remaining)));
            } else if (used >= maxUses) {
                lore.add(Lang.c(player, "inv.upgrade.sell_no_uses_left"));
            } else if (windowExpired) {
                lore.add(Lang.c(player, "inv.upgrade.sell_window_expired"));
                lore.add(Lang.c(player, "inv.upgrade.sell_full_price_remaining", yellow(remaining)));
            }
        }
        return lore;
    }

    private static Component yellow(Object value) {
        return Component.text(String.valueOf(value), NamedTextColor.YELLOW);
    }

    private static Component gold(Object value) {
        return Component.text(String.valueOf(value), NamedTextColor.GOLD);
    }

    private static Component green(Object value) {
        return Component.text(String.valueOf(value), NamedTextColor.GREEN);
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
        return PdcKeys.MENU_UPGRADE_TOWER;
    }

    @Override
    public void onClick(@NotNull MenuClickContext context) {
        itemClick(context.getClickedItem());
    }

    public void itemClick(@Nullable ItemStack item) {
        if (item == null || item.getType() == Material.AIR) return;
        // Every click re-validates the tower instance: a second player may
        // have sold/replaced it while this menu was open.
        Track track = twPlayer.getTrack();
        if (!twPlayer.isInGame() || track == null || !track.isTowerActive(tower)) {
            inventory.close();
            return;
        }
        String key = tower.getTowerType().name();
        String type = cfg.getString(key + ".type");

        String action = PdcKeys.Storage.readAction(item, plugin);
        if (action == null) action = legacyActionFor(item.getType(), key);
        if (action == null) return;

        switch (action) {
            case PdcKeys.ACTION_SHOW_RANGE -> tower.showRange();
            case PdcKeys.ACTION_SELL -> {
                // Cancellable API event fires inside sellBy(); a cancelled sale
                // keeps the tower, the refund and this menu untouched.
                if (tower.sellBy(twPlayer)) inventory.close();
            }
            case PdcKeys.ACTION_REPLACE -> {
                if (tower.sellBy(twPlayer)) {
                    inventory.close();
                    twPlayer.openPlaceTowerInventory(tower.getLocation());
                }
            }
            case PdcKeys.ACTION_TOWER_STATS -> {
                // Read-only stats display.
            }
            case PdcKeys.ACTION_UPGRADE -> {
                int maxLevel = type.equals("support") ? 2 : 3;
                if (tower.getLevel() < maxLevel) {
                    handleResult(tower.upgradeBy(twPlayer), true);
                }
            }
            case PdcKeys.ACTION_PRESTIGE -> {
                if (!type.equals("normal") || tower.getLevel() != 3 || tower.getPrestige() != 0) return;
                Integer tier = PdcKeys.Storage.readItemInt(item, plugin, PdcKeys.PRESTIGE_TIER);
                if (tier == null) tier = PdcKeys.Storage.readItemInt(item, plugin, PdcKeys.PRESTIGE);
                if (tier == null) tier = legacyPrestigeTier(item.getType(), key);
                if (tier == null || (tier != 1 && tier != 2)) return;
                tryPrestige(tier);
            }
            default -> {
            }
        }
    }

    /** Material-based fallback for untagged items left over from older versions. */
    private String legacyActionFor(Material material, String key) {
        return switch (material) {
            case REDSTONE -> PdcKeys.ACTION_SHOW_RANGE;
            case PAPER -> PdcKeys.ACTION_TOWER_STATS;
            case EXPERIENCE_BOTTLE -> PdcKeys.ACTION_UPGRADE;
            case EMERALD -> PdcKeys.ACTION_SELL;
            case CRAFTING_TABLE -> PdcKeys.ACTION_REPLACE;
            default -> {
                if (cfg.getString(key + ".type").equals("normal")
                        && tower.getLevel() == 3 && tower.getPrestige() == 0) {
                    Material prestige1 = Material.valueOf(cfg.getString(key + ".prestiges.1.shop_material"));
                    Material prestige2 = Material.valueOf(cfg.getString(key + ".prestiges.2.shop_material"));
                    if (material == prestige1 || material == prestige2) yield PdcKeys.ACTION_PRESTIGE;
                }
                yield null;
            }
        };
    }

    private Integer legacyPrestigeTier(Material material, String key) {
        if (material == Material.valueOf(cfg.getString(key + ".prestiges.1.shop_material"))) return 1;
        if (material == Material.valueOf(cfg.getString(key + ".prestiges.2.shop_material"))) return 2;
        return null;
    }

    private void tryPrestige(int prestige) {
        if (tower.getLevel() != 3 || tower.getPrestige() != 0) return;
        // Prestige failure keeps the historical behaviour of closing the menu
        // after the automatic refund; cancellation keeps it open.
        handleResult(tower.prestigeBy(twPlayer, prestige), false);
    }

    /**
     * Applies the common outcome handling of a player-paid tower action.
     * CANCELLED never closes the menu and never changes state; NOT_ENOUGH_GOLD
     * shows the existing message and closes it.
     */
    private void handleResult(Tower.TowerActionResult result, boolean reopenOnFailure) {
        switch (result) {
            case SUCCESS -> reopen();
            case NOT_ENOUGH_GOLD -> notEnoughCoins();
            case CANCELLED -> {
                // A third-party plugin cancelled the event: keep the menu open.
            }
            case FAILED -> {
                if (reopenOnFailure) reopen();
                else inventory.close();
            }
            case NOT_ACTIVE -> inventory.close();
        }
    }

    private void reopen() {
        inventory.close();
        Track track = twPlayer.getTrack();
        if (track != null && track.getTowers().get(location) != null) {
            twPlayer.openTowerMenu(location);
        }
    }

    private void notEnoughCoins() {
        inventory.close();
        twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "inv.upgrade.not_enough_gold"));
    }

    private String intToRoman(int i) {
        if (i == 1) return "I";
        if (i == 2) return "II";
        if (i == 3) return "III";
        if (i == 4) return "IV";
        return "";
    }
}
