package io.github.pako25.towerWars.team;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * Pure rules for free team formation ("parties"): party size limit, whether a
 * party may invite another player, and the queue ordering that keeps a full
 * party on the same lane.
 *
 * <p>No Bukkit types are touched here, so everything is unit tested. The
 * stateful party bookkeeping lives in the shared Core party.</p>
 */
public final class PartyRules {

    private PartyRules() {
    }

    /**
     * Maximum party size: the validated {@code teams.team_size} (never below
     * {@link TeamRules#MIN_TEAM_SIZE}), because a party is meant to fill
     * exactly one lane/team.
     */
    public static int maxPartySize(int configuredTeamSize) {
        return TeamRules.effectiveTeamSize(configuredTeamSize);
    }

    /**
     * True while another player may be invited. A party never holds more than
     * {@link #maxPartySize(int)} members; a non-positive current size is not a
     * valid party and therefore cannot invite either.
     */
    public static boolean canInvite(int currentPartySize, int configuredTeamSize) {
        return currentPartySize >= 0 && currentPartySize < maxPartySize(configuredTeamSize);
    }

    /**
     * Reorders the queue so that every <em>full</em> party (a party whose
     * members all appear in {@code queueOrder} and whose size equals
     * {@code teamSize}) comes first, in the order of its leader's/first
     * member's appearance in the queue. Members of one party keep their
     * relative queue order. Everyone else (solo players and members of parties
     * that are not full) follows in the original queue order.
     *
     * <p>Consequently {@code TeamRules.partition(ordered, TeamMode.TEAM,
     * teamSize)} puts each full party on one lane. The number of players never
     * changes; only their order does. With {@code teamSize < 2} (solo) or a
     * null {@code partyIdOf}, the input order is returned unchanged.</p>
     *
     * @param queueOrder original queue order, not modified
     * @param partyIdOf  stable party id per player, or {@code null} for no party
     * @param teamSize   players per team/lane
     * @return a new list with the same elements in the described order
     */
    public static <T> List<T> orderForTeams(List<T> queueOrder, Function<T, String> partyIdOf, int teamSize) {
        if (queueOrder == null || queueOrder.isEmpty()) return new ArrayList<>();
        List<T> result = new ArrayList<>(queueOrder.size());
        if (teamSize < 2 || partyIdOf == null) {
            result.addAll(queueOrder);
            return result;
        }

        int count = queueOrder.size();
        List<String> partyIds = new ArrayList<>(count);
        Map<String, Integer> partySizes = new HashMap<>();
        for (T member : queueOrder) {
            String id = member == null ? null : partyIdOf.apply(member);
            partyIds.add(id);
            if (id != null) partySizes.merge(id, 1, Integer::sum);
        }

        // 1) Full parties first, ordered by the first appearance of any of
        //    their members in the queue; members stay in queue order.
        Set<String> placedParties = new HashSet<>();
        for (int i = 0; i < count; i++) {
            String id = partyIds.get(i);
            if (id == null) continue;
            Integer size = partySizes.get(id);
            if (size == null || size != teamSize) continue;
            if (!placedParties.add(id)) continue;
            for (int j = 0; j < count; j++) {
                if (id.equals(partyIds.get(j))) result.add(queueOrder.get(j));
            }
        }

        // 2) Everyone else keeps the original queue order.
        for (int i = 0; i < count; i++) {
            String id = partyIds.get(i);
            if (id != null && placedParties.contains(id)) continue;
            result.add(queueOrder.get(i));
        }
        return result;
    }
}
