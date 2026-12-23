package io.github.pako25.towerWars.Arena;

import java.util.ArrayList;
import java.util.List;

/**
 * Parses the path sections of an arena config without touching any Bukkit type.
 *
 * A lane's paths are written as {@code List<path>} where every path is a
 * {@code List<[x, y, z]>}. Keeping the parser free of Bukkit types means the
 * per-lane path format can be unit tested without a server (paperweight remaps
 * the test runtime classpath, so tests must not load org.bukkit classes).
 *
 * The parser is strict on purpose: a lane that declares pathsPerLane but has a
 * malformed entry falls back to the shared {@code paths} section instead of
 * silently dropping waypoints, which would make monsters walk through walls.
 */
public final class TrackPathsParser {

    private TrackPathsParser() {
    }

    /**
     * Parses one lane's path list.
     *
     * @param rawPaths the raw YAML value of {@code pathsPerLane[lane]} (or {@code paths})
     * @return parsed paths, or {@code null} when the structure is invalid or empty
     */
    public static List<List<int[]>> parsePaths(List<?> rawPaths) {
        if (rawPaths == null || rawPaths.isEmpty()) return null;

        List<List<int[]>> result = new ArrayList<>();
        for (Object rawPathObj : rawPaths) {
            if (!(rawPathObj instanceof List<?> rawPathList)) return null;

            List<int[]> path = new ArrayList<>();
            for (Object coordObj : rawPathList) {
                int[] point = parsePoint(coordObj);
                if (point == null) return null;
                path.add(point);
            }
            // A path with fewer than two waypoints cannot be navigated.
            if (path.size() < 2) return null;
            result.add(path);
        }
        return result;
    }

    /**
     * Parses one {@code [x, y, z]} waypoint.
     *
     * @return the three coordinates, or {@code null} when the value is not a
     * list of exactly three numbers
     */
    public static int[] parsePoint(Object coordObj) {
        if (!(coordObj instanceof List<?> coordList) || coordList.size() != 3) return null;

        Integer x = toInt(coordList.get(0));
        Integer y = toInt(coordList.get(1));
        Integer z = toInt(coordList.get(2));
        if (x == null || y == null || z == null) return null;
        return new int[]{x, y, z};
    }

    /**
     * Returns the number of waypoints of every path, so diagnostics can print
     * {@code nodes=[121, 121]} without duplicating the traversal.
     */
    public static int[] nodeCounts(List<List<int[]>> paths) {
        if (paths == null) return null;
        int[] counts = new int[paths.size()];
        for (int i = 0; i < paths.size(); i++) {
            counts[i] = paths.get(i).size();
        }
        return counts;
    }

    private static Integer toInt(Object value) {
        if (!(value instanceof Number number)) return null;
        int intValue = number.intValue();
        // Reject fractional YAML values instead of silently truncating them.
        return number.doubleValue() == (double) intValue ? intValue : null;
    }
}
