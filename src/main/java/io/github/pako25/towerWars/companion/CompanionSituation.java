package io.github.pako25.towerWars.companion;

import java.util.List;
import java.util.Set;

/**
 * Everything a companion brain is allowed to see when deciding.
 *
 * @param lane     current economy/life snapshot of the lane
 * @param towers   towers currently standing on the lane
 * @param threats  threat tags observed on the lane's active monsters
 */
public record CompanionSituation(LaneEconomyView lane,
                                 List<CompanionTowerState> towers,
                                 Set<CompanionThreat> threats) {

    public CompanionSituation {
        if (lane == null) throw new IllegalArgumentException("lane is required");
        towers = towers == null ? List.of() : List.copyOf(towers);
        threats = threats == null ? Set.of() : Set.copyOf(threats);
    }

    /** Backwards-compatible snapshot without observed threats. */
    public CompanionSituation(LaneEconomyView lane, List<CompanionTowerState> towers) {
        this(lane, towers, Set.of());
    }

    public int towerCount() {
        return towers.size();
    }
}
