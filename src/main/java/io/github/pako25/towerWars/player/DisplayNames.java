package io.github.pako25.towerWars.player;

import io.github.pako25.towerWars.arena.MobType;
import io.github.pako25.towerWars.tower.TowerType;
import io.github.pako25.towerWars.lang.Lang;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

/**
 * Translated display names for config-driven entities.
 *
 * Monster and tower names live in mobConfig.yml / towerConfig.yml for
 * gameplay/balance, but those files are also where the English names come
 * from. The {@code names} language fragment translates them per player; when a
 * key is missing (custom config, new mob) the config name is used unchanged.
 */
public final class DisplayNames {

    private DisplayNames() {
    }

    public static Component mob(Player player, MobType type, String fallback) {
        if (type == null) return Component.text(fallback == null ? "?" : fallback);
        String key = "mob." + type.name() + ".name";
        if (Lang.has(key)) return Lang.c(player, key);
        return Component.text(fallback == null ? type.name() : fallback);
    }

    /**
     * Localised special-skill description lines for a monster.
     *
     * <p>Only monsters with a {@code mob.<MOB_TYPE>.skill} list in the
     * {@code names} language fragment get a description. An absent list means
     * the monster has no special skill and produces no extra lore.</p>
     */
    public static List<Component> mobSkill(Player player, MobType type) {
        List<Component> out = new ArrayList<>();
        if (type == null) return out;
        String key = "mob." + type.name() + ".skill";
        if (!Lang.hasList(key)) return out;
        for (Component line : Lang.list(player, key)) {
            out.add(line.colorIfAbsent(NamedTextColor.AQUA));
        }
        return out;
    }

    public static Component tower(Player player, TowerType type, String fallback) {
        if (type == null) return Component.text(fallback == null ? "?" : fallback);
        String key = "tower." + type.name() + ".name";
        if (Lang.has(key)) return Lang.c(player, key);
        return Component.text(fallback == null ? type.name() : fallback);
    }

    public static Component towerPrestige(Player player, TowerType type, int prestige, String fallback) {
        if (type == null) return Component.text(fallback == null ? "?" : fallback);
        String key = "tower." + type.name() + ".prestige." + prestige + ".name";
        if (Lang.has(key)) return Lang.c(player, key);
        return Component.text(fallback == null ? type.name() : fallback);
    }

    /**
     * Special-effect description lines for a tower level/prestige.
     *
     * @param section "levels" or "prestiges"
     * @param tier    level (1..4) or prestige (1..2)
     * @param rawSpecial the {@code special} value from towerConfig.yml (lines joined with {@code //})
     */
    public static List<Component> towerSpecial(Player player, TowerType type, String section, int tier, String rawSpecial) {
        List<Component> out = new ArrayList<>();
        String key = type == null ? null : "tower." + type.name() + "." + section + "." + tier + ".special";
        if (key != null && Lang.hasList(key)) {
            for (Component line : Lang.list(player, key)) {
                out.add(line.colorIfAbsent(NamedTextColor.AQUA));
            }
            return out;
        }
        if (rawSpecial == null || rawSpecial.isEmpty()) return out;
        for (String line : rawSpecial.split("//")) {
            out.add(Component.text(line, NamedTextColor.AQUA));
        }
        return out;
    }
}
