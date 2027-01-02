package io.github.pako25.towerWars.player.Inventories;

import io.github.pako25.towerWars.arena.MobData.MobState;
import io.github.pako25.towerWars.arena.MobData.MobStates;
import io.github.pako25.towerWars.arena.MobType;
import io.github.pako25.towerWars.config.CustomConfig;
import io.github.pako25.towerWars.game.AutoSummonManager;
import io.github.pako25.towerWars.player.TWPlayer;
import io.github.pako25.towerWars.player.DisplayNames;
import io.github.pako25.towerWars.lang.Lang;
import io.github.pako25.towerWars.presentation.menu.MenuClickContext;
import io.github.pako25.towerWars.presentation.menu.PaginatedMenu;
import io.github.pako25.towerWars.util.PdcKeys;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.attribute.Attribute;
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

/** Paginated mob shop; left-click summons, right-click toggles auto-summon. */
public class SummonMobInventory extends PaginatedMenu {

    private final Inventory inventory;
    private final TWPlayer twPlayer;
    private final FileConfiguration cfg;
    private final JavaPlugin plugin;
    private final AutoSummonManager autoSummonManager;
    private final UUID ownerUuid;

    public SummonMobInventory(JavaPlugin plugin, TWPlayer twPlayer, AutoSummonManager autoSummonManager) {
        this.twPlayer = twPlayer;
        this.plugin = plugin;
        this.autoSummonManager = autoSummonManager;
        this.ownerUuid = twPlayer.getPlayer().getUniqueId();
        this.inventory = plugin.getServer().createInventory(this, INVENTORY_SIZE,
                Lang.c(twPlayer.getPlayer(), "inv.summon.title"));
        cfg = CustomConfig.getFileConfiguration("mobConfig");
        loadInventory();
    }

    @Override
    public synchronized void loadInventory() {
        Player player = twPlayer.getPlayer();
        if (twPlayer.getTrack() == null || cfg == null) return;
        MobStates mobStates = twPlayer.getTrack().getMobStates();
        MobType autoSummonType = autoSummonManager.getAutoSummonType(player);
        List<ItemStack> entries = new ArrayList<>();

        for (MobType key : MobType.values()) {
            MobState mobState = mobStates.getMobState(key);
            if (!mobState.isSummonable()) continue;

            boolean disabled = false;
            if (mobState.isAdvanced()) continue;
            if (mobState.getIncomeToUnlock() > twPlayer.getIncome()) disabled = true;

            if (mobState.getIncomeToPrestige() < twPlayer.getIncome()) { //naredi advanced form če ma dovolj incoma
                mobState = mobStates.getMobState(mobState.getAdvancedForm());
            }

            boolean infiniteStock = mobState.getMobType() == MobType.DEATH_RIDER;
            if (!infiniteStock && twPlayer.getStock() < 1) disabled = true;

            Material material = mobState.getMaterial();
            if (disabled) material = Material.BARRIER;

            int stackSize = 1;
            if (!disabled) {
                stackSize = infiniteStock ? 1 : Math.max(1, Math.min(twPlayer.getStock(), material.getMaxStackSize()));
            }
            ItemStack item = new ItemStack(material, stackSize);
            ItemMeta meta = item.getItemMeta();

            if (meta != null) {
                meta.removeAttributeModifier(Attribute.ARMOR);
                meta.removeAttributeModifier(Attribute.ARMOR_TOUGHNESS);

                meta.displayName(Lang.c(player, "inv.summon.mob_name",
                        DisplayNames.mob(player, mobState.getMobType(), mobState.getName()),
                        Component.text(mobState.getIncomeEvolutionText(twPlayer.getIncome()), NamedTextColor.AQUA)));

                List<Component> lore = new ArrayList<>(List.of(
                        Lang.c(player, "inv.summon.cost", yellow(mobState.getCost(twPlayer.getIncome()))),
                        Lang.c(player, "inv.summon.health", yellow(mobState.getHealth())),
                        Lang.c(player, "inv.summon.speed", yellow(mobState.getSpeed())),
                        Lang.c(player, "inv.summon.income", yellow(mobState.getIncome(twPlayer.getIncome())))
                ));

                List<Component> skillLore = DisplayNames.mobSkill(player, mobState.getMobType());
                if (!skillLore.isEmpty()) {
                    lore.add(Component.text(" "));
                    lore.add(Lang.c(player, "inv.summon.skill"));
                    lore.addAll(skillLore);
                }

                if (mobState.isAdvanced()) {
                    int incomeForNextEvolutionByIncome = mobState.getIncomeForNextEvolutionByIncome(twPlayer.getIncome());
                    lore.add(Component.text(" "));
                    if (incomeForNextEvolutionByIncome == 0) {
                        lore.add(Lang.c(player, "inv.summon.max_evolution"));
                    } else {
                        lore.add(Lang.c(player, "inv.summon.next_evolution", yellow(incomeForNextEvolutionByIncome)));
                    }
                    lore.add(Component.text(" "));
                    Component stockValue = infiniteStock
                            ? Lang.c(player, "inv.summon.infinite")
                            : gold(twPlayer.getStock());
                    lore.add(Lang.c(player, "inv.summon.stock", stockValue));
                    lore.add(Lang.c(player, "inv.summon.summoned", gold(mobState.getSummonCount())));
                    lore.add(Lang.c(player, "inv.summon.bonus_header"));
                    for (Component line : mobState.getSummonedBonusLines(player)) {
                        lore.add(Component.text("  ").append(line));
                    }
                }

                // Auto-summon is keyed on the base type, so the toggle and
                // indicator stay correct while the shop shows the evolved form.
                lore.add(Component.text(" "));
                lore.add(Lang.c(player, autoSummonType == key ? "inv.summon.auto_on" : "inv.summon.auto_off"));
                if (autoSummonType != key) lore.add(Lang.c(player, "inv.summon.auto_hint"));

                if (!disabled) {
                    PdcKeys.Storage.writeString(meta.getPersistentDataContainer(), plugin,
                            PdcKeys.MOB_TYPE, mobState.getMobType().name());
                }
                meta.lore(io.github.pako25.towerWars.util.ItemText.plainLore(lore));
                item.setItemMeta(meta);
            }

            if (!disabled) {
                PdcKeys.Storage.tag(item, plugin, PdcKeys.ACTION_SUMMON_MOB, ownerUuid, getMenuId());
            }
            entries.add(item);
        }
        renderContent(entries);
    }

    private static Component yellow(Object value) {
        return Component.text(String.valueOf(value), NamedTextColor.YELLOW);
    }

    private static Component gold(Object value) {
        return Component.text(String.valueOf(value), NamedTextColor.GOLD);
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
        return PdcKeys.MENU_SUMMON_MOB;
    }

    @Override
    public void onClick(@NotNull MenuClickContext context) {
        if (handleNavigation(context)) return;
        String raw = PdcKeys.Storage.readItemString(context.getClickedItem(), plugin, PdcKeys.MOB_TYPE);
        if (raw == null || raw.isEmpty()) return;
        MobType mobType;
        try {
            mobType = MobType.valueOf(raw);
        } catch (IllegalArgumentException e) {
            return;
        }
        if (context.isRightClick()) {
            itemRightClick(mobType);
        } else {
            itemClick(mobType);
        }
    }

    public void itemClick(@Nullable MobType mobType) {
        if (mobType == null) return;
        MobState state = twPlayer.getTrack() == null ? null : twPlayer.getTrack().getMobStates().getMobState(mobType);
        if (state == null) return;
        TWPlayer.SummonResult result = twPlayer.summonMobResult(mobType,
                state.getCost(twPlayer.getIncome()), state.getIncome(twPlayer.getIncome()), true);
        switch (result) {
            case SUCCESS -> loadInventory();
            // The protection message is already sent by the domain service.
            case PROTECTED, NOT_IN_GAME, CANCELLED -> {
            }
            case NOT_ENOUGH_GOLD -> twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "inv.summon.not_enough_gold"));
            case NO_STOCK -> twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "inv.summon.not_enough_stock"));
            case NOT_UNLOCKED -> twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "inv.summon.not_unlocked"));
        }
    }

    /**
     * Right-click on a summon-menu icon: toggle auto-summon for that base
     * monster type. The feedback ("enabled"/"disabled"/why not) is sent by
     * {@link AutoSummonManager}; reloading refreshes the ON/OFF lore.
     */
    public void itemRightClick(@Nullable MobType mobType) {
        if (mobType == null) return;
        autoSummonManager.toggle(twPlayer.getPlayer(), mobType);
        loadInventory();
    }
}
