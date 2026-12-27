package io.github.pako25.towerWars.api;

import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Immutable snapshot of one lane (one team in team mode, one player in solo).
 *
 * @param laneId    stable id of this lane inside the match
 * @param laneIndex zero-based position of the lane in the arena's lane order
 * @param color     lane colour identifier (for example {@code red}, {@code dark_aqua})
 * @param players   UUIDs of the players currently owning this lane, in queue order
 * @param team      true in team mode, false in solo mode
 * @param alive     false once the lane has been eliminated
 * @param lives     remaining lane lives
 * @param gold      shared gold pool of this lane/team
 * @param income    shared income per income period of this lane/team
 * @param maxTowers maximum number of towers allowed on this lane
 * @param minX      inclusive minimum block X of the tower-placement area
 * @param maxX      inclusive maximum block X of the tower-placement area
 * @param minZ      inclusive minimum block Z of the tower-placement area
 * @param maxZ      inclusive maximum block Z of the tower-placement area
 * @param towers    towers currently placed on this lane (detached copies)
 */
public record LaneSnapshot(
        @NotNull UUID laneId,
        int laneIndex,
        @NotNull String color,
        @NotNull List<UUID> players,
        boolean team,
        boolean alive,
        int lives,
        int gold,
        int income,
        int maxTowers,
        int minX,
        int maxX,
        int minZ,
        int maxZ,
        @NotNull List<TowerSnapshot> towers) {

    public LaneSnapshot {
        Objects.requireNonNull(laneId, "laneId");
        Objects.requireNonNull(color, "color");
        players = List.copyOf(Objects.requireNonNull(players, "players"));
        towers = List.copyOf(Objects.requireNonNull(towers, "towers"));
    }

    /** True when {@code playerId} is one of this lane's players. */
    public boolean containsPlayer(UUID playerId) {
        return playerId != null && players.contains(playerId);
    }

    /** True when the block column (x, z) lies inside the tower-placement area. */
    public boolean isWithinBounds(int x, int z) {
        return x >= minX && x <= maxX && z >= minZ && z <= maxZ;
    }

    /** True when a tower from this snapshot occupies exactly (x, y, z). */
    public boolean hasTowerAt(int x, int y, int z) {
        for (TowerSnapshot tower : towers) {
            if (tower.x() == x && tower.y() == y && tower.z() == z) return true;
        }
        return false;
    }

    /** Number of towers currently placed on this lane. */
    public int towerCount() {
        return towers.size();
    }
}
