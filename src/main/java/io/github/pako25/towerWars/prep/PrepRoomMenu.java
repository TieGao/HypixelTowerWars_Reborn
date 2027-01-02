package io.github.pako25.towerWars.prep;

import io.github.pako25.towerWars.lang.Lang;
import io.github.pako25.towerWars.player.TWPlayer;
import io.github.pako25.towerWars.presentation.menu.Menu;
import io.github.pako25.towerWars.presentation.menu.MenuClickContext;
import io.github.pako25.towerWars.skill.SkillType;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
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
 * 54-slot preparation-room container (modelled on the ZombiesAI settings menu).
 *
 * <p>Layout:</p>
 * <pre>
 * row 0: title | countdown | companion - / count / + | leave
 * row 1: lane selector (one wool per lane, 6 max)
 * row 2: lane selector continued / hint
 * row 3: skill selector (one icon per skill, 5)
 * row 4: summary (lane, skill, companions)
 * row 5: confirm (start now) + info
 * </pre>
 *
 * <p>Clicks are handled through the shared {@link Menu} contract: the item PDC
 * carries an action string, so no display-name matching is involved.</p>
 */
public final class PrepRoomMenu implements Menu {

    private static final int SIZE = 54;

    private static final int SLOT_TITLE = 4;
    private static final int SLOT_HELP = 0;
    private static final int SLOT_COUNTDOWN = 8;
    private static final int SLOT_COMPANION_MINUS = 45;
    private static final int SLOT_COMPANION_INFO = 46;
    private static final int SLOT_COMPANION_PLUS = 47;
    private static final int SLOT_LEAVE = 49;
    private static final int SLOT_CONFIRM = 53;
    private static final int SLOT_SUMMARY = 40;

    private static final int LANE_START = 9;
    private static final int SKILL_START = 27;

    private static final String KEY = "prep_room_key";

    private final JavaPlugin plugin;
    private final TWPlayer viewer;
    private final PrepRoom room;
    private final UUID owner;
    private final Inventory inventory;

    public PrepRoomMenu(JavaPlugin plugin, TWPlayer viewer, PrepRoom room) {
        this.plugin = plugin;
        this.viewer = viewer;
        this.room = room;
        this.owner = viewer.getPlayer().getUniqueId();
        this.inventory = plugin.getServer().createInventory(this, SIZE,
                Lang.c(viewer.getPlayer(), "prep.room.title"));
        loadInventory();
    }

    @Override
    public void loadInventory() {
        Player player = viewer.getPlayer();
        inventory.clear();
        inventory.setItem(SLOT_TITLE, item(Material.NETHER_STAR, Lang.c(player, "prep.room.title"),
                List.of(Lang.c(player, "prep.room.subtitle"))));
        inventory.setItem(SLOT_HELP, item(Material.KNOWLEDGE_BOOK, Lang.c(player, "prep.room.help"),
                Lang.list(player, "prep.room.help_lore")));
        inventory.setItem(SLOT_COUNTDOWN, item(Material.CLOCK,
                Lang.c(player, "prep.room.countdown", room.secondsLeft()),
                List.of(Lang.c(player, "prep.room.countdown_hint"))));

        for (int lane = 0; lane < room.lanes() && lane < 6; lane++) {
            int slot = LANE_START + lane;
            boolean selected = currentLane() == lane;
            Material material = io.github.pako25.towerWars.game.PreparationWool.woolForLane(lane);
            List<Component> lore = new ArrayList<>();
            lore.add(Lang.c(player, "prep.room.lane_lore"));
            lore.add(selected ? Lang.c(player, "prep.room.selected") : Lang.c(player, "prep.room.click_select"));
            ItemStack stack = item(material,
                    Lang.c(player, "prep.room.lane_name", lane + 1), lore);
            tag(stack, io.github.pako25.towerWars.util.PdcKeys.ACTION_PREP_LANE, String.valueOf(lane));
            inventory.setItem(slot, stack);
        }

        int skillIndex = 0;
        for (SkillType skill : SkillType.values()) {
            if (skillIndex >= 9) break;
            int slot = SKILL_START + skillIndex;
            boolean selected = currentSkill() != null && currentSkill().equals(skill.name());
            Material material = selected ? Material.ENCHANTED_BOOK : Material.BOOK;
            List<Component> lore = new ArrayList<>();
            lore.add(Lang.c(player, skill.descriptionKey()));
            lore.add(selected ? Lang.c(player, "prep.room.selected") : Lang.c(player, "prep.room.click_select"));
            ItemStack stack = item(material, Lang.c(player, skill.nameKey()), lore);
            tag(stack, io.github.pako25.towerWars.util.PdcKeys.ACTION_PREP_SKILL, skill.name());
            inventory.setItem(slot, stack);
            // Without this increment every skill overwrote slot 27, so the
            // room only ever showed the last skill of the enum.
            skillIndex++;
        }

        int companions = room.companions();
        inventory.setItem(SLOT_COMPANION_MINUS, item(Material.RED_CONCRETE,
                Lang.c(player, "prep.room.companion_minus"), List.of(Lang.c(player, "prep.room.companion_hint"))));
        tag(inventory.getItem(SLOT_COMPANION_MINUS), io.github.pako25.towerWars.util.PdcKeys.ACTION_PREP_COMPANION, "-1");
        inventory.setItem(SLOT_COMPANION_PLUS, item(Material.LIME_CONCRETE,
                Lang.c(player, "prep.room.companion_plus"), List.of(Lang.c(player, "prep.room.companion_hint"))));
        tag(inventory.getItem(SLOT_COMPANION_PLUS), io.github.pako25.towerWars.util.PdcKeys.ACTION_PREP_COMPANION, "+1");
        inventory.setItem(SLOT_COMPANION_INFO, item(Material.PLAYER_HEAD,
                Lang.c(player, "prep.room.companion_count", companions),
                List.of(Lang.c(player, "prep.room.companion_lore", companions, room.freeLanes()))));

        inventory.setItem(SLOT_SUMMARY, item(Material.PAPER, Lang.c(player, "prep.room.summary"),
                List.of(
                        Lang.c(player, "prep.room.summary_lane", currentLane() < 0 ? "-" : String.valueOf(currentLane() + 1)),
                        Lang.c(player, "prep.room.summary_skill", skillDisplay(player)),
                        Lang.c(player, "prep.room.summary_companions", companions))));

        inventory.setItem(SLOT_LEAVE, item(Material.BARRIER, Lang.c(player, "prep.room.leave"),
                List.of(Lang.c(player, "prep.room.leave_lore"))));
        tag(inventory.getItem(SLOT_LEAVE), io.github.pako25.towerWars.util.PdcKeys.ACTION_PREP_LEAVE, "1");

        inventory.setItem(SLOT_CONFIRM, item(Material.EMERALD_BLOCK, Lang.c(player, "prep.room.confirm"),
                List.of(Lang.c(player, "prep.room.confirm_lore"))));
        tag(inventory.getItem(SLOT_CONFIRM), io.github.pako25.towerWars.util.PdcKeys.ACTION_PREP_CONFIRM, "1");
    }

    private int currentLane() {
        PrepSelections selection = room.selections(owner);
        return selection == null ? -1 : selection.lane();
    }

    private String currentSkill() {
        PrepSelections selection = room.selections(owner);
        return selection == null ? null : selection.skillId();
    }

    /** Localised display name of the picked skill, or "-" when nothing is picked. */
    private Component skillDisplay(Player player) {
        String skillId = currentSkill();
        if (skillId == null) return Component.text("-");
        SkillType skill = SkillType.fromString(skillId);
        return skill == null ? Component.text(skillId) : Lang.c(player, skill.nameKey());
    }

    @Override
    public void onClick(@NotNull MenuClickContext context) {
        ItemStack clicked = context.getClickedItem();
        if (clicked == null || clicked.getItemMeta() == null) return;
        String action = context.action(plugin);
        String key = PdcRead.read(clicked, plugin, KEY);
        if (action == null) return;
        Player player = viewer.getPlayer();
        switch (action) {
            case io.github.pako25.towerWars.util.PdcKeys.ACTION_PREP_LANE -> {
                if (key == null) return;
                int lane = Integer.parseInt(key);
                if (room.pickLane(owner, lane)) {
                    loadInventory();
                } else {
                    player.sendMessage(Lang.c(player, "prep.room.lane_taken"));
                }
            }
            case io.github.pako25.towerWars.util.PdcKeys.ACTION_PREP_SKILL -> {
                if (key == null) return;
                room.pickSkill(owner, key);
                SkillType type = SkillType.fromString(key);
                if (type != null) viewer.getSkillManager().selectSkill(viewer, type);
                loadInventory();
            }
            case io.github.pako25.towerWars.util.PdcKeys.ACTION_PREP_COMPANION -> {
                if ("+1".equals(key)) room.addCompanion();
                else room.removeCompanion();
                loadInventory();
            }
            case io.github.pako25.towerWars.util.PdcKeys.ACTION_PREP_LEAVE -> {
                player.closeInventory();
                viewer.getGame().getGameManager().leaveQueue(viewer);
            }
            case io.github.pako25.towerWars.util.PdcKeys.ACTION_PREP_CONFIRM -> {
                player.closeInventory();
                if (viewer.getGame() != null) {
                    viewer.getGame().requestEarlyStart();
                }
            }
            default -> {
            }
        }
    }

    private ItemStack item(Material material, Component name, List<Component> lore) {
        ItemStack stack = new ItemStack(material, 1);
        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            meta.displayName(name);
            meta.lore(io.github.pako25.towerWars.util.ItemText.plainLore(lore));
            stack.setItemMeta(meta);
        }
        return stack;
    }

    private void tag(ItemStack stack, String action, String key) {
        if (stack == null || stack.getItemMeta() == null) return;
        io.github.pako25.towerWars.util.PdcKeys.Storage.tag(stack, plugin, action, owner, getMenuId());
        PdcWrite.write(stack, plugin, KEY, key);
    }

    @Override
    public @NotNull Inventory getInventory() {
        return inventory;
    }

    @Override
    public @NotNull UUID getOwnerUuid() {
        return owner;
    }

    @Override
    public @NotNull JavaPlugin getPlugin() {
        return plugin;
    }

    @Override
    public @NotNull String getMenuId() {
        return io.github.pako25.towerWars.util.PdcKeys.MENU_PREP_ROOM;
    }

    /** Small PDC helpers so this class does not depend on unrelated PdcKeys entries. */
    private static final class PdcRead {
        static String read(ItemStack stack, JavaPlugin plugin, String key) {
            if (stack == null || stack.getItemMeta() == null) return null;
            return stack.getItemMeta().getPersistentDataContainer().get(
                    new org.bukkit.NamespacedKey(plugin, key), org.bukkit.persistence.PersistentDataType.STRING);
        }
    }

    private static final class PdcWrite {
        static void write(ItemStack stack, JavaPlugin plugin, String key, String value) {
            ItemMeta meta = stack.getItemMeta();
            if (meta == null) return;
            meta.getPersistentDataContainer().set(new org.bukkit.NamespacedKey(plugin, key),
                    org.bukkit.persistence.PersistentDataType.STRING, value);
            stack.setItemMeta(meta);
        }
    }
}
