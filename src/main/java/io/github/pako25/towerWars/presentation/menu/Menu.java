package io.github.pako25.towerWars.presentation.menu;

import org.jetbrains.annotations.NotNull;

/**
 * A plugin GUI that receives routed clicks from the single {@link MenuListener}.
 *
 * <p>Implementations dispatch on the PDC action of the clicked item (with an
 * optional slot-based fallback for page navigation), never on raw
 * {@link org.bukkit.Material} or translated display names.</p>
 */
public interface Menu extends GuiHolder {

    /** Handles a validated left/right click on this menu's top inventory. */
    void onClick(@NotNull MenuClickContext context);
}
