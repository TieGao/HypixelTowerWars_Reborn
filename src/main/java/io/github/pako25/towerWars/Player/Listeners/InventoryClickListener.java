package io.github.pako25.towerWars.Player.Listeners;

import io.github.pako25.towerWars.presentation.menu.MenuListener;
import org.bukkit.event.Listener;

/**
 * Deprecated no-op retained only so existing registration code
 * ({@code TowerWars#registerEvents}) compiles unchanged.
 *
 * <p>All GUI click, drag and close handling now lives in {@link MenuListener}.
 * Register {@link MenuListener} once instead of this class; leaving this
 * listener registered is harmless because it declares no event handlers.</p>
 */
@Deprecated(forRemoval = true)
public class InventoryClickListener implements Listener {
}
