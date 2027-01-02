package io.github.pako25.towerWars.companion;

import io.github.pako25.towerWars.arena.Track;
import io.github.pako25.towerWars.game.Game;
import io.github.pako25.towerWars.player.TWPlayer;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.random.RandomGenerator;

/**
 * Owns every companion lane of one match.
 *
 * <p>Companions are created when the match's lanes are built and ticked from the
 * match clock. They are not attached to the queue: the player still starts a
 * normal solo queue, and the companions fill the remaining free lanes of the
 * same arena so the match is a real multi-lane game.</p>
 *
 * <p>Only solo matches get companions. In team mode every lane is built from
 * real pairs, so inserting a headless lane would break the team contract.</p>
 */
public final class CompanionManager {

    private final Game game;
    private final JavaPlugin plugin;
    private final Map<Integer, CompanionLane> lanes = new LinkedHashMap<>();
    private int tickCounter;

    public CompanionManager(Game game, JavaPlugin plugin) {
        this.game = game;
        this.plugin = plugin;
    }

    /**
     * Binds a companion brain to every player-less lane the match created.
     *
     * <p>{@code Game} owns lane creation (and therefore the arena bounds and the
     * tower-place material); this method only attaches the AI to those lanes so
     * there is exactly one Track per companion.</p>
     *
     * @return number of companions attached
     */
    public int attachToEmptyLanes() {
        lanes.clear();
        if (!CompanionSettings.enabled() || !CompanionSettings.supportsMode(game.getMode())) return 0;
        int wanted = CompanionSettings.count();
        if (wanted <= 0) return 0;
        CompanionDifficulty difficulty = CompanionSettings.difficulty();
        RandomGenerator random = RandomGenerator.getDefault();
        int created = 0;
        for (Track track : game.getTrackList()) {
            if (track == null || !track.getMembers().isEmpty()) continue;
            if (created >= wanted) break;
            CompanionLane companion = new CompanionLane(
                    CompanionSettings.nameFor(created), track, difficulty, random);
            lanes.put(track.getTrackIndex(), companion);
            created++;
        }
        if (created > 0 && plugin != null) {
            plugin.getLogger().info("Companion lanes in '" + game.getArenaName() + "': "
                    + created + " (" + difficulty.name().toLowerCase() + ")");
        }
        return created;
    }

    private Track trackForIndex(int laneIndex) {
        for (Track track : game.getTrackList()) {
            if (track != null && track.getTrackIndex() == laneIndex) return track;
        }
        return null;
    }

    /** True when this lane index is driven by a companion. */
    public boolean isCompanionLane(int laneIndex) {
        return lanes.containsKey(laneIndex);
    }

    /** Companion of one lane index, or null when that lane belongs to players. */
    public CompanionLane get(int laneIndex) {
        return lanes.get(laneIndex);
    }

    public List<CompanionLane> all() {
        return List.copyOf(lanes.values());
    }

    public int size() {
        return lanes.size();
    }

    /**
     * One game-second tick. Removed lanes (match end, round reset) are dropped
     * so a dead track is never ticked again.
     */
    public void tick() {
        if (lanes.isEmpty()) return;
        tickCounter++;
        List<Integer> dead = new ArrayList<>();
        for (Map.Entry<Integer, CompanionLane> entry : lanes.entrySet()) {
            Track track = entry.getValue().getTrack();
            if (track == null || track.getGame() != game || !track.isAlive()) {
                dead.add(entry.getKey());
                continue;
            }
            try {
                entry.getValue().tick();
            } catch (RuntimeException ex) {
                if (plugin != null) {
                    plugin.getLogger().warning("Companion '" + entry.getValue().getName()
                            + "' failed on lane " + entry.getKey() + ": " + ex);
                }
            }
        }
        for (Integer index : dead) lanes.remove(index);
    }

    /** Drops every companion (match teardown). */
    public void clear() {
        lanes.clear();
    }

    /**
     * Removes the companion brain of one lane so a forcejoining player can
     * take the lane over mid-match. TowerWars never grows past its lanes:
     * when they are full, the AI is displaced instead (unlike ZombiesAA).
     *
     * @return the removed companion, or null when the lane was not driven by one
     */
    public CompanionLane displace(int laneIndex) {
        return lanes.remove(laneIndex);
    }

    /** Puts a previously displaced companion brain back (failed forcejoin). */
    public void restore(int laneIndex, CompanionLane companion) {
        if (companion != null) lanes.put(laneIndex, companion);
    }

    /** Diagnostics: one human-readable line per companion lane. */
    public List<String> describe() {
        List<String> lines = new ArrayList<>();
        for (Map.Entry<Integer, CompanionLane> entry : lanes.entrySet()) {
            CompanionLane lane = entry.getValue();
            Track track = lane.getTrack();
            lines.add("lane " + entry.getKey() + " " + lane.getName()
                    + " towers=" + (track == null ? 0 : track.getTowers().size())
                    + " gold=" + (track == null || track.getTeamState() == null ? 0 : track.getTeamState().getCoin())
                    + " income=" + (track == null || track.getTeamState() == null ? 0 : track.getTeamState().getIncome())
                    + " next=" + lane.getSecondsUntilDecision() + "s");
        }
        return lines;
    }

    /** Lane indexes currently driven by companions (for API/spectator filtering). */
    public List<Integer> laneIndexes() {
        return List.copyOf(lanes.keySet());
    }
}
