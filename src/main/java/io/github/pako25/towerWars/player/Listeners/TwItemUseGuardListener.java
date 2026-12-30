package io.github.pako25.towerWars.player.Listeners;

import com.destroystokyo.paper.event.player.PlayerLaunchProjectileEvent;
import io.github.pako25.towerWars.config.CustomConfig;
import io.github.pako25.towerWars.util.ItemIdentity;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ThrowableProjectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.player.PlayerInteractAtEntityEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Downstream safety net preventing TowerWars functional items from ever being
 * consumed by vanilla mechanics even if PlayerInteractEvent is bypassed.
 *
 * <p>Paper 26.4.1 {@code ExperienceBottleItem#use} order (javap verified):</p>
 * <ol>
 *   <li>{@code PlayerLaunchProjectileEvent.callEvent()} — if cancelled, jumps straight
 *       to {@code forceHeldSlot} and returns {@code InteractionResult.FAIL};</li>
 *   <li>{@code Projectile$Delayed.attemptSpawn()} (world add, may call
 *       {@code ProjectileLaunchEvent} via {@code CraftEventFactory}) — if false,
 *       likewise jumps to {@code forceHeldSlot} and returns FAIL;</li>
 *   <li>only when both succeeded: {@code ItemStack.consume(1, player)}.</li>
 * </ol>
 * Both guards therefore run before any item shrink/consume: cancelling prevents
 * both the projectile and the item loss with zero refund and zero duplication risk.
 */
public class TwItemUseGuardListener implements Listener {

    /**
     * Primary throw guard on Paper/Purpur. Note PlayerLaunchProjectileEvent extends
     * PlayerEvent directly (NOT ProjectileLaunchEvent), so it needs its own listener.
     */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onPlayerLaunchProjectile(PlayerLaunchProjectileEvent event) {
        if (!isUpgradeBottleStack(event.getItemStack()) && !isUpgradeBottleProjectile(event.getProjectile())) {
            return;
        }
        event.setShouldConsume(false);
        event.setCancelled(true);
    }

    /**
     * Secondary launch guard for spawn paths that fire ProjectileLaunchEvent (including
     * CraftBukkit world-add hooks or third-party projectiles carrying the tagged item).
     * When cancelled, doEntityAddEventCalling discards the entity, returns false to
     * attemptSpawn(), and ExperienceBottleItem skips ItemStack.consume.
     */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onProjectileLaunch(ProjectileLaunchEvent event) {
        if (!isUpgradeBottleProjectile(event.getEntity())) return;
        event.setCancelled(true);
    }

    /**
     * Entity right-clicks do not emit PlayerInteractEvent on Paper 26.x. Deny vanilla
     * entity interactions (e.g. armor stand equipment manipulation) when holding TW
     * upgrade/place items, without running upgradeFromDistance here so an upgrade
     * still happens at most once via PlayerInteractEvent.
     */
    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = false)
    public void onPlayerInteractAtEntity(PlayerInteractAtEntityEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        JavaPlugin plugin = CustomConfig.getPlugin();
        if (plugin == null) return;
        ItemStack mainHand = event.getPlayer().getInventory().getItemInMainHand();
        String itemId = ItemIdentity.idOf(mainHand, plugin);
        if (TwInteractRules.blocksVanillaEntityInteract(itemId)) {
            event.setCancelled(true);
        }
    }

    private boolean isUpgradeBottleStack(ItemStack stack) {
        JavaPlugin plugin = CustomConfig.getPlugin();
        return plugin != null && TwInteractRules.isUpgradeTowerItemId(ItemIdentity.idOf(stack, plugin));
    }

    private boolean isUpgradeBottleProjectile(Entity entity) {
        return entity instanceof ThrowableProjectile throwable && isUpgradeBottleStack(throwable.getItem());
    }
}
