package io.github.pako25.towerWars.api;

import org.jetbrains.annotations.NotNull;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Public read-only query service of TowerWarsReborn.
 *
 * <p>Obtain the live instance through Bukkit's services manager:</p>
 * <pre>{@code
 * TowerWarsService service = Bukkit.getServicesManager().load(TowerWarsService.class);
 * if (service == null) return; // TowerWarsReborn is not enabled
 * }</pre>
 *
 * <p>The service is registered with {@code ServicePriority.Normal} and
 * unregistered when the plugin is disabled. Every method is safe to call from
 * the server's primary thread; every returned snapshot is an immutable,
 * detached copy. {@code null} arguments never throw: they yield
 * {@link Optional#empty()}, {@code false} or an empty list.</p>
 *
 * <p>To <em>restrict</em> gameplay actions (placing/upgrading/selling towers,
 * summoning monsters, selecting/casting skills, joining a queue), listen to the
 * cancellable events in {@code io.github.pako25.towerWars.api.event} instead of
 * polling this service: those events are fired before the state change and
 * cancelling them leaves gold, stock and game state untouched.</p>
 */
public interface TowerWarsService {

    // ------------------------------------------------------------------
    // Matches
    // ------------------------------------------------------------------

    /** Snapshots of all matches currently preparing or running, ordered by arena name. */
    @NotNull List<MatchSnapshot> getMatches();

    /** Snapshot of the match with this id, if it is currently preparing or running. */
    @NotNull Optional<MatchSnapshot> getMatch(UUID matchId);

    /** Snapshot of the match currently preparing or running in this arena, if any. */
    @NotNull Optional<MatchSnapshot> getMatchAtArena(String arenaName);

    // ------------------------------------------------------------------
    // Queues
    // ------------------------------------------------------------------

    /** Snapshots of all lobby queues, ordered by arena name. */
    @NotNull List<QueueSnapshot> getQueues();

    /** Snapshot of the lobby queue waiting for this arena, if any. */
    @NotNull Optional<QueueSnapshot> getQueueAtArena(String arenaName);

    /** Snapshot of the lobby queue this player is waiting in, if any. */
    @NotNull Optional<QueueSnapshot> getQueueOf(UUID playerId);

    // ------------------------------------------------------------------
    // Arenas
    // ------------------------------------------------------------------

    /** Snapshots of all configured arenas, ordered by arena name. */
    @NotNull List<ArenaSnapshot> getArenas();

    /** Snapshot of the named arena, or empty when no arena has that name. */
    @NotNull Optional<ArenaSnapshot> getArena(String arenaName);

    // ------------------------------------------------------------------
    // Players and sessions
    // ------------------------------------------------------------------

    /** Snapshots of every registered player session (including offline reconnect grace), ordered by player id. */
    @NotNull Collection<PlayerSessionSnapshot> getPlayerSessions();

    /** Snapshot of this player's session, or empty when the player has no registered session. */
    @NotNull Optional<PlayerSessionSnapshot> getPlayerSession(UUID playerId);

    /** The lane currently owned by this player in any match, if any. */
    @NotNull Optional<LaneSnapshot> getLaneOf(UUID playerId);

    /** True when Bukkit reports an online player with this UUID. */
    boolean isOnline(UUID playerId);

    /** True when this player is currently waiting in a lobby queue. */
    boolean isQueued(UUID playerId);

    /** True when this player is currently actively playing a match. */
    boolean isPlaying(UUID playerId);

    // ------------------------------------------------------------------
    // Reconnect grace
    // ------------------------------------------------------------------

    /** Snapshots of all active mid-match reconnect grace windows, ordered by player id. */
    @NotNull List<ReconnectSnapshot> getReconnects();

    /** Snapshot of this player's reconnect grace window, if one is active. */
    @NotNull Optional<ReconnectSnapshot> getReconnect(UUID playerId);

    // ------------------------------------------------------------------
    // Read-only pre-checks for third-party plugins
    // ------------------------------------------------------------------

    /**
     * Best-effort read-only pre-check for tower placement, mirroring the lane
     * rules: the player must own an alive lane, the block column (x, z) must be
     * inside that lane's placement bounds, a tower must not already occupy
     * (x, y, z) and the lane must have a free tower slot.
     *
     * <p>World, material, unlock, state and gold checks are deliberately left to
     * the game itself; the authoritative enforcement point is cancelling
     * {@code TowerWarsTowerPlaceEvent}.</p>
     */
    boolean canPlaceTower(UUID playerId, int x, int y, int z);

    /**
     * Best-effort read-only pre-check for casting the active skill: the player
     * must be actively playing on an alive lane and the skill cooldown must be
     * over. Permission and liveness checks are left to the game; the
     * authoritative enforcement point is cancelling
     * {@code TowerWarsSkillCastEvent}.
     */
    boolean canCastSkill(UUID playerId);
}
