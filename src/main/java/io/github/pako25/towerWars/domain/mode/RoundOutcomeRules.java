package io.github.pako25.towerWars.domain.mode;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Pure champion / tie-break rules for a multi-round match.
 *
 * <p>Ranking, evaluated in order, for the lanes that are still in the match
 * (forfeited lanes are not eligible):</p>
 * <ol>
 *   <li>most round wins;</li>
 *   <li>if tied: the winner of the most recent round that had a winner;</li>
 *   <li>if still tied: the highest remaining lives;</li>
 *   <li>if still tied: the earliest lane in arena lane order
 *       ({@code trackSpawns} order).</li>
 * </ol>
 *
 * <p>A match without any round win (for example a lone force-started lane
 * dying before it won a round) has no champion.</p>
 */
public final class RoundOutcomeRules {

    /**
     * One lane's inputs for the champion decision.
     *
     * @param laneId         lane identity
     * @param roundWins      rounds won by this lane
     * @param remainingLives lives left at match end
     */
    public record Standing(UUID laneId, int roundWins, int remainingLives) {

        public Standing {
            Objects.requireNonNull(laneId, "laneId");
            roundWins = Math.max(0, roundWins);
        }
    }

    private RoundOutcomeRules() {
    }

    /**
     * Applies the documented champion rules.
     *
     * @param standingsInLaneOrder eligible lanes in arena lane order
     * @param lastRoundWinner      winner of the most recent round that had a
     *                             winner, or {@code null}
     * @return champion lane id, or {@code null} when the list is empty or no
     *         lane has at least one round win
     */
    public static UUID champion(List<Standing> standingsInLaneOrder, UUID lastRoundWinner) {
        if (standingsInLaneOrder == null || standingsInLaneOrder.isEmpty()) return null;

        int bestWins = 0;
        for (Standing standing : standingsInLaneOrder) {
            if (standing != null) bestWins = Math.max(bestWins, standing.roundWins());
        }
        if (bestWins <= 0) return null;

        List<Standing> contenders = new ArrayList<>();
        int bestLives = Integer.MIN_VALUE;
        for (Standing standing : standingsInLaneOrder) {
            if (standing == null || standing.roundWins() != bestWins) continue;
            contenders.add(standing);
            bestLives = Math.max(bestLives, standing.remainingLives());
        }
        if (contenders.size() == 1) return contenders.get(0).laneId();

        if (lastRoundWinner != null) {
            for (Standing contender : contenders) {
                if (lastRoundWinner.equals(contender.laneId())) return contender.laneId();
            }
        }

        // Equal lives fall through to the arena lane order: the first contender
        // in the supplied list wins.
        for (Standing contender : contenders) {
            if (contender.remainingLives() == bestLives) return contender.laneId();
        }
        return contenders.get(0).laneId();
    }
}
