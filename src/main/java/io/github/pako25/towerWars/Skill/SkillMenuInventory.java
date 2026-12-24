package io.github.pako25.towerWars.Skill;

import io.github.pako25.towerWars.Player.TWPlayer;
import io.github.pako25.towerWars.lang.Lang;
import io.github.pako25.towerWars.presentation.menu.MenuClickContext;
import io.github.pako25.towerWars.presentation.menu.PaginatedMenu;
import io.github.pako25.towerWars.util.PdcKeys;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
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

/**
 * Paginated chest GUI for choosing one of the player skills. Only opened
 * outside a game; the click handler re-checks that rule before changing the
 * selection. Skills are placed dynamically into the 45 content slots, so any
 * number of skills (including a sixth) renders without truncation.
 */
public class SkillMenuInventory extends PaginatedMenu {

    private final Inventory inventory;
    private final TWPlayer twPlayer;
    private final JavaPlugin plugin;
    private final UUID ownerUuid;

    public SkillMenuInventory(JavaPlugin plugin, TWPlayer twPlayer) {
        this.plugin = plugin;
        this.twPlayer = twPlayer;
        this.ownerUuid = twPlayer.getPlayer().getUniqueId();
        this.inventory = plugin.getServer().createInventory(this, INVENTORY_SIZE,
                Lang.c(twPlayer.getPlayer(), "skill.menu.title"));
        loadInventory();
    }

    @Override
    public void loadInventory() {
        Player player = twPlayer.getPlayer();
        SkillManager manager = twPlayer.getSkillManager();
        SkillType selected = manager.getActiveSkill(twPlayer);
        SkillType[] skills = SkillType.values();
        List<ItemStack> entries = new ArrayList<>();

        for (SkillType skill : skills) {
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
                PdcKeys.Storage.writeString(meta.getPersistentDataContainer(), plugin,
                        PdcKeys.SKILL_TYPE, skill.name());
                item.setItemMeta(meta);
            }
            PdcKeys.Storage.tag(item, plugin, PdcKeys.ACTION_SKILL_SELECT, ownerUuid, getMenuId());
            entries.add(item);
        }
        renderContent(entries);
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
        return PdcKeys.MENU_SKILL;
    }

    @Override
    public void onClick(@NotNull MenuClickContext context) {
        if (handleNavigation(context)) return;
        itemClick(context.getClickedItem());
    }

    public void itemClick(@Nullable ItemStack clicked) {
        if (clicked == null || clicked.getItemMeta() == null) return;
        String raw = PdcKeys.Storage.readItemString(clicked, plugin, PdcKeys.SKILL_TYPE);
        SkillType skill = SkillType.fromString(raw);
        if (skill == null) return;

        boolean changed = twPlayer.getSkillManager().selectSkill(twPlayer, skill);
        if (changed) {
            loadInventory();
        } else if (twPlayer.isInGame()) {
            twPlayer.getPlayer().closeInventory();
        }
    }
}
