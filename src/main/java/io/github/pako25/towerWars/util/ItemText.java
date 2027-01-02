package io.github.pako25.towerWars.util;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;

import java.util.ArrayList;
import java.util.List;

/**
 * Shared styling for item names and lore lines.
 *
 * <p>The Minecraft client renders every lore line in <em>italic</em> unless a
 * component explicitly turns the decoration off. Every TowerWars item lore is
 * built through {@link #plainLore(List)} so nothing on an item is italic.</p>
 */
public final class ItemText {

    private ItemText() {
    }

    /** Explicitly disables the italic decoration (children inherit it). */
    public static Component plain(Component component) {
        return component == null ? null : component.decoration(TextDecoration.ITALIC, false);
    }

    /** Maps every lore line through {@link #plain(Component)}. */
    public static List<Component> plainLore(List<Component> lore) {
        if (lore == null || lore.isEmpty()) return List.of();
        List<Component> out = new ArrayList<>(lore.size());
        for (Component line : lore) {
            out.add(plain(line));
        }
        return List.copyOf(out);
    }
}
