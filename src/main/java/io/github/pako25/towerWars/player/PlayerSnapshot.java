package io.github.pako25.towerWars.player;

import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.potion.PotionEffect;
import org.bukkit.scoreboard.Scoreboard;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * Complete snapshot of a player's pre-session state (queue, preparation,
 * match or arena editor). Captured exactly once before the plugin touches the
 * player's inventory/game mode/location and restored idempotently on every
 * exit path, including disconnects (where Bukkit's saved player data is what
 * matters).
 */
public final class PlayerSnapshot {

    private final ItemStack[] contents;
    private final ItemStack[] armor;
    private final ItemStack offhand;
    private final ItemStack cursor;
    private final GameMode gameMode;
    private final boolean allowFlight;
    private final boolean flying;
    private final boolean invulnerable;
    private final Location location;
    private final Scoreboard scoreboard;
    private final int foodLevel;
    private final float saturation;
    private final float exp;
    private final int level;
    private final double health;
    private final List<PotionEffect> potionEffects;
    private boolean restored;

    private PlayerSnapshot(Player player) {
        PlayerInventory inventory = player.getInventory();
        this.contents = cloneAll(inventory.getContents());
        this.armor = cloneAll(inventory.getArmorContents());
        this.offhand = cloneOrNull(inventory.getItemInOffHand());
        this.cursor = cloneOrNull(player.getItemOnCursor());
        this.gameMode = player.getGameMode();
        this.allowFlight = player.getAllowFlight();
        this.flying = player.isFlying();
        this.invulnerable = player.isInvulnerable();
        this.location = player.getLocation().clone();
        this.scoreboard = player.getScoreboard();
        this.foodLevel = player.getFoodLevel();
        this.saturation = player.getSaturation();
        this.exp = player.getExp();
        this.level = player.getLevel();
        this.health = player.getHealth();
        this.potionEffects = new ArrayList<>(player.getActivePotionEffects());
    }

    public static PlayerSnapshot capture(Player player) {
        return player == null ? null : new PlayerSnapshot(player);
    }

    public boolean isRestored() {
        return restored;
    }

    public GameMode getGameMode() {
        return gameMode;
    }

    public Location getLocation() {
        return location == null ? null : location.clone();
    }

    /**
     * Restores everything captured. Safe to call more than once; only the
     * first call touches the player.
     */
    public void restore(Player player) {
        if (restored || player == null) return;
        // Do not consume the snapshot for an offline player: the caller stores
        // it as a pending login snapshot and applies it on the next join.
        if (!player.isOnline()) return;
        restored = true;

        PlayerInventory inventory = player.getInventory();
        inventory.clear();
        player.setItemOnCursor(null);
        if (contents != null) inventory.setContents(contents);
        if (armor != null) inventory.setArmorContents(armor);
        if (offhand != null) inventory.setItemInOffHand(offhand);
        if (cursor != null) player.setItemOnCursor(cursor);

        player.setGameMode(gameMode == null ? GameMode.SURVIVAL : gameMode);
        player.setAllowFlight(allowFlight);
        player.setFlying(allowFlight && flying);
        player.setInvulnerable(invulnerable);
        player.setFoodLevel(foodLevel);
        player.setSaturation(saturation);
        player.setExp(exp);
        player.setLevel(level);
        player.setHealth(Math.max(0.0, Math.min(health, player.getMaxHealth())));
        player.setFireTicks(0);
        player.setFallDistance(0F);

        player.removePotionEffect(org.bukkit.potion.PotionEffectType.SLOWNESS);
        player.removePotionEffect(org.bukkit.potion.PotionEffectType.BLINDNESS);
        player.removePotionEffect(org.bukkit.potion.PotionEffectType.JUMP_BOOST);
        for (PotionEffect effect : potionEffects) {
            if (effect != null) player.addPotionEffect(effect);
        }

        if (scoreboard != null && player.getScoreboard() != scoreboard) {
            player.setScoreboard(scoreboard);
        }
        if (location != null) {
            player.teleport(location);
        }
    }

    /** Restores with the player as-is; used when Bukkit still holds the Player object. */
    public void restoreQuietly(Player player) {
        try {
            restore(player);
        } catch (RuntimeException ignored) {
            // Best-effort on disconnect/shutdown paths.
        }
    }

    private static ItemStack[] cloneAll(ItemStack[] source) {
        if (source == null) return null;
        ItemStack[] out = new ItemStack[source.length];
        for (int i = 0; i < source.length; i++) {
            out[i] = cloneOrNull(source[i]);
        }
        return out;
    }

    private static ItemStack cloneOrNull(ItemStack stack) {
        return stack == null ? null : stack.clone();
    }
}
