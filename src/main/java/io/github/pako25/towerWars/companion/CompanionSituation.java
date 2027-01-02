package io.github.pako25.towerWars.companion;

import java.util.List;

/**
 * Everything a companion brain is allowed to see when deciding.
 *
 * @param lane   current economy/life snapshot of the lane
 * @param towers towers currently standing on the lane
 */
public record CompanionSituation(LaneEconomyView lane, List<CompanionTowerState> towers) {

    public CompanionSituation {
        if (lane == null) throw new IllegalArgumentException("lane is required");
        towers = towers == null ? List.of() : List.copyOf(towers);
    }

    public int towerCount() {
        return towers.size();
    }
}
