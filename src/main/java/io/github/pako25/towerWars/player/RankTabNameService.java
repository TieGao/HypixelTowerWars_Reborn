package io.github.pako25.towerWars.player;

import io.github.pako25.towerWars.application.session.PlayerSessionService;
import io.github.pako25.towerWars.domain.session.SessionState;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

/**
 * Keeps TowerWars-owned Tab list names in sync with ArcadeCore's rank teams.
 *
 * <p>ArcadeCore deliberately stops writing {@code playerListName} while a player
 * holds a game lease, so TowerWars owns the Tab name for its queue, preparation,
 * match, spectator, reconnect-grace and editor sessions. The rank prefix and
 * name colour are read from the rank team Core mirrors onto the player's board
 * (falling back to the main board); unranked players keep a plain white name.
 * The periodic pass also refreshes each in-game sidebar so lane name tags pick
 * up rank changes.</p>
 */
public final class RankTabNameService {

    private final PlayerSessionService<TWPlayer, ?> sessions;
    private BukkitTask task;

    public RankTabNameService(PlayerSessionService<TWPlayer, ?> sessions) {
        this.sessions = sessions;
    }

    public void start(JavaPlugin plugin) {
        if (task != null && !task.isCancelled()) return;
        task = plugin.getServer().getScheduler().runTaskTimer(plugin, this::refreshAll, 5L, 20L);
    }

    public void stop() {
        if (task != null) {
            task.cancel();
            task = null;
        }
    }

    /** Refreshes Tab names and sidebars for every online TowerWars session. */
    public void refreshAll() {
        if (sessions == null) return;
        for (TWPlayer twPlayer : sessions.snapshot()) {
            try {
                if (twPlayer == null || twPlayer.state() == SessionState.IDLE) continue;
                Player player = twPlayer.getPlayer();
                if (player == null || !player.isOnline()) continue;
                PlayerNameTags.applyTabName(player);
                // Rebuilds lane labels only when their rendered text changed; this
                // picks up rank team colour updates without touching unchanged rows.
                twPlayer.updateSidebar(false);
            } catch (RuntimeException ignored) {
                // One player's rank display must never break the refresh loop.
            }
        }
    }
}
