package io.github.pako25.towerWars.player;

import io.github.pako25.towerWars.config.CustomConfig;

import io.github.pako25.towerWars.util.ItemIdentity;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;

public class HighlightBlock extends BukkitRunnable {

    public static HighlightBlock HighlightBlockFactory() {
        HighlightBlock i = new HighlightBlock();
        i.start();
        return i;
    }

    @Override
    public void run() {
        for (TWPlayer twPlayer : TWPlayer.getTWPlayerCollection()) {
            if (twPlayer == null || !twPlayer.isOnline() || !twPlayer.isInGame() || twPlayer.getGame() == null
                    || twPlayer.getTrack() == null) continue;
            if (isHoldingPlaceTowerItem(twPlayer)) {
                Block targetBlock = twPlayer.getPlayer().getTargetBlockExact(30);
                if (targetBlock != null) {
                    // Skip only this player: a `return` here used to stop the
                    // highlight loop for every remaining player.
                    if (targetBlock.getType() != twPlayer.getGame().getTowerPlaceMaterial()) continue;
                    if (twPlayer.getTrack().isLocationInsideTrackBounds(targetBlock.getLocation())) {
                        spawnHighlightParticles(targetBlock, twPlayer.getPlayer());
                    }
                }
            }
        }
    }

    private boolean isHoldingPlaceTowerItem(TWPlayer twPlayer) {
        ItemStack item = twPlayer.getPlayer().getInventory().getItemInMainHand();
        return ItemIdentity.is(item, CustomConfig.getPlugin(), ItemIdentity.PLACE_TOWER);
    }

    private void spawnHighlightParticles(Block block, Player player) {
        player.spawnParticle(
                Particle.CRIT,
                block.getLocation().add(0.5, 1.0, 0.5),
                10,   // count
                0.3, 0.3, 0.3, // offset XYZ
                0.05  // speed
        );
    }

    public void start() {
        // Schedule task every 4 ticks
        this.runTaskTimer(CustomConfig.getPlugin(), 0L, 4L);
    }

    public void stop() {
        this.cancel();
    }
}
