package io.github.pako25.towerWars.util;

import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Stable identifiers for plugin-created items.
 *
 * Items used to be recognised by their English display name, which breaks the
 * moment the name is translated. The identity is now stored in the item's
 * persistent data container; the display name is purely cosmetic.
 */
public final class ItemIdentity {

    public static final String PLACE_TOWER = "place_tower";
    /** Reusable item created by right-clicking a tower in the place-tower menu. */
    public static final String TOWER_SHORTCUT = "tower_shortcut";
    public static final String SUMMON_MOB = "summon_mob";
    public static final String UPGRADE_TOWER = "upgrade_tower";
    public static final String DEBUG_STICK = "debug_stick";
    public static final String LOBBY_LEAVE = "lobby_leave";
    public static final String LOBBY_STATS = "lobby_stats";
    /** Skill menu opener used in the queue lobby and preparation phase. */
    public static final String PREPARATION_SKILL = "preparation_skill";
    /** Coloured wool team selector handed out during the preparation phase. */
    public static final String PREPARATION_TEAM = "preparation_team";
    /** Right-click opener for the preparation container GUI (lanes/skill/companions). */
    public static final String PREPARATION_MENU = "preparation_menu";
    public static final String SKILL_ITEM = "skill_item";
    /** Instruction book handed out to arena editors. */
    public static final String EDITOR_BOOK = "editor_book";

    private ItemIdentity() {
    }

    private static NamespacedKey key(JavaPlugin plugin) {
        return new NamespacedKey(plugin, "tw_item");
    }

    private static NamespacedKey teamLaneKey(JavaPlugin plugin) {
        return new NamespacedKey(plugin, "tw_team_lane");
    }

    public static ItemStack mark(ItemStack item, JavaPlugin plugin, String id) {
        if (item == null) return null;
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return item;
        meta.getPersistentDataContainer().set(key(plugin), PersistentDataType.STRING, id);
        item.setItemMeta(meta);
        return item;
    }

    /** The stored id, or null when this is not a plugin item. */
    public static String idOf(ItemStack item, JavaPlugin plugin) {
        if (item == null || item.getItemMeta() == null) return null;
        return item.getItemMeta().getPersistentDataContainer().get(key(plugin), PersistentDataType.STRING);
    }

    public static boolean is(ItemStack item, JavaPlugin plugin, String id) {
        return id.equals(idOf(item, plugin));
    }

    /** Marks a preparation wool item with its zero-based lane index. */
    public static ItemStack markTeamWool(ItemStack item, JavaPlugin plugin, int lane) {
        ItemStack marked = mark(item, plugin, PREPARATION_TEAM);
        if (marked == null) return null;
        ItemMeta meta = marked.getItemMeta();
        if (meta == null) return marked;
        meta.getPersistentDataContainer().set(teamLaneKey(plugin), PersistentDataType.INTEGER, lane);
        marked.setItemMeta(meta);
        return marked;
    }

    /** Stored zero-based lane of a preparation team wool, or -1. */
    public static int teamLaneOf(ItemStack item, JavaPlugin plugin) {
        if (item == null || plugin == null) return -1;
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return -1;
        Integer lane = meta.getPersistentDataContainer().get(teamLaneKey(plugin), PersistentDataType.INTEGER);
        return lane == null ? -1 : lane;
    }
}
