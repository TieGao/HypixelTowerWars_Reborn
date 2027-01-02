package io.github.pako25.towerWars.application.skill;

import io.github.pako25.towerWars.player.TWPlayer;
import io.github.pako25.towerWars.domain.skill.SkillDefinition;
import io.github.pako25.towerWars.domain.skill.SkillRegistry;
import io.github.pako25.towerWars.lang.Lang;
import io.github.pako25.towerWars.util.ItemIdentity;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.ToIntFunction;

/** Builds and refreshes the held skill item from {@link SkillLoreBuilder}. */
public final class SkillItemService {

    private final JavaPlugin plugin;
    private final SkillRegistry registry;
    private final SkillConfigAccess config;
    private final ToIntFunction<TWPlayer> remainingCooldown;
    private final Function<TWPlayer, String> activeSkillId;
    private final Map<UUID, Integer> lastLoreSeconds = new HashMap<>();

    public SkillItemService(JavaPlugin plugin, SkillRegistry registry, SkillConfigAccess config,
                            ToIntFunction<TWPlayer> remainingCooldown,
                            Function<TWPlayer, String> activeSkillId) {
        this.plugin = plugin;
        this.registry = registry;
        this.config = config;
        this.remainingCooldown = remainingCooldown;
        this.activeSkillId = activeSkillId;
    }

    public void clearCache() {
        lastLoreSeconds.clear();
    }

    public void clearCache(UUID uuid) {
        if (uuid != null) lastLoreSeconds.remove(uuid);
    }

    public void giveSkillItem(TWPlayer twPlayer, String skillId) {
        if (plugin == null || twPlayer == null) return;
        SkillDefinition def = registry.get(skillId);
        if (def == null) return;
        Player player = twPlayer.getPlayer();
        player.getInventory().addItem(buildSkillItem(player, twPlayer, def));
    }

    public void refreshSkillItem(TWPlayer twPlayer, SkillDefinition def) {
        if (plugin == null || twPlayer == null || def == null) return;
        Player player = twPlayer.getPlayer();
        ItemStack[] contents = player.getInventory().getContents();
        for (int slot = 0; slot < contents.length; slot++) {
            if (ItemIdentity.is(contents[slot], plugin, ItemIdentity.SKILL_ITEM)) {
                player.getInventory().setItem(slot, buildSkillItem(player, twPlayer, def));
                return;
            }
        }
    }

    public void removeSkillItems(Player player) {
        if (plugin == null || player == null) return;
        ItemStack[] contents = player.getInventory().getContents();
        for (int slot = 0; slot < contents.length; slot++) {
            if (ItemIdentity.is(contents[slot], plugin, ItemIdentity.SKILL_ITEM)) {
                player.getInventory().setItem(slot, null);
            }
        }
        if (ItemIdentity.is(player.getInventory().getItemInOffHand(), plugin, ItemIdentity.SKILL_ITEM)) {
            player.getInventory().setItemInOffHand(null);
        }
    }

    /** Rebuilds the held item only when the displayed cooldown second changed. */
    public void refreshAllLore(Collection<TWPlayer> players) {
        for (TWPlayer twPlayer : new ArrayList<>(players)) {
            try {
                Player player = twPlayer.getPlayer();
                if (player == null || !player.isOnline() || !twPlayer.isInGame() || twPlayer.getGame() == null) continue;
                UUID uuid = player.getUniqueId();
                int remaining = remainingCooldown.applyAsInt(twPlayer);
                Integer previous = lastLoreSeconds.get(uuid);
                if (previous != null && previous == remaining) continue;
                SkillDefinition def = registry.get(activeSkillId.apply(twPlayer));
                refreshSkillItem(twPlayer, def);
                lastLoreSeconds.put(uuid, remaining);
            } catch (RuntimeException ignored) {
                // One broken player must not stop lore updates for everyone else.
            }
        }
    }

    private ItemStack buildSkillItem(Player player, TWPlayer twPlayer, SkillDefinition def) {
        ItemStack item = new ItemStack(Material.BLAZE_ROD, 1);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            SkillLoreBuilder.LoreLine name = SkillLoreBuilder.itemName(def);
            meta.displayName(Lang.c(player, name.key(), resolveArgs(player, name.args())));
            meta.lore(renderLore(player, SkillLoreBuilder.itemLore(def,
                    config.cooldownSeconds(def), remainingCooldown.applyAsInt(twPlayer))));
            item.setItemMeta(meta);
        }
        ItemIdentity.mark(item, plugin, ItemIdentity.SKILL_ITEM);
        return item;
    }

    /** Renders pure {@link LoreLine} entries into Adventure components for a player. */
    public static List<Component> renderLore(Player player, List<SkillLoreBuilder.LoreLine> lines) {
        List<Component> out = new ArrayList<>();
        for (SkillLoreBuilder.LoreLine line : lines) {
            if (line.isEmpty()) {
                out.add(Component.empty());
                continue;
            }
            Object[] args = resolveArgs(player, line.args());
            if (line.list()) out.addAll(Lang.list(player, line.key(), args));
            else out.add(Lang.c(player, line.key(), args));
        }
        return io.github.pako25.towerWars.util.ItemText.plainLore(out);
    }

    private static Object[] resolveArgs(Player player, List<Object> args) {
        Object[] resolved = new Object[args.size()];
        for (int i = 0; i < resolved.length; i++) {
            Object arg = args.get(i);
            resolved[i] = arg instanceof SkillLoreBuilder.LocalizedKey key
                    ? Lang.c(player, key.key()) : arg;
        }
        return resolved;
    }
}
