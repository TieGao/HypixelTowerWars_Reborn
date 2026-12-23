package io.github.pako25.towerWars.Arena;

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

    /** A rectangle is always exactly four corners. */
    static final int CORNERS = 4;

    private TrackBoundsParser() {
    }

    /**
     * Parses a list of exactly four [x, y, z] integer lists.
     *
     * @return the corners as {x, y, z}, or null when the input is not a valid
     *         rectangle (wrong count, wrong arity, or non-integer coordinates)
     */
    public static int[][] parseRect(List<?> raw) {
        if (raw == null || raw.size() != CORNERS) return null;
        int[][] out = new int[CORNERS][3];
        for (int i = 0; i < CORNERS; i++) {
            if (!(raw.get(i) instanceof List<?> coords) || coords.size() != 3) return null;
            for (int c = 0; c < 3; c++) {
                Object v = coords.get(c);
                if (!(v instanceof Integer)) return null;
                out[i][c] = (Integer) v;
            }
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
