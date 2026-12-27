package io.github.pako25.towerWars.skill;

import io.github.pako25.towerWars.presentation.menu.MenuListener;
import org.bukkit.event.Listener;

/**
 * Deprecated no-op retained only so existing registration code
 * ({@code SkillManager#start}) compiles unchanged.
 *
 * <p>All skill-menu click/drag handling now lives in {@link MenuListener}.
 * Register {@link MenuListener} once instead of this class.</p>
 */
@Deprecated(forRemoval = true)
public class SkillMenuListener implements Listener {
}
