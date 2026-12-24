package io.github.pako25.towerWars.domain.arena;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Single shared, pure-Java validator for arena YAML and arena geometry.
 *
 * <p>This is the one place that defines the Number-to-int conversion, the
 * minimum waypoint count, rectangle shape, lane counts and allowed YAML keys.
 * {@code ArenaEditor}, {@code Track}, {@code TrackBoundsParser} and
 * {@code TrackPathsParser} can all delegate here instead of maintaining four
 * incompatible standards (notably editor >=3 waypoints vs. runtime >=2, and
 * editor-only shared geometry vs. runtime-preferred per-lane geometry).</p>
 *
 * <p>No Bukkit imports and no UI side effects: every method returns plain data
 * or a {@link ValidationResult} with readable messages.</p>
 */
public final class ArenaGeometryValidator {

    /** Arena names become file names, so keep them path-safe. */
    public static final Pattern ARENA_NAME_PATTERN = Pattern.compile("^[A-Za-z0-9_-]{1,64}$");

    /** Bukkit Material enum key, e.g. {@code GRASS_BLOCK}. */
    private static final Pattern MATERIAL_NAME_PATTERN = Pattern.compile("^[A-Za-z0-9_]+$");

    /** Exactly four corners per tower-placement rectangle. */
    public static final int RECT_CORNERS = 4;

    /** A navigable path needs at least two waypoints (same as TrackPathsParser). */
    public static final int MIN_WAYPOINTS = 2;

    /** Minimum/maximum lanes (GameManager provides 6 lane colours). */
    public static final int MIN_LANES = 2;
    public static final int MAX_LANES = 6;

    /** Minecraft 1.21 block coordinate limits; rejects absurd out-of-range bounds. */
    public static final int MAX_COORD_XZ = 30_000_000;
    public static final int MIN_COORD_Y = -64;
    public static final int MAX_COORD_Y = 320;

    /** Every top-level key allowed in an arena YAML file. */
    public static final Set<String> KNOWN_KEYS = Set.of(
            "worldName", "enabled", "lobbyLocation", "playerSpawn", "towerPlaceMaterial",
            "trackSpawns", "trackBounds", "trackBoundsPerLane", "paths", "pathsPerLane");

    private ArenaGeometryValidator() {
    }

    // -------------------------------------------------------------------------
    // Strict Number -> int conversion
    // -------------------------------------------------------------------------

    /**
     * Converts a YAML scalar to an {@code int} only when it is a finite, integral
     * number inside the int range. Rejects fractional doubles, NaN/Infinity,
     * booleans, strings, and overflowing longs/BigDecimals instead of silently
     * truncating them.
     *
     * @return the exact int value, or {@code null} when the value is not integral
     */
    public static Integer toInt(Object value) {
        if (value instanceof Integer i) return i;
        if (value instanceof Long l) return intRange(l.longValue()) ? l.intValue() : null;
        if (value instanceof Short s) return (int) s;
        if (value instanceof Byte b) return (int) b;
        if (value instanceof Double d) {
            return finiteIntegral(d.doubleValue()) ? (int) d.doubleValue() : null;
        }
        if (value instanceof Float f) {
            return finiteIntegral(f.doubleValue()) ? (int) f.doubleValue() : null;
        }
        if (value instanceof BigDecimal bd) {
            try {
                return bd.intValueExact();
            } catch (ArithmeticException e) {
                return null;
            }
        }
        if (value instanceof BigInteger bi) {
            try {
                return bi.intValueExact();
            } catch (ArithmeticException e) {
                return null;
            }
        }
        if (value instanceof Number n) {
            try {
                return new BigDecimal(n.toString()).intValueExact();
            } catch (NumberFormatException | ArithmeticException e) {
                return null;
            }
        }
        return null;
    }

    private static boolean finiteIntegral(double value) {
        return Double.isFinite(value)
                && value == Math.rint(value)
                && value >= (double) Integer.MIN_VALUE
                && value <= (double) Integer.MAX_VALUE;
    }

    private static boolean intRange(long value) {
        return value >= Integer.MIN_VALUE && value <= Integer.MAX_VALUE;
    }

    // -------------------------------------------------------------------------
    // Raw YAML parsing helpers (strict, reusable by loaders)
    // -------------------------------------------------------------------------

    /** Parses one {@code [x, y, z]} list; returns {@code null} when malformed. */
    public static Vec3i parsePoint(Object raw) {
        List<String> ignored = new ArrayList<>();
        return parsePoint(raw, "point", ignored);
    }

    /** Parses one 4-corner rectangle; returns {@code null} when malformed. */
    public static List<Vec3i> parseRect(Object raw) {
        List<String> ignored = new ArrayList<>();
        return parseRect(raw, "trackBounds", ignored);
    }

    /**
     * Parses a lane's path list ({@code List<path>} where each path is a
     * {@code List<[x, y, z]>}). Returns {@code null} when the structure is
     * invalid, empty, or any path has fewer than {@link #MIN_WAYPOINTS} points.
     */
    public static List<List<Vec3i>> parsePaths(Object raw) {
        List<String> ignored = new ArrayList<>();
        return parsePaths(raw, "paths", ignored);
    }

    private static Vec3i parsePoint(Object raw, String path, List<String> errors) {
        if (!(raw instanceof List<?> coords) || coords.size() != 3) {
            errors.add(path + ": expected [x, y, z] (3 integral numbers), got " + describe(raw));
            return null;
        }
        Integer x = toInt(coords.get(0));
        Integer y = toInt(coords.get(1));
        Integer z = toInt(coords.get(2));
        if (x == null || y == null || z == null) {
            for (int i = 0; i < 3; i++) {
                if (toInt(coords.get(i)) == null) {
                    errors.add(path + "[" + i + "]: expected a finite integral number, got "
                            + describe(coords.get(i)));
                }
            }
            return null;
        }
        return new Vec3i(x, y, z);
    }

    private static List<Vec3i> parseRect(Object raw, String path, List<String> errors) {
        if (!(raw instanceof List<?> corners) || corners.size() != RECT_CORNERS) {
            errors.add(path + ": expected exactly " + RECT_CORNERS + " [x, y, z] corners, got "
                    + (raw instanceof List<?> list ? String.valueOf(list.size()) : describe(raw)));
            return null;
        }
        List<Vec3i> rect = new ArrayList<>(RECT_CORNERS);
        boolean ok = true;
        for (int i = 0; i < RECT_CORNERS; i++) {
            Vec3i point = parsePoint(corners.get(i), path + "[" + i + "]", errors);
            if (point == null) ok = false;
            else rect.add(point);
        }
        return ok ? List.copyOf(rect) : null;
    }

    private static List<List<Vec3i>> parsePaths(Object raw, String path, List<String> errors) {
        if (!(raw instanceof List<?> pathList) || pathList.isEmpty()) {
            errors.add(path + ": expected a non-empty list of paths, got " + describe(raw));
            return null;
        }
        List<List<Vec3i>> result = new ArrayList<>();
        for (int i = 0; i < pathList.size(); i++) {
            Object rawPath = pathList.get(i);
            String pathLabel = path + "[" + i + "]";
            if (!(rawPath instanceof List<?> waypoints)) {
                errors.add(pathLabel + ": expected a list of [x, y, z] waypoints, got " + describe(rawPath));
                continue;
            }
            List<Vec3i> parsed = new ArrayList<>(waypoints.size());
            for (int j = 0; j < waypoints.size(); j++) {
                Vec3i point = parsePoint(waypoints.get(j), pathLabel + "[" + j + "]", errors);
                if (point == null) {
                    parsed = null;
                    break;
                }
                parsed.add(point);
            }
            if (parsed == null) continue;
            if (parsed.size() < MIN_WAYPOINTS) {
                errors.add(pathLabel + ": path needs at least " + MIN_WAYPOINTS
                        + " waypoints, got " + parsed.size());
                continue;
            }
            result.add(List.copyOf(parsed));
        }
        return result.isEmpty() ? null : List.copyOf(result);
    }

    // -------------------------------------------------------------------------
    // Public validation entry points
    // -------------------------------------------------------------------------

    public static ValidationResult validateArenaName(String name) {
        if (name == null || !ARENA_NAME_PATTERN.matcher(name).matches()) {
            return ValidationResult.error("arena name '" + name
                    + "' is invalid (expected " + ARENA_NAME_PATTERN.pattern() + ")");
        }
        return ValidationResult.ok();
    }

    public static ValidationResult validate(ArenaDefinition definition) {
        if (definition == null) return ValidationResult.error("arena definition must not be null");
        return validateModel(
                definition.name(), definition.worldName(), definition.towerPlaceMaterial(),
                definition.lobbyLocation(), definition.playerSpawn(), definition.trackSpawns(),
                definition.trackBounds(), definition.trackBoundsPerLane(),
                definition.paths(), definition.pathsPerLane());
    }

    public static ValidationResult validate(ArenaDraft draft) {
        if (draft == null) return ValidationResult.error("arena draft must not be null");
        return validateModel(
                draft.getName(), draft.getWorldName(), draft.getTowerPlaceMaterial(),
                draft.getLobbyLocation(), draft.getPlayerSpawn(), draft.getTrackSpawns(),
                draft.getTrackBounds(), draft.getTrackBoundsPerLane(),
                draft.getPaths(), draft.getPathsPerLane());
    }

    /**
     * Validates a raw arena YAML mapping: unknown keys, key types, strict
     * Number-to-int conversion, and the same geometry rules as the model.
     * The arena name is not a YAML key; use {@link #validateYamlMap(String, Map)}
     * when the name is known.
     */
    public static ValidationResult validateYamlMap(Map<String, Object> raw) {
        return validateYamlMap(null, raw);
    }

    /** Validates both the arena name and a raw arena YAML mapping. */
    public static ValidationResult validateYamlMap(String name, Map<String, Object> raw) {
        if (raw == null) return ValidationResult.error("arena config must be a YAML mapping");

        List<String> errors = new ArrayList<>();
        if (name != null) errors.addAll(validateArenaName(name).errors());
        for (Object keyObj : raw.keySet()) {
            String key = String.valueOf(keyObj);
            if (!KNOWN_KEYS.contains(key)) {
                errors.add("unknown key '" + key + "' (allowed keys: " + String.join(", ", KNOWN_KEYS) + ")");
            }
        }

        ArenaDraft draft = new ArenaDraft();
        if (raw.containsKey("worldName")) {
            Object v = raw.get("worldName");
            if (v instanceof String s) draft.setWorldName(s);
            else errors.add("worldName: expected string, got " + describe(v));
        }
        if (raw.containsKey("enabled")) {
            Object v = raw.get("enabled");
            if (v instanceof Boolean b) draft.setEnabled(b);
            else errors.add("enabled: expected boolean, got " + describe(v));
        }
        if (raw.containsKey("towerPlaceMaterial")) {
            Object v = raw.get("towerPlaceMaterial");
            if (v == null || v instanceof String s) draft.setTowerPlaceMaterial((String) v);
            else errors.add("towerPlaceMaterial: expected string, got " + describe(v));
        }
        if (raw.containsKey("lobbyLocation")) {
            Object v = raw.get("lobbyLocation");
            if (v != null) draft.setLobbyLocation(parsePoint(v, "lobbyLocation", errors));
        }
        if (raw.containsKey("playerSpawn")) {
            Object v = raw.get("playerSpawn");
            if (v != null) draft.setPlayerSpawn(parsePoint(v, "playerSpawn", errors));
        }
        if (raw.containsKey("trackSpawns")) {
            Object v = raw.get("trackSpawns");
            if (v instanceof List<?> list) {
                List<Vec3i> spawns = new ArrayList<>(list.size());
                for (int i = 0; i < list.size(); i++) {
                    Vec3i point = parsePoint(list.get(i), "trackSpawns[" + i + "]", errors);
                    if (point != null) spawns.add(point);
                }
                draft.setTrackSpawns(spawns);
            } else {
                errors.add("trackSpawns: expected a list of [x, y, z] points, got " + describe(v));
            }
        }
        if (raw.containsKey("trackBounds")) {
            Object v = raw.get("trackBounds");
            if (v != null) draft.setTrackBounds(parseRect(v, "trackBounds", errors));
        }
        if (raw.containsKey("trackBoundsPerLane")) {
            Object v = raw.get("trackBoundsPerLane");
            if (v instanceof List<?> perLane) {
                List<List<Vec3i>> rects = new ArrayList<>(perLane.size());
                for (int i = 0; i < perLane.size(); i++) {
                    List<Vec3i> rect = parseRect(perLane.get(i), "trackBoundsPerLane[" + i + "]", errors);
                    rects.add(rect);
                }
                draft.setTrackBoundsPerLane(rects);
            } else {
                errors.add("trackBoundsPerLane: expected a list of 4-corner rectangles, got " + describe(v));
            }
        }
        if (raw.containsKey("paths")) {
            Object v = raw.get("paths");
            if (v != null) draft.setPaths(parsePaths(v, "paths", errors));
        }
        if (raw.containsKey("pathsPerLane")) {
            Object v = raw.get("pathsPerLane");
            if (v instanceof List<?> perLane) {
                List<List<List<Vec3i>>> lanes = new ArrayList<>(perLane.size());
                for (int i = 0; i < perLane.size(); i++) {
                    lanes.add(parsePaths(perLane.get(i), "pathsPerLane[" + i + "]", errors));
                }
                draft.setPathsPerLane(lanes);
            } else {
                errors.add("pathsPerLane: expected a list of lane path lists, got " + describe(v));
            }
        }

        errors.addAll(validateModel(false,
                draft.getName(), draft.getWorldName(), draft.getTowerPlaceMaterial(),
                draft.getLobbyLocation(), draft.getPlayerSpawn(), draft.getTrackSpawns(),
                draft.getTrackBounds(), draft.getTrackBoundsPerLane(),
                draft.getPaths(), draft.getPathsPerLane()).errors());
        return ValidationResult.of(errors);
    }

    // -------------------------------------------------------------------------
    // Geometry predicates (shared by editor, Track and tests)
    // -------------------------------------------------------------------------

    /** True when the four corners form a non-degenerate axis-aligned XZ rectangle. */
    public static boolean isValidRectangle(List<Vec3i> rect) {
        if (rect == null || rect.size() != RECT_CORNERS) return false;
        Set<Integer> xs = new HashSet<>();
        Set<Integer> zs = new HashSet<>();
        Set<String> xzPairs = new HashSet<>();
        for (Vec3i corner : rect) {
            if (corner == null) return false;
            xs.add(corner.x());
            zs.add(corner.z());
            xzPairs.add(corner.x() + "," + corner.z());
        }
        return xs.size() == 2 && zs.size() == 2 && xzPairs.size() == RECT_CORNERS;
    }

    /** XZ containment test (Y ignored), matching TrackBoundsParser and Track. */
    public static boolean containsXz(List<Vec3i> rect, int x, int z) {
        if (rect == null || rect.isEmpty()) return false;
        int minX = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE;
        int minZ = Integer.MAX_VALUE, maxZ = Integer.MIN_VALUE;
        for (Vec3i corner : rect) {
            if (corner == null) return false;
            minX = Math.min(minX, corner.x());
            maxX = Math.max(maxX, corner.x());
            minZ = Math.min(minZ, corner.z());
            maxZ = Math.max(maxZ, corner.z());
        }
        return x >= minX && x <= maxX && z >= minZ && z <= maxZ;
    }

    // -------------------------------------------------------------------------
    // Model validation
    // -------------------------------------------------------------------------

    private static ValidationResult validateModel(
            String name, String worldName, String towerPlaceMaterial,
            Vec3i lobbyLocation, Vec3i playerSpawn, List<Vec3i> trackSpawns,
            List<Vec3i> trackBounds, List<List<Vec3i>> trackBoundsPerLane,
            List<List<Vec3i>> paths, List<List<List<Vec3i>>> pathsPerLane) {
        return validateModel(true, name, worldName, towerPlaceMaterial,
                lobbyLocation, playerSpawn, trackSpawns, trackBounds, trackBoundsPerLane,
                paths, pathsPerLane);
    }

    private static ValidationResult validateModel(
            boolean checkName, String name, String worldName, String towerPlaceMaterial,
            Vec3i lobbyLocation, Vec3i playerSpawn, List<Vec3i> trackSpawns,
            List<Vec3i> trackBounds, List<List<Vec3i>> trackBoundsPerLane,
            List<List<Vec3i>> paths, List<List<List<Vec3i>>> pathsPerLane) {
        List<String> errors = new ArrayList<>();

        if (checkName) errors.addAll(validateArenaName(name).errors());

        if (worldName == null || worldName.isBlank()) {
            errors.add("worldName: must be set (non-blank string)");
        }
        if (towerPlaceMaterial == null || towerPlaceMaterial.isBlank()) {
            errors.add("towerPlaceMaterial: must be set (e.g. GRASS_BLOCK)");
        } else if (!MATERIAL_NAME_PATTERN.matcher(towerPlaceMaterial).matches()) {
            errors.add("towerPlaceMaterial: '" + towerPlaceMaterial
                    + "' is not a valid material key (" + MATERIAL_NAME_PATTERN.pattern() + ")");
        }

        if (lobbyLocation != null) validateCoordinate(lobbyLocation, "lobbyLocation", errors);
        if (playerSpawn != null) validateCoordinate(playerSpawn, "playerSpawn", errors);

        if (trackSpawns == null || trackSpawns.size() < MIN_LANES || trackSpawns.size() > MAX_LANES) {
            int count = trackSpawns == null ? 0 : trackSpawns.size();
            errors.add("trackSpawns: expected " + MIN_LANES + ".." + MAX_LANES
                    + " lanes, got " + count);
        }
        int laneCount = trackSpawns == null ? 0 : trackSpawns.size();
        if (trackSpawns != null) {
            for (int i = 0; i < trackSpawns.size(); i++) {
                validateCoordinate(trackSpawns.get(i), "trackSpawns[" + i + "]", errors);
            }
        }

        // Bounds: shared and/or per-lane. Both must be valid when present, because
        // Track prefers per-lane and falls back to shared if per-lane is broken.
        boolean hasSharedBounds = trackBounds != null;
        boolean hasPerLaneBounds = trackBoundsPerLane != null;
        if (!hasSharedBounds && !hasPerLaneBounds) {
            errors.add("missing geometry: provide 'trackBounds' or 'trackBoundsPerLane'");
        }
        if (hasSharedBounds) validateRectangle(trackBounds, "trackBounds", errors);
        if (hasPerLaneBounds) {
            if (laneCount > 0 && trackBoundsPerLane.size() != laneCount) {
                errors.add("trackBoundsPerLane: expected " + laneCount
                        + " rectangles (one per trackSpawn), got " + trackBoundsPerLane.size());
            } else if (laneCount == 0) {
                errors.add("trackBoundsPerLane: cannot validate lane count without trackSpawns");
            }
            for (int i = 0; i < trackBoundsPerLane.size(); i++) {
                validateRectangle(trackBoundsPerLane.get(i), "trackBoundsPerLane[" + i + "]", errors);
            }
        }

        // Paths: shared and/or per-lane, with the same >= 2 waypoint rule everywhere.
        boolean hasSharedPaths = paths != null;
        boolean hasPerLanePaths = pathsPerLane != null;
        if (!hasSharedPaths && !hasPerLanePaths) {
            errors.add("missing geometry: provide 'paths' or 'pathsPerLane'");
        }
        if (hasSharedPaths) validatePaths(paths, "paths", errors);
        if (hasPerLanePaths) {
            if (laneCount > 0 && pathsPerLane.size() != laneCount) {
                errors.add("pathsPerLane: expected " + laneCount
                        + " lane path lists (one per trackSpawn), got " + pathsPerLane.size());
            } else if (laneCount == 0) {
                errors.add("pathsPerLane: cannot validate lane count without trackSpawns");
            }
            for (int i = 0; i < pathsPerLane.size(); i++) {
                validatePaths(pathsPerLane.get(i), "pathsPerLane[" + i + "]", errors);
            }
        }

        return ValidationResult.of(errors);
    }

    private static void validateCoordinate(Vec3i point, String path, List<String> errors) {
        if (point == null) {
            errors.add(path + ": missing [x, y, z] coordinate");
            return;
        }
        if (Math.abs(point.x()) > MAX_COORD_XZ || Math.abs(point.z()) > MAX_COORD_XZ
                || point.y() < MIN_COORD_Y || point.y() > MAX_COORD_Y) {
            errors.add(path + ": coordinate [" + point.x() + ", " + point.y() + ", " + point.z()
                    + "] out of range (x/z within +/-" + MAX_COORD_XZ + ", y within "
                    + MIN_COORD_Y + ".." + MAX_COORD_Y + ")");
        }
    }

    private static void validateRectangle(List<Vec3i> rect, String path, List<String> errors) {
        if (rect == null || rect.size() != RECT_CORNERS) {
            int count = rect == null ? 0 : rect.size();
            errors.add(path + ": expected exactly " + RECT_CORNERS + " [x, y, z] corners, got " + count);
            return;
        }
        for (int i = 0; i < RECT_CORNERS; i++) {
            validateCoordinate(rect.get(i), path + "[" + i + "]", errors);
        }
        if (!isValidRectangle(rect)) {
            errors.add(path + ": 4 corners must form a non-degenerate axis-aligned rectangle in XZ"
                    + " (2 distinct x values, 2 distinct z values, 4 distinct corners)");
        }
    }

    private static void validatePaths(List<List<Vec3i>> paths, String path, List<String> errors) {
        if (paths == null || paths.isEmpty()) {
            errors.add(path + ": must define at least one path");
            return;
        }
        for (int i = 0; i < paths.size(); i++) {
            List<Vec3i> waypoints = paths.get(i);
            String label = path + "[" + i + "]";
            if (waypoints == null || waypoints.size() < MIN_WAYPOINTS) {
                errors.add(label + ": path needs at least " + MIN_WAYPOINTS
                        + " waypoints, got " + (waypoints == null ? 0 : waypoints.size()));
                continue;
            }
            for (int j = 0; j < waypoints.size(); j++) {
                validateCoordinate(waypoints.get(j), label + "[" + j + "]", errors);
            }
            for (int j = 1; j < waypoints.size(); j++) {
                Vec3i prev = waypoints.get(j - 1);
                Vec3i curr = waypoints.get(j);
                if (prev != null && curr != null && prev.equals(curr)) {
                    errors.add(label + "[" + j + "]: consecutive duplicate waypoint " + curr);
                }
            }
        }
    }

    private static String describe(Object value) {
        if (value == null) return "null";
        String text = value.getClass().getSimpleName();
        if (value instanceof List<?> list) {
            return text + "(size=" + list.size() + ")";
        }
        String rendered = String.valueOf(value);
        if (rendered.length() > 80) rendered = rendered.substring(0, 77) + "...";
        return text + "(" + rendered + ")";
    }
}
