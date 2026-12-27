package io.github.pako25.towerWars.arena;

import io.github.pako25.towerWars.domain.arena.ArenaGeometryValidator;
import io.github.pako25.towerWars.domain.arena.Vec3i;

import java.util.List;

/**
 * Parsing for the arena's tower-placement rectangles.
 *
 * Kept free of every Bukkit type on purpose: paperweight remaps the server
 * classes into the mojang namespace for the runtime classpath, so a plain unit
 * test cannot reliably load a class that touches org.bukkit. Everything here is
 * pure integer work and can be tested directly.
 */
public final class TrackBoundsParser {

    /** A rectangle is always exactly four corners (shared with the arena model). */
    static final int CORNERS = ArenaGeometryValidator.RECT_CORNERS;

    private TrackBoundsParser() {
    }

    /**
     * Parses a list of exactly four [x, y, z] integer lists.
     *
     * @return the corners as {x, y, z}, or null when the input is not a valid
     *         rectangle (wrong count, wrong arity, or non-integer coordinates)
     */
    public static int[][] parseRect(List<?> raw) {
        List<Vec3i> corners = ArenaGeometryValidator.parseRect(raw);
        if (corners == null) return null;
        int[][] out = new int[CORNERS][3];
        for (int i = 0; i < CORNERS; i++) {
            Vec3i corner = corners.get(i);
            out[i][0] = corner.x();
            out[i][1] = corner.y();
            out[i][2] = corner.z();
        }
        return out;
    }

    /**
     * XZ containment test, mirroring what the plugin does with trackBounds: the Y
     * component is ignored entirely, so a pad on any layer counts.
     */
    static boolean containsXz(int[][] rect, int x, int z) {
        if (rect == null) return false;
        int minX = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE;
        int minZ = Integer.MAX_VALUE, maxZ = Integer.MIN_VALUE;
        for (int[] v : rect) {
            minX = Math.min(minX, v[0]);
            maxX = Math.max(maxX, v[0]);
            minZ = Math.min(minZ, v[2]);
            maxZ = Math.max(maxZ, v[2]);
        }
        return x >= minX && x <= maxX && z >= minZ && z <= maxZ;
    }
}
