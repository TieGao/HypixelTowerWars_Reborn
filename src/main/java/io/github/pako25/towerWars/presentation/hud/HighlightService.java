package io.github.pako25.towerWars.presentation.hud;

import io.github.pako25.towerWars.editor.ArenaEditor;
import io.github.pako25.towerWars.player.TWPlayer;
import io.github.pako25.towerWars.application.session.PlayerSessionService;
import io.github.pako25.towerWars.config.CustomConfig;
import io.github.pako25.towerWars.domain.session.SessionState;
import io.github.pako25.towerWars.util.ItemIdentity;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.util.List;
import java.util.NoSuchElementException;

/**
 * Single merged highlight service for both in-game tower placement and editor
 * geometry preview.
 *
 * <p>Replaces the two separate tasks ({@code HighlightBlock} and
 * {@code EditorBlockHighlight}). Iterates an instance-owned session service,
 * filters strictly by {@link SessionState} and PDC item identity, and isolates
 * every player so one bad target never stops highlighting for others.</p>
 */
public final class HighlightService {

    private final PlayerSessionService<TWPlayer, ?> sessions;
    private BukkitTask task;

    public HighlightService(PlayerSessionService<TWPlayer, ?> sessions) {
        this.sessions = sessions;
    }

    public void start() {
        if (task != null && !task.isCancelled()) return;
        task = new BukkitRunnable() {
            @Override
            public void run() {
                tick();
            }
        }.runTaskTimer(CustomConfig.getPlugin(), 0L, 4L);
    }

    public void stop() {
        if (task != null) {
            task.cancel();
            task = null;
        }
    }

    /** One tick over all active sessions; package-visible for deterministic tests. */
    void tick() {
        for (TWPlayer twPlayer : sessions.snapshot()) {
            try {
                if (twPlayer == null || !twPlayer.isOnline()) continue;
                SessionState state = twPlayer.state();
                if (state == SessionState.PLAYING) {
                    tickGame(twPlayer);
                } else if (state == SessionState.EDITING) {
                    tickEditor(twPlayer);
                }
            } catch (RuntimeException ignored) {
                // One player's highlight must never stop the loop for others.
            }
        }
    }

    private void tickGame(TWPlayer twPlayer) {
        if (twPlayer.getGame() == null || twPlayer.getTrack() == null) return;
        Player player = twPlayer.getPlayer();
        ItemStack item = player.getInventory().getItemInMainHand();
        if (!ItemIdentity.is(item, CustomConfig.getPlugin(), ItemIdentity.PLACE_TOWER)) return;
        Block target = player.getTargetBlockExact(30);
        if (target == null || target.getWorld() == null
                || !target.getWorld().equals(player.getWorld())) return;
        if (target.getType() != twPlayer.getGame().getTowerPlaceMaterial()) return;
        if (!twPlayer.getTrack().isLocationInsideTrackBounds(target.getLocation())) return;
        particles(target, player, Particle.CRIT);
    }

    private void tickEditor(TWPlayer twPlayer) {
        Player player = twPlayer.getPlayer();
        ArenaEditor editor = twPlayer.getActiveArenaEditor();
        if (editor == null) return;
        ItemStack item = player.getInventory().getItemInMainHand();
        Material type = item.getType();
        if (type == Material.STICK) {
            for (Location spawn : editor.getTrackSpawns()) {
                if (spawn != null && spawn.getWorld() != null) {
                    particles(spawn.getBlock(), player, Particle.HAPPY_VILLAGER);
                }
            }
        } else if (type == Material.OAK_FENCE) {
            try {
                Location spawn = editor.getTrackSpawns().getFirst();
                if (spawn == null || spawn.getWorld() == null) return;
                particles(spawn.getBlock(), player, Particle.FALLING_HONEY);
                for (Vector bound : editor.getTrackBounds()) {
                    if (bound == null) continue;
                    particles(spawn.clone().add(bound).getBlock(), player, Particle.HAPPY_VILLAGER);
                }
            } catch (NoSuchElementException ignored) {
                // No spawns configured yet.
            }
        } else if (type == Material.REPEATER || type == Material.RAIL) {
            if (editor.getTrackSpawns().isEmpty()) return;
            Location spawn = editor.getTrackSpawns().getFirst();
            if (spawn == null || spawn.getWorld() == null) return;
            particles(spawn.getBlock(), player, Particle.FALLING_HONEY);
            List<Vector> path = editor.getPaths().get(editor.getSelectedPathIndex());
            if (path.isEmpty()) return;
            for (int i = 0; i < path.size(); i++) {
                Particle particle = i == 0 ? Particle.WHITE_SMOKE
                        : i == path.size() - 1 ? Particle.SMOKE : Particle.HAPPY_VILLAGER;
                particles(spawn.clone().add(path.get(i)).getBlock(), player, particle);
            }
        }
    }

    private static void particles(Block block, Player player, Particle particle) {
        player.spawnParticle(particle, block.getLocation().add(0.5, 1.0, 0.5),
                10, 0.3, 0.3, 0.3, 0.05);
    }
}
