package io.github.pako25.towerWars.Skill;

import io.github.pako25.towerWars.Player.TWPlayer;
import io.github.pako25.towerWars.application.skill.SkillItemService;
import io.github.pako25.towerWars.application.skill.SkillLoreBuilder;
import io.github.pako25.towerWars.application.skill.SkillLoreBuilder.MenuEntry;
import io.github.pako25.towerWars.domain.skill.SkillRegistry;
import io.github.pako25.towerWars.lang.Lang;
import io.github.pako25.towerWars.presentation.menu.MenuClickContext;
import io.github.pako25.towerWars.presentation.menu.PaginatedMenu;
import io.github.pako25.towerWars.presentation.menu.Pagination;
import io.github.pako25.towerWars.util.PdcKeys;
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
 * selection. Entries are derived dynamically from {@link SkillRegistry} via
 * {@link SkillLoreBuilder}, so any number of skills (including a sixth)
 * renders and paginates through {@link Pagination} without truncation.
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
        SkillRegistry registry = manager.getRegistry();
        List<MenuEntry> entries = SkillLoreBuilder.menuEntries(
                registry, manager.getConfigAccess(), manager.getActiveSkillId(twPlayer));
        resetPagination(Pagination.totalPages(entries.size()));
        List<ItemStack> items = new ArrayList<>();

        for (MenuEntry entry : entries) {
            ItemStack item = new ItemStack(iconFor(entry.iconMaterial()), 1);
            ItemMeta meta = item.getItemMeta();
            if (meta != null) {
                meta.displayName(Lang.c(player, entry.definition().nameKey()));
                meta.lore(SkillItemService.renderLore(player, SkillLoreBuilder.menuLore(entry)));
                PdcKeys.Storage.writeString(meta.getPersistentDataContainer(), plugin,
                        PdcKeys.SKILL_TYPE, entry.id());
                item.setItemMeta(meta);
            }
            PdcKeys.Storage.tag(item, plugin, PdcKeys.ACTION_SKILL_SELECT, ownerUuid, getMenuId());
            items.add(item);
        }
        renderContent(items);
    }

    private static Material iconFor(String materialName) {
        Material icon = Material.matchMaterial(materialName);
        return icon == null ? Material.BLAZE_ROD : icon;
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
        if (raw == null) return;
        SkillManager manager = twPlayer.getSkillManager();
        boolean changed = manager.getRegistry().contains(raw)
                ? manager.selectSkillById(twPlayer, raw)
                : manager.selectSkill(twPlayer, SkillType.fromString(raw));
        if (changed) {
            loadInventory();
        } else if (twPlayer.isInGame()) {
            twPlayer.getPlayer().closeInventory();
        }
    }
}
