package io.github.pako25.towerWars.Player.Inventories;

import io.github.pako25.towerWars.Arena.MobData.MobState;
import io.github.pako25.towerWars.Arena.MobData.MobStates;
import io.github.pako25.towerWars.Arena.MobType;
import io.github.pako25.towerWars.CustomConfig;
import io.github.pako25.towerWars.GameManagment.AutoSummonManager;
import io.github.pako25.towerWars.GameManagment.Game;
import io.github.pako25.towerWars.Player.TWPlayer;
import io.github.pako25.towerWars.lang.DisplayNames;
import io.github.pako25.towerWars.lang.Lang;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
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

public class SummonMobInventory implements InventoryHolder {

    private final Inventory inventory;
    private final TWPlayer twPlayer;
    private final FileConfiguration cfg;
    private final JavaPlugin plugin;

    public SummonMobInventory(JavaPlugin plugin, TWPlayer twPlayer) {
        this.twPlayer = twPlayer;
        this.plugin = plugin;
        this.inventory = plugin.getServer().createInventory(this, 45,
                Lang.c(twPlayer.getPlayer(), "inv.summon.title"));
        cfg = CustomConfig.getFileConfiguration("mobConfig");
        loadInventory();
    }

    public synchronized void loadInventory() {
        Player player = twPlayer.getPlayer();
        MobStates mobStates = twPlayer.getTrack().getMobStates();
        MobType autoSummonType = AutoSummonManager.getInstance().getAutoSummonType(player);
        int i = 0;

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

                if (!disabled)
                    meta.getPersistentDataContainer().set(new NamespacedKey(plugin, "MobType"), PersistentDataType.STRING, mobState.getMobType().name());

                meta.lore(lore);
                item.setItemMeta(meta);
            }

            inventory.setItem(i, item);
            i++;
        }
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

    public void itemClick(MobType mobType) {
        boolean success = twPlayer.summonMob(mobType, twPlayer.getTrack().getMobStates().getMobState(mobType).getCost(twPlayer.getIncome()), twPlayer.getTrack().getMobStates().getMobState(mobType).getIncome(twPlayer.getIncome()));
        if (success) {
            loadInventory();
        } else {
            // TWPlayer#summonMob already sends the summon-protection message;
            // do not follow it up with a misleading "Not enough gold!".
            Game game = twPlayer.getGame();
            if (game != null && game.isSummonProtected()) return;
            twPlayer.getPlayer().sendMessage(Lang.c(twPlayer.getPlayer(), "inv.summon.not_enough_gold"));
        }
    }

    /**
     * Right-click on a summon-menu icon: toggle auto-summon for that base
     * monster type. The feedback ("enabled"/"disabled"/why not) is sent by
     * {@link AutoSummonManager}; reloading refreshes the ON/OFF lore.
     */
    public void itemRightClick(MobType mobType) {
        AutoSummonManager.getInstance().toggle(twPlayer.getPlayer(), mobType);
        loadInventory();
    }
}
