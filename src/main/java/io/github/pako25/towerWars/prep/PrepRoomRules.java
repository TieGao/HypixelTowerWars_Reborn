package io.github.pako25.towerWars.prep;

import java.util.ArrayList;
import java.util.List;

/**
 * Pure rules for the merged "matchmaking + preparation" room.
 *
 * <p>The room is a single 30-second countdown: while it runs, every player can
 * pick a lane, pick a skill and change how many companion lanes join. When the
 * countdown reaches zero the match starts with exactly what was selected.</p>
 *
 * <p>Kept free of Bukkit types so the whole selection matrix is unit tested.</p>
 */
public final class PrepRoomRules {

    /** Hard product limit: 5 companions + 1 player fills a six-lane arena. */
    public static final int MAX_COMPANIONS = 5;

    private PrepRoomRules() {
    }

    /**
     * Clamps a requested companion count into {@code 0..min(MAX_COMPANIONS, freeLanes)}.
     *
     * @param requested  number the GUI asked for
     * @param freeLanes  lanes not occupied by real players
     */
    public static int clampCompanions(int requested, int freeLanes) {
        int upper = Math.max(0, Math.min(MAX_COMPANIONS, freeLanes));
        return Math.max(0, Math.min(requested, upper));
    }

    /**
     * Whether a player may take {@code lane}.
     *
     * @param lane            requested lane index
     * @param lanes           total lanes of the arena
     * @param takenByOthers   lanes already selected by other players
     * @param teamSize        players allowed per lane (1 in solo)
     */
    public static boolean canTakeLane(int lane, int lanes, List<Integer> takenByOthers, int teamSize) {
        if (lane < 0 || lane >= lanes) return false;
        int capacity = Math.max(1, teamSize);
        int used = 0;
        for (Integer taken : takenByOthers) {
            if (taken != null && taken == lane) used++;
        }
        return used < capacity;
    }

    /**
     * Final lane assignments once the countdown ends.
     *
     * <p>Explicit picks win when free; everyone else fills the first lane that
     * still has room. The returned list is indexed by lane and always has
     * {@code lanes} entries.</p>
     *
     * @param players     players in join order
     * @param pickedLane  explicit lane per player ({@code -1} = none)
     * @param lanes       total lanes
     * @param teamSize    players per lane
     * @return one bucket per lane; a lane may be shorter than {@code teamSize}
     */
    public static <T> List<List<T>> assignLanes(List<T> players, List<Integer> pickedLane,
                                                int lanes, int teamSize) {
        int capacity = Math.max(1, teamSize);
        List<List<T>> result = new ArrayList<>(Math.max(0, lanes));
        for (int i = 0; i < Math.max(0, lanes); i++) result.add(new ArrayList<>());

        int count = players == null ? 0 : players.size();
        boolean[] placed = new boolean[count];
        for (int i = 0; i < count; i++) {
            Integer picked = pickedLane != null && i < pickedLane.size() ? pickedLane.get(i) : null;
            if (picked == null || picked < 0 || picked >= lanes) continue;
            if (result.get(picked).size() >= capacity) continue;
            result.get(picked).add(players.get(i));
            placed[i] = true;
        }
        for (int i = 0; i < count; i++) {
            if (placed[i]) continue;
            int lane = firstLaneWithRoom(result, capacity);
            if (lane < 0) break;
            result.get(lane).add(players.get(i));
        }
        return result;
    }

    private static <T> int firstLaneWithRoom(List<List<T>> lanes, int capacity) {
        for (int i = 0; i < lanes.size(); i++) {
            if (lanes.get(i).size() < capacity) return i;
        }
        return -1;
    }

    /**
     * True when the room may start: at least one real player, and the
     * countdown has run out.
     */
    public static boolean shouldStart(int playerCount, int secondsLeft) {
        return playerCount > 0 && secondsLeft <= 0;
    }
}
