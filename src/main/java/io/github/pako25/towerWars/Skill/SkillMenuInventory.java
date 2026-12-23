package io.github.pako25.towerWars.Skill;

import io.github.pako25.towerWars.Player.TWPlayer;
import io.github.pako25.towerWars.lang.Lang;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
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

/**
 * Chest GUI for choosing one of the five player skills. Only opened outside a
 * game; the click handler re-checks that rule before changing the selection.
 */
public class SkillMenuInventory implements InventoryHolder {

    private static final int[] SLOTS = {10, 11, 12, 13, 14};

    private final Inventory inventory;
    private final TWPlayer twPlayer;
    private final JavaPlugin plugin;

    public SkillMenuInventory(JavaPlugin plugin, TWPlayer twPlayer) {
        this.plugin = plugin;
        this.twPlayer = twPlayer;
        this.inventory = plugin.getServer().createInventory(this, 27,
                Lang.c(twPlayer.getPlayer(), "skill.menu.title"));
        loadInventory();
    }

    public void loadInventory() {
        inventory.clear();
        Player player = twPlayer.getPlayer();
        SkillManager manager = SkillManager.getInstance();
        SkillType selected = manager.getActiveSkill(twPlayer);
        SkillType[] skills = SkillType.values();
        for (int i = 0; i < skills.length && i < SLOTS.length; i++) {
            SkillType skill = skills[i];
            ItemStack item = new ItemStack(iconFor(skill), 1);
            ItemMeta meta = item.getItemMeta();
            if (meta != null) {
                meta.displayName(Lang.c(player, skill.nameKey()));
                List<Component> lore = new ArrayList<>();
                lore.add(Lang.c(player, skill.descriptionKey()));
                lore.add(Component.empty());
                lore.add(Lang.c(player, "skill.menu.cooldown", manager.getCooldownSeconds(skill)));
                if (skill == selected) {
                    lore.add(Lang.c(player, "skill.menu.selected"));
                }
                if (!manager.isEnabled(skill)) {
                    lore.add(Lang.c(player, "skill.menu.disabled"));
                } else if (skill != selected) {
                    lore.add(Lang.c(player, "skill.menu.click_select"));
                }
                meta.lore(lore);
                meta.getPersistentDataContainer().set(new NamespacedKey(plugin, "SkillType"),
                        PersistentDataType.STRING, skill.name());
                item.setItemMeta(meta);
            }
            inventory.setItem(SLOTS[i], item);
        }
    }

    private static Material iconFor(SkillType skill) {
        return switch (skill) {
            case FIREBALL -> Material.FIRE_CHARGE;
            case FREEZE -> Material.PACKED_ICE;
            case NUKE -> Material.TNT;
            case COSMIC_ANOMALY -> Material.ENDER_EYE;
            case OVERCHARGE -> Material.REDSTONE_TORCH;
        };
    }

    public void itemClick(ItemStack clicked) {
        if (clicked == null || clicked.getItemMeta() == null) return;
        String raw = clicked.getItemMeta().getPersistentDataContainer()
                .get(new NamespacedKey(plugin, "SkillType"), PersistentDataType.STRING);
        SkillType skill = SkillType.fromString(raw);
        if (skill == null) return;

        boolean changed = SkillManager.getInstance().selectSkill(twPlayer, skill);
        if (changed) {
            loadInventory();
        } else if (twPlayer.isInGame()) {
            twPlayer.getPlayer().closeInventory();
        }
    }

    @Override
    public @NotNull Inventory getInventory() {
        return inventory;
    }
}
