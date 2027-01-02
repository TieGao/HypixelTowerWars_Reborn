package io.github.pako25.towerWars.player.Inventories;

import io.github.pako25.towerWars.config.CustomConfig;

import io.github.pako25.towerWars.game.PlayerStats;
import io.github.pako25.towerWars.player.TWPlayer;
import io.github.pako25.towerWars.lang.Lang;
import io.github.pako25.towerWars.presentation.menu.Menu;
import io.github.pako25.towerWars.presentation.menu.MenuClickContext;
import io.github.pako25.towerWars.util.PdcKeys;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.apache.commons.lang3.tuple.Pair;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class StatsInventory implements Menu {

    private final Inventory inventory;
    private final Player player;
    private final UUID uuid;
    private final JavaPlugin plugin;

    public StatsInventory(TWPlayer twPlayer) {
        this.plugin = CustomConfig.getPlugin();
        this.player = twPlayer.getPlayer();
        this.inventory = plugin.getServer().createInventory(this, 45,
                Lang.c(player, "inv.stats.title"));
        this.uuid = player.getUniqueId();
        loadInventory();
    }

    public void loadInventory() {
        PlayerStats stats = PlayerStats.getStats(uuid);

        // games won
        ItemStack won = new ItemStack(Material.GREEN_WOOL);
        ItemMeta wonMeta = won.getItemMeta();
        wonMeta.displayName(Lang.c(player, "inv.stats.games_won"));
        List<Pair<String, Integer>> winsLeaderBoard = PlayerStats.getGames_wonLeaderBoard();
        wonMeta.lore(buildLore("inv.stats.you", stats.getGames_won(), winsLeaderBoard));
        won.setItemMeta(wonMeta);
        tag(won);
        inventory.setItem(11, won);

        // Games Lost
        ItemStack lost = new ItemStack(Material.RED_WOOL);
        ItemMeta lostMeta = lost.getItemMeta();
        lostMeta.displayName(Lang.c(player, "inv.stats.games_lost"));
        List<Pair<String, Integer>> lostLeaderBoard = PlayerStats.getGames_lostLeaderBoard();
        lostMeta.lore(buildLore("inv.stats.you", stats.getGames_lost(), lostLeaderBoard));
        lost.setItemMeta(lostMeta);
        tag(lost);
        inventory.setItem(13, lost);

        // Mob Kills
        ItemStack kills = new ItemStack(Material.IRON_SWORD);
        ItemMeta killsMeta = kills.getItemMeta();
        killsMeta.displayName(Lang.c(player, "inv.stats.mob_kills"));
        List<Pair<String, Integer>> killsLeaderBoard = PlayerStats.getMob_killsLeaderBoard();
        killsMeta.lore(buildLore("inv.stats.you", stats.getMob_kills(), killsLeaderBoard));
        kills.setItemMeta(killsMeta);
        tag(kills);
        inventory.setItem(15, kills);

        // Towers Placed
        ItemStack towers = new ItemStack(Material.OAK_FENCE);
        ItemMeta towersMeta = towers.getItemMeta();
        towersMeta.displayName(Lang.c(player, "inv.stats.towers_placed"));
        List<Pair<String, Integer>> towersLeaderBoard = PlayerStats.getTowers_placedLeaderBoard();
        towersMeta.lore(buildLore("inv.stats.you", stats.getTowers_placed(), towersLeaderBoard));
        towers.setItemMeta(towersMeta);
        tag(towers);
        inventory.setItem(29, towers);

        // Gold Spent
        ItemStack gold = new ItemStack(Material.GOLD_INGOT);
        ItemMeta goldMeta = gold.getItemMeta();
        goldMeta.displayName(Lang.c(player, "inv.stats.gold_spent"));
        List<Pair<String, Integer>> goldLeaderBoard = PlayerStats.getGold_spentLeaderBoard();
        goldMeta.lore(buildLore("inv.stats.you", stats.getGold_spent(), goldLeaderBoard));
        gold.setItemMeta(goldMeta);
        tag(gold);
        inventory.setItem(31, gold);

        // Mobs Sent
        ItemStack sent = new ItemStack(Material.ZOMBIE_HEAD);
        ItemMeta sentMeta = sent.getItemMeta();
        sentMeta.displayName(Lang.c(player, "inv.stats.mobs_sent"));
        List<Pair<String, Integer>> sentLeaderBoard = PlayerStats.getMobs_sentLeaderBoard();
        sentMeta.lore(buildLore("inv.stats.you", stats.getMobs_sent(), sentLeaderBoard));
        sent.setItemMeta(sentMeta);
        tag(sent);
        inventory.setItem(33, sent);

    }

    private void tag(ItemStack item) {
        PdcKeys.Storage.tag(item, plugin, PdcKeys.ACTION_STATS_DISPLAY, uuid, getMenuId());
    }

    /** "You: N", a blank line, then one gray leaderboard row per entry. */
    private List<Component> buildLore(String youKey, int youValue, List<Pair<String, Integer>> leaderBoard) {
        List<Component> lore = new ArrayList<>(List.of(
                Lang.c(player, youKey, youValue),
                Component.empty()
        ));
        for (int i = 0; i < leaderBoard.size(); i++) {
            Pair<String, Integer> record = leaderBoard.get(i);
            lore.add(Lang.c(player, "inv.stats.leaderboard_entry",
                    Component.text(i + 1, NamedTextColor.GRAY),
                    Component.text(record.getLeft(), NamedTextColor.GRAY),
                    Component.text(record.getRight(), NamedTextColor.GRAY)));
        }
        return io.github.pako25.towerWars.util.ItemText.plainLore(lore);
    }

    @Override
    public @NotNull Inventory getInventory() {
        return inventory;
    }

    @Override
    public @NotNull UUID getOwnerUuid() {
        return uuid;
    }

    @Override
    public @NotNull JavaPlugin getPlugin() {
        return plugin;
    }

    @Override
    public @NotNull String getMenuId() {
        return PdcKeys.MENU_STATS;
    }

    @Override
    public void onClick(@NotNull MenuClickContext context) {
        // Display-only menu: clicks are already cancelled by MenuListener.
    }
}
