package io.github.pako25.towerWars.domain.mode;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Round-win ledger of one multi-round match.
 *
 * <p>Pure Java so the scoring and champion rules can be unit tested without a
 * server. A single-round match uses the same ledger (it simply records one
 * round) and the legacy last-lane-standing winner logic remains untouched.</p>
 *
 * <p>Registered lanes keep the arena lane order in which the tracks were
 * created. That order is the final tie-break when two lanes are still equal
 * after round wins, the most recent round winner and remaining lives.</p>
 */
public final class RoundScoreboard {

    private final List<UUID> laneOrder = new ArrayList<>();
    private final Map<UUID, Integer> roundWins = new LinkedHashMap<>();
    private UUID lastRoundWinner;
    private int roundsCompleted;

    /** Registers a lane taking part in the match; duplicates and null are ignored. */
    public void registerLane(UUID laneId) {
        if (laneId == null || roundWins.containsKey(laneId)) return;
        laneOrder.add(laneId);
        roundWins.put(laneId, 0);
    }

    /**
     * Records one finished round.
     *
     * @param winnerLaneId lane that survived the round, or {@code null} when no
     *                     lane survived (every lane was eliminated/forfeited).
     *                     A null winner still counts as a completed round but
     *                     does not overwrite {@link #lastRoundWinner()}, which
     *                     always names the most recent round that had a winner.
     */
    public void recordRound(UUID winnerLaneId) {
        roundsCompleted++;
        if (winnerLaneId == null) return;
        registerLane(winnerLaneId);
        roundWins.merge(winnerLaneId, 1, Integer::sum);
        lastRoundWinner = winnerLaneId;
    }

    /** Number of rounds recorded so far. */
    public int roundsCompleted() {
        return roundsCompleted;
    }

    /** Round wins of one lane; unknown lanes have zero wins. */
    public int winsOf(UUID laneId) {
        return laneId == null ? 0 : roundWins.getOrDefault(laneId, 0);
    }

    /** Winner of the most recent round that had a winner, or {@code null}. */
    public UUID lastRoundWinner() {
        return lastRoundWinner;
    }

    /** Registered lanes in arena lane order (unmodifiable). */
    public List<UUID> lanes() {
        return Collections.unmodifiableList(new ArrayList<>(laneOrder));
    }

    /** Round wins per registered lane, in arena lane order (unmodifiable copy). */
    public Map<UUID, Integer> wins() {
        return Collections.unmodifiableMap(new LinkedHashMap<>(roundWins));
    }

    /**
     * Picks the match champion among the lanes still taking part in the match.
     *
     * <p>The eligibility list must be in arena lane order (the same order as
     * the arena's {@code trackSpawns}). A lane that already forfeited must not
     * be passed here. See {@link RoundOutcomeRules} for the exact tie-break
     * chain.</p>
     *
     * @param eligibleLanesInLaneOrder lanes still in the match, in lane order
     * @param remainingLives           remaining lives per lane (used after the
     *                                 most-recent-round-winner tie-break)
     * @return champion lane id, or {@code null} when no lane won any round
     */
    public UUID champion(List<UUID> eligibleLanesInLaneOrder,
                         java.util.function.ToIntFunction<UUID> remainingLives) {
        if (eligibleLanesInLaneOrder == null || eligibleLanesInLaneOrder.isEmpty()) return null;
        List<RoundOutcomeRules.Standing> standings = new ArrayList<>();
        List<UUID> seen = new ArrayList<>();
        for (UUID laneId : eligibleLanesInLaneOrder) {
            if (laneId == null || seen.contains(laneId)) continue;
            seen.add(laneId);
            int lives = remainingLives == null ? 0 : remainingLives.applyAsInt(laneId);
            standings.add(new RoundOutcomeRules.Standing(laneId, winsOf(laneId), lives));
        }
        return RoundOutcomeRules.champion(standings, lastRoundWinner);
    }
}
