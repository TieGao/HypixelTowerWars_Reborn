package io.github.pako25.towerWars.prep;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Server-authoritative state of one preparation room (the merged
 * matchmaking + preparation phase).
 *
 * <p>Pure Java: no Bukkit types. The Bukkit layer ({@code PrepRoomMenu} and
 * {@code Game}) drives the countdown and renders this state, while all rules
 * live in {@link PrepRoomRules}.</p>
 *
 * <p>The room is per-match and per-arena: it holds the real players who joined,
 * their lane/skill picks and the number of companion lanes they asked for.</p>
 */
public final class PrepRoom {

    private final int lanes;
    private final int teamSize;
    private final Map<UUID, PrepSelections> selections = new LinkedHashMap<>();
    private final List<UUID> joinOrder = new ArrayList<>();
    private int secondsLeft;
    private int companionCount;
    private boolean closed;

    public PrepRoom(int lanes, int teamSize, int countdownSeconds) {
        this.lanes = Math.max(0, lanes);
        this.teamSize = Math.max(1, teamSize);
        this.secondsLeft = Math.max(0, countdownSeconds);
    }

    public int lanes() {
        return lanes;
    }

    public int teamSize() {
        return teamSize;
    }

    public int secondsLeft() {
        return secondsLeft;
    }

    /** True once the room stopped accepting changes (started or aborted). */
    public boolean isClosed() {
        return closed;
    }

    public void close() {
        closed = true;
    }

    // ------------------------------------------------------------------
    // Players
    // ------------------------------------------------------------------

    public void addPlayer(UUID id) {
        if (id == null || selections.containsKey(id)) return;
        selections.put(id, new PrepSelections());
        joinOrder.add(id);
    }

    public void removePlayer(UUID id) {
        if (id == null) return;
        selections.remove(id);
        joinOrder.remove(id);
    }

    public boolean contains(UUID id) {
        return id != null && selections.containsKey(id);
    }

    public List<UUID> players() {
        return List.copyOf(joinOrder);
    }

    public int playerCount() {
        return joinOrder.size();
    }

    public PrepSelections selections(UUID id) {
        PrepSelections value = selections.get(id);
        return value == null ? null : value;
    }

    /** Every player's selection, in join order. */
    public Map<UUID, PrepSelections> selectionView() {
        return java.util.Collections.unmodifiableMap(selections);
    }

    // ------------------------------------------------------------------
    // Lane picks
    // ------------------------------------------------------------------

    /** Lane indexes already taken by other players (each pick counts once). */
    public List<Integer> lanesTakenByOthers(UUID playerId) {
        List<Integer> taken = new ArrayList<>();
        for (Map.Entry<UUID, PrepSelections> entry : selections.entrySet()) {
            if (entry.getKey().equals(playerId)) continue;
            int lane = entry.getValue().lane();
            if (lane >= 0) taken.add(lane);
        }
        return taken;
    }

    /** @return true when the lane was accepted for this player */
    public boolean pickLane(UUID playerId, int lane) {
        if (closed) return false;
        PrepSelections selection = selections.get(playerId);
        if (selection == null) return false;
        if (!PrepRoomRules.canTakeLane(lane, lanes, lanesTakenByOthers(playerId), teamSize)) return false;
        selection.setLane(lane);
        return true;
    }

    public void clearLane(UUID playerId) {
        PrepSelections selection = selections.get(playerId);
        if (selection != null) selection.setLane(-1);
    }

    public boolean pickSkill(UUID playerId, String skillId) {
        if (closed) return false;
        PrepSelections selection = selections.get(playerId);
        if (selection == null) return false;
        selection.setSkillId(skillId);
        return true;
    }

    // ------------------------------------------------------------------
    // Companions
    // ------------------------------------------------------------------

    /** Lanes not taken by a real player's explicit pick (or by auto-fill). */
    public int freeLanes() {
        boolean[] used = new boolean[Math.max(0, lanes)];
        for (PrepSelections selection : selections.values()) {
            int lane = selection.lane();
            if (lane >= 0 && lane < used.length) used[lane] = true;
        }
        int realLanes = 0;
        for (boolean value : used) if (value) realLanes++;
        // Players without an explicit lane will still occupy a lane each.
        int unassigned = 0;
        for (PrepSelections selection : selections.values()) {
            if (selection.lane() < 0) unassigned++;
        }
        int occupied = Math.min(lanes, realLanes + unassigned);
        return Math.max(0, lanes - occupied);
    }

    /** Current companion count, clamped to what the room can actually host. */
    public int companions() {
        return PrepRoomRules.clampCompanions(companionCount, freeLanes());
    }

    /** Sets the companion count, clamped. Returns the value actually stored. */
    public int setCompanions(int requested) {
        if (closed) return companions();
        companionCount = PrepRoomRules.clampCompanions(requested, freeLanes());
        return companionCount;
    }

    public int addCompanion() {
        return setCompanions(companions() + 1);
    }

    public int removeCompanion() {
        return setCompanions(companions() - 1);
    }

    // ------------------------------------------------------------------
    // Countdown
    // ------------------------------------------------------------------

    /** Advances one second. @return true when the room should start now */
    public boolean tickSecond() {
        if (closed) return false;
        if (secondsLeft > 0) secondsLeft--;
        return PrepRoomRules.shouldStart(playerCount(), secondsLeft);
    }

    /** Shortens the countdown (confirm button); never extends it past the current value. */
    public void skipTo(int seconds) {
        if (closed) return;
        secondsLeft = Math.min(secondsLeft, Math.max(0, seconds));
    }

    /** Final lane buckets for the real players (explicit picks first). */
    public <T> List<List<T>> assign(List<T> players) {
        List<Integer> picks = new ArrayList<>(players.size());
        for (Object ignored : players) picks.add(-1);
        return PrepRoomRules.assignLanes(players, picks, lanes, teamSize);
    }

    /** Lane picks in {@link #players()} order, for {@link PrepRoomRules#assignLanes}. */
    public List<Integer> picksInJoinOrder(List<UUID> order) {
        List<Integer> picks = new ArrayList<>(order.size());
        for (UUID id : order) {
            PrepSelections selection = selections.get(id);
            picks.add(selection == null ? -1 : selection.lane());
        }
        return picks;
    }
}
