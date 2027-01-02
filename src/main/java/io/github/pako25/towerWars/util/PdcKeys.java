package io.github.pako25.towerWars.util;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Central, lowercase Persistent Data Container (PDC) key catalogue for GUI
 * actions and item identity.
 *
 * <p>Every key written by this plugin is a lowercase {@code snake_case} name.
 * Older releases wrote camelCase names such as {@code MobType} or
 * {@code TowerType}; Bukkit's {@link org.bukkit.NamespacedKey} lowercases the
 * key, so those legacy tags ended up on disk as {@code mobtype} /
 * {@code towertype}. {@link #normalize(String)} turns a legacy name into the
 * canonical form and {@link #legacyKey(String)} computes the old on-disk key,
 * allowing reads to accept both without breaking existing items or menus.</p>
 *
 * <p>The normalization / legacy-mapping helpers in this class are pure Java so
 * they can be unit-tested on a plain JVM without a server classpath. All
 * Bukkit-dependent read/write helpers live in {@link Storage}.</p>
 */
public final class PdcKeys {

    // ------------------------------------------------------------------
    // Canonical lowercase key names
    // ------------------------------------------------------------------

    /** Action id stored on a clickable menu item. */
    public static final String ACTION = "tw_action";
    /** Owner UUID stored on menu items and inventories (legacy holder check). */
    public static final String OWNER = "tw_owner";
    /** Menu id stored on menu items. */
    public static final String MENU = "tw_menu";
    /** Current page number stored on menu items. */
    public static final String PAGE = "tw_page";
    /** Stable item identity (compatible with {@link ItemIdentity}). */
    public static final String ITEM_ID = "tw_item";

    public static final String MOB_TYPE = "mob_type";
    public static final String TOWER_TYPE = "tower_type";
    public static final String LEVEL = "level";
    public static final String PRESTIGE = "prestige";
    /** Prestige tier (1 or 2) of a prestige-branch icon. */
    public static final String PRESTIGE_TIER = "prestige_tier";
    public static final String SKILL_TYPE = "skill_type";
    public static final String EDITOR_OPTION = "editor_option";
    /** Target state for the editor enable/disable toggle ("true"/"false"). */
    public static final String EDITOR_VALUE = "editor_value";

    // ------------------------------------------------------------------
    // Action ids
    // ------------------------------------------------------------------

    public static final String ACTION_PLACE_TOWER = "place_tower";
    public static final String ACTION_SUMMON_MOB = "summon_mob";
    public static final String ACTION_UPGRADE = "upgrade_tower";
    public static final String ACTION_SELL = "sell_tower";
    public static final String ACTION_REPLACE = "replace_tower";
    public static final String ACTION_SHOW_RANGE = "show_range";
    public static final String ACTION_TOWER_STATS = "tower_stats";
    public static final String ACTION_PRESTIGE = "prestige";
    public static final String ACTION_SKILL_SELECT = "skill_select";
    public static final String ACTION_EDITOR_WORLD_NAME = "editor_world_name";
    public static final String ACTION_EDITOR_TRACK_SPAWNS = "editor_track_spawns";
    public static final String ACTION_EDITOR_TRACK_BOUNDS = "editor_track_bounds";
    public static final String ACTION_EDITOR_TRACK_PATHS = "editor_track_paths";
    public static final String ACTION_EDITOR_SET_ENABLED = "editor_set_enabled";
    public static final String ACTION_EDITOR_LOBBY_SPAWN = "editor_lobby_spawn";
    public static final String ACTION_EDITOR_TOWER_BLOCK = "editor_tower_block";
    public static final String ACTION_PAGE_PREV = "page_prev";
    public static final String ACTION_PAGE_NEXT = "page_next";
    public static final String ACTION_STATS_DISPLAY = "stats_display";
    public static final String ACTION_PREP_LANE = "prep_lane";
    public static final String ACTION_PREP_SKILL = "prep_skill";
    public static final String ACTION_PREP_COMPANION = "prep_companion";
    public static final String ACTION_PREP_LEAVE = "prep_leave";
    public static final String ACTION_PREP_CONFIRM = "prep_confirm";

    // ------------------------------------------------------------------
    // Menu ids
    // ------------------------------------------------------------------

    public static final String MENU_PLACE_TOWER = "place_tower";
    public static final String MENU_SUMMON_MOB = "summon_mob";
    public static final String MENU_UPGRADE_TOWER = "upgrade_tower";
    public static final String MENU_STATS = "stats";
    public static final String MENU_EDITOR_OPTIONS = "editor_options";
    public static final String MENU_SKILL = "skill";
    public static final String MENU_PREP_ROOM = "prep_room";

    private static final Set<String> KNOWN_ACTIONS = Set.of(
            ACTION_PLACE_TOWER, ACTION_SUMMON_MOB, ACTION_UPGRADE, ACTION_SELL,
            ACTION_REPLACE, ACTION_SHOW_RANGE, ACTION_TOWER_STATS, ACTION_PRESTIGE,
            ACTION_SKILL_SELECT, ACTION_EDITOR_WORLD_NAME, ACTION_EDITOR_TRACK_SPAWNS,
            ACTION_EDITOR_TRACK_BOUNDS, ACTION_EDITOR_TRACK_PATHS,
            ACTION_EDITOR_SET_ENABLED, ACTION_EDITOR_LOBBY_SPAWN,
            ACTION_EDITOR_TOWER_BLOCK, ACTION_PAGE_PREV, ACTION_PAGE_NEXT,
            ACTION_STATS_DISPLAY, ACTION_PREP_LANE, ACTION_PREP_SKILL,
            ACTION_PREP_COMPANION, ACTION_PREP_LEAVE, ACTION_PREP_CONFIRM);

    private PdcKeys() {
    }

    /**
     * Normalizes a key name to canonical lowercase {@code snake_case}.
     *
     * <p>CamelCase and PascalCase boundaries become underscores, separators
     * ({@code -}, space, {@code _}) collapse to a single underscore, and every
     * character is lowercased with {@link Locale#ROOT}. For example,
     * {@code "MobType"} becomes {@code "mob_type"}, {@code "TWAction"} becomes
     * {@code "tw_action"}, and {@code "tw_action"} is unchanged.</p>
     *
     * @return the normalized name, or {@code ""} when {@code raw} is blank
     */
    public static String normalize(String raw) {
        if (raw == null || raw.isBlank()) return "";
        StringBuilder out = new StringBuilder(raw.length() + 4);
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (c == '_' || c == '-' || c == ' ' || c == '.') {
                if (out.length() > 0 && out.charAt(out.length() - 1) != '_') out.append('_');
                continue;
            }
            if (Character.isUpperCase(c)) {
                int last = out.length() - 1;
                if (last >= 0 && out.charAt(last) != '_') {
                    char prev = raw.charAt(i - 1);
                    boolean acronymBoundary = i + 1 < raw.length()
                            && Character.isUpperCase(prev)
                            && Character.isLowerCase(raw.charAt(i + 1));
                    if (Character.isLowerCase(prev) || Character.isDigit(prev) || acronymBoundary) {
                        out.append('_');
                    }
                }
                out.append(String.valueOf(c).toLowerCase(Locale.ROOT));
            } else {
                out.append(String.valueOf(c).toLowerCase(Locale.ROOT));
            }
        }
        int end = out.length();
        while (end > 0 && out.charAt(end - 1) == '_') end--;
        return out.substring(0, end);
    }

    /**
     * Returns the legacy on-disk key name that {@link org.bukkit.NamespacedKey}
     * produced from a camelCase key: the canonical name with underscores removed.
     * For {@code "mob_type"} this is {@code "mobtype"}, matching the old
     * {@code new NamespacedKey(plugin, "MobType")} tag.
     */
    public static String legacyKey(String canonical) {
        return normalize(canonical).replace("_", "");
    }

    /** Canonical name first, followed by the legacy alias when it differs. */
    public static List<String> readAliases(String canonical) {
        String norm = normalize(canonical);
        if (norm.isEmpty()) return List.of();
        String legacy = legacyKey(norm);
        if (legacy.equals(norm)) return List.of(norm);
        return List.of(norm, legacy);
    }

    /** True when the given value is one of the known canonical action ids. */
    public static boolean isKnownAction(String action) {
        return action != null && KNOWN_ACTIONS.contains(action);
    }

    /** All known canonical action ids (immutable). */
    public static Set<String> knownActions() {
        return KNOWN_ACTIONS;
    }

    /**
     * Resolves the first present alias in {@link #readAliases(String)}, used by
     * pure callers that already have a lookup function.
     *
     * @param lookup maps a key name to a value (or null when absent)
     */
    public static String resolve(String canonical, java.util.function.Function<String, String> lookup) {
        if (lookup == null) return null;
        for (String alias : readAliases(canonical)) {
            String value = lookup.apply(alias);
            if (value != null && !value.isEmpty()) return value;
        }
        return null;
    }

    /**
     * Bukkit-backed PDC read/write helpers. Kept in a separate nested class so
     * loading {@link PdcKeys} itself never requires a server classpath.
     */
    public static final class Storage {

        private Storage() {
        }

        /** Builds a canonical lowercase {@link org.bukkit.NamespacedKey}. */
        public static org.bukkit.NamespacedKey key(org.bukkit.plugin.java.JavaPlugin plugin, String canonical) {
            return new org.bukkit.NamespacedKey(plugin, normalize(canonical));
        }

        /** Builds the legacy alias {@link org.bukkit.NamespacedKey}. */
        public static org.bukkit.NamespacedKey legacyNamespacedKey(org.bukkit.plugin.java.JavaPlugin plugin, String canonical) {
            return new org.bukkit.NamespacedKey(plugin, legacyKey(canonical));
        }

        /** Reads a string from a PDC, falling back to the legacy key alias. */
        public static String readString(org.bukkit.persistence.PersistentDataContainer pdc,
                                        org.bukkit.plugin.java.JavaPlugin plugin, String canonical) {
            if (pdc == null || plugin == null) return null;
            for (String alias : readAliases(canonical)) {
                String value = pdc.get(key(plugin, alias), org.bukkit.persistence.PersistentDataType.STRING);
                if (value != null && !value.isEmpty()) return value;
            }
            return null;
        }

        /** Reads an int from a PDC, falling back to the legacy key alias. */
        public static Integer readInt(org.bukkit.persistence.PersistentDataContainer pdc,
                                      org.bukkit.plugin.java.JavaPlugin plugin, String canonical) {
            if (pdc == null || plugin == null) return null;
            for (String alias : readAliases(canonical)) {
                Integer value = pdc.get(key(plugin, alias), org.bukkit.persistence.PersistentDataType.INTEGER);
                if (value != null) return value;
            }
            return null;
        }

        /**
         * Writes the canonical key and (when different) the legacy alias, so
         * older listeners that still read e.g. {@code "MobType"} or
         * {@code "TowerType"} keep working with newly generated items.
         */
        public static void writeString(org.bukkit.persistence.PersistentDataContainer pdc,
                                       org.bukkit.plugin.java.JavaPlugin plugin, String canonical, String value) {
            if (pdc == null || plugin == null || canonical == null) return;
            for (String alias : readAliases(canonical)) {
                pdc.set(key(plugin, alias), org.bukkit.persistence.PersistentDataType.STRING, value);
            }
        }

        /** Writes an int to both the canonical and legacy alias keys. */
        public static void writeInt(org.bukkit.persistence.PersistentDataContainer pdc,
                                    org.bukkit.plugin.java.JavaPlugin plugin, String canonical, int value) {
            if (pdc == null || plugin == null || canonical == null) return;
            for (String alias : readAliases(canonical)) {
                pdc.set(key(plugin, alias), org.bukkit.persistence.PersistentDataType.INTEGER, value);
            }
        }

        public static String readItemString(org.bukkit.inventory.ItemStack item,
                                            org.bukkit.plugin.java.JavaPlugin plugin, String canonical) {
            if (item == null) return null;
            org.bukkit.inventory.meta.ItemMeta meta = item.getItemMeta();
            if (meta == null) return null;
            return readString(meta.getPersistentDataContainer(), plugin, canonical);
        }

        public static Integer readItemInt(org.bukkit.inventory.ItemStack item,
                                          org.bukkit.plugin.java.JavaPlugin plugin, String canonical) {
            if (item == null) return null;
            org.bukkit.inventory.meta.ItemMeta meta = item.getItemMeta();
            if (meta == null) return null;
            return readInt(meta.getPersistentDataContainer(), plugin, canonical);
        }

        public static org.bukkit.inventory.ItemStack writeItemString(org.bukkit.inventory.ItemStack item,
                                                                     org.bukkit.plugin.java.JavaPlugin plugin,
                                                                     String canonical, String value) {
            if (item == null || plugin == null || canonical == null) return item;
            org.bukkit.inventory.meta.ItemMeta meta = item.getItemMeta();
            if (meta == null) return item;
            writeString(meta.getPersistentDataContainer(), plugin, canonical, value);
            item.setItemMeta(meta);
            return item;
        }

        public static org.bukkit.inventory.ItemStack writeItemInt(org.bukkit.inventory.ItemStack item,
                                                                  org.bukkit.plugin.java.JavaPlugin plugin,
                                                                  String canonical, int value) {
            if (item == null || plugin == null || canonical == null) return item;
            org.bukkit.inventory.meta.ItemMeta meta = item.getItemMeta();
            if (meta == null) return item;
            writeInt(meta.getPersistentDataContainer(), plugin, canonical, value);
            item.setItemMeta(meta);
            return item;
        }

        public static String readAction(org.bukkit.inventory.ItemStack item,
                                        org.bukkit.plugin.java.JavaPlugin plugin) {
            return readItemString(item, plugin, ACTION);
        }

        public static org.bukkit.inventory.ItemStack writeAction(org.bukkit.inventory.ItemStack item,
                                                                 org.bukkit.plugin.java.JavaPlugin plugin,
                                                                 String action) {
            return writeItemString(item, plugin, ACTION, action);
        }

        public static String readOwnerUuid(org.bukkit.inventory.ItemStack item,
                                           org.bukkit.plugin.java.JavaPlugin plugin) {
            return readItemString(item, plugin, OWNER);
        }

        public static org.bukkit.inventory.ItemStack writeOwnerUuid(org.bukkit.inventory.ItemStack item,
                                                                    org.bukkit.plugin.java.JavaPlugin plugin,
                                                                    java.util.UUID owner) {
            return owner == null ? item : writeItemString(item, plugin, OWNER, owner.toString());
        }

        /** Stamps an item with both its action id and owner UUID. */
        public static org.bukkit.inventory.ItemStack tag(org.bukkit.inventory.ItemStack item,
                                                         org.bukkit.plugin.java.JavaPlugin plugin,
                                                         String action, java.util.UUID owner, String menuId) {
            writeAction(item, plugin, action);
            if (owner != null) writeOwnerUuid(item, plugin, owner);
            if (menuId != null) writeItemString(item, plugin, MENU, menuId);
            return item;
        }

        /** Stamps every non-air item in an inventory with the owner UUID. */
        public static void writeOwnerUuid(org.bukkit.inventory.Inventory inventory,
                                          org.bukkit.plugin.java.JavaPlugin plugin, java.util.UUID owner) {
            if (inventory == null || owner == null) return;
            for (int slot = 0; slot < inventory.getSize(); slot++) {
                org.bukkit.inventory.ItemStack item = inventory.getItem(slot);
                if (item != null) writeOwnerUuid(item, plugin, owner);
            }
        }

        /**
         * Scans an inventory for an owner UUID stored on an item, for legacy
         * menus that did not expose a {@code GuiHolder} owner directly.
         */
        public static java.util.UUID readOwnerUuid(org.bukkit.inventory.Inventory inventory,
                                                   org.bukkit.plugin.java.JavaPlugin plugin) {
            if (inventory == null) return null;
            for (int slot = 0; slot < inventory.getSize(); slot++) {
                String raw = readOwnerUuid(inventory.getItem(slot), plugin);
                if (raw == null || raw.isEmpty()) continue;
                try {
                    return java.util.UUID.fromString(raw);
                } catch (IllegalArgumentException ignored) {
                    // Ignore malformed tags from foreign items.
                }
            }
            return null;
        }

        /**
         * Returns all key aliases (canonical + legacy) that should be checked
         * when reading a value written by any version of the plugin.
         */
        public static List<org.bukkit.NamespacedKey> aliases(org.bukkit.plugin.java.JavaPlugin plugin, String canonical) {
            List<org.bukkit.NamespacedKey> keys = new ArrayList<>();
            if (plugin == null) return keys;
            for (String alias : readAliases(canonical)) keys.add(key(plugin, alias));
            return List.copyOf(new LinkedHashSet<>(keys));
        }
    }
}
