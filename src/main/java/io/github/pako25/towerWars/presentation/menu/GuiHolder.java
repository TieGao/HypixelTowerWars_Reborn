package io.github.pako25.towerWars.presentation.menu;

import org.bukkit.entity.Player;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * Marker contract implemented by every plugin-owned inventory holder.
 *
 * <p>The single {@link MenuListener} recognises plugin GUIs via this interface
 * instead of maintaining a hard-coded list of concrete inventory classes. The
 * owner UUID lets the listener reject clicks from a different player even when
 * an inventory view is somehow still open.</p>
 */
public interface GuiHolder extends InventoryHolder {

    /** UUID of the player who owns this menu. */
    @NotNull UUID getOwnerUuid();

    /** Plugin used to construct {@link org.bukkit.NamespacedKey} PDC tags. */
    @NotNull JavaPlugin getPlugin();

    /** Stable lowercase menu identifier (see {@code PdcKeys.MENU_*}). */
    @NotNull String getMenuId();

    /** Renders (or refreshes) the inventory contents on the current page. */
    void loadInventory();

    /** Called by {@link MenuListener} when the player closes this menu. */
    default void onClose(@Nullable Player player) {
    }
}
