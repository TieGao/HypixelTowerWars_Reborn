package io.github.pako25.towerWars.team;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * Pure rules for the start-of-game preparation phase: players may pick a lane
 * by right-clicking its coloured wool during preparation, and everyone still
 * unassigned at the end is placed into a remaining slot automatically.
 *
 * <p>Explicit choices always win. When a party has no conflicting choices and
 * enough room on one lane, its unassigned members stay together. A party that
 * does not fit is split only as a fallback, so a full prep phase can never end
 * with a player left out.</p>
 */
public final class TeamSelectionRules {

    private TeamSelectionRules() {
    }

    /** Number of players that may share one coloured lane. */
    public static int capacity(TeamMode mode, int configuredTeamSize) {
        return TeamRules.teamSize(mode, configuredTeamSize);
    }

    /**
     * Builds the final per-lane lists after preparation.
     *
     * @param lanes       number of physical lanes (arena track spawns)
     * @param capacity    players allowed per lane; at least 1
     * @param players     participants in queue order
     * @param chosenLane  explicit lane chosen by a player, or null / out of
     *                    range / a full lane to fall back to auto-placement
     * @param partyOf     party members of a player, or an empty list; the
     *                    returned list may contain players outside this match
     */
    public static <T> List<List<T>> finalizeAssignments(int lanes,
                                                        int capacity,
                                                        List<T> players,
                                                        Function<? super T, Integer> chosenLane,
                                                        Function<? super T, List<T>> partyOf) {
        if (lanes < 0) throw new IllegalArgumentException("lanes must not be negative");
        if (capacity < 1) throw new IllegalArgumentException("capacity must be at least 1");

        List<List<T>> teams = new ArrayList<>(lanes);
        for (int i = 0; i < lanes; i++) teams.add(new ArrayList<>());
        if (players == null || players.isEmpty() || lanes == 0) return teams;

        Map<T, Integer> assigned = new HashMap<>();
        Set<T> participants = new HashSet<>(players);

        // Explicit wool selections first. A selection for a full lane is
        // ignored here; the player goes through normal auto-placement below.
        for (T player : players) {
            Integer choice = chosenLane == null ? null : chosenLane.apply(player);
            if (choice == null || choice < 0 || choice >= lanes) continue;
            if (teams.get(choice).size() >= capacity) continue;
            teams.get(choice).add(player);
            assigned.put(player, choice);
        }

        for (T player : players) {
            if (assigned.containsKey(player)) continue;

            List<T> party = partyOf == null ? null : partyOf.apply(player);
            List<T> unassignedParty = new ArrayList<>();
            if (party != null) {
                for (T member : party) {
                    if (participants.contains(member) && !assigned.containsKey(member)) {
                        unassignedParty.add(member);
                    }
                }
            }

            if (!unassignedParty.isEmpty() && unassignedParty.contains(player)) {
                Set<Integer> partyLanes = new HashSet<>();
                for (T member : party) {
                    Integer lane = assigned.get(member);
                    if (lane != null) partyLanes.add(lane);
                }
                if (partyLanes.size() <= 1) {
                    int lane = -1;
                    if (partyLanes.size() == 1) {
                        int only = partyLanes.iterator().next();
                        if (teams.get(only).size() + unassignedParty.size() <= capacity) lane = only;
                    } else if (unassignedParty.size() >= 2) {
                        // An entirely unassigned party keeps together only when
                        // there is a lane that fits the whole group at once.
                        for (int i = 0; i < lanes; i++) {
                            if (teams.get(i).size() + unassignedParty.size() <= capacity) {
                                lane = i;
                                break;
                            }
                        }
                    }
                    if (lane >= 0) {
                        for (T member : unassignedParty) {
                            teams.get(lane).add(member);
                            assigned.put(member, lane);
                        }
                        continue;
                    }
                }
            }

            int lane = firstFreeLane(teams, capacity);
            if (lane < 0) {
                throw new IllegalStateException("Not enough team slots for " + players.size()
                        + " player(s) in " + lanes + " lane(s) of capacity " + capacity);
            }
            teams.get(lane).add(player);
            assigned.put(player, lane);
        }
        return teams;
    }

    private static <T> int firstFreeLane(List<List<T>> teams, int capacity) {
        for (int i = 0; i < teams.size(); i++) {
            if (teams.get(i).size() < capacity) return i;
        }
        return -1;
    }
}
