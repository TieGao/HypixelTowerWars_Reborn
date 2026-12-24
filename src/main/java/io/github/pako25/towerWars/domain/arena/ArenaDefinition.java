package io.github.pako25.towerWars.domain.arena;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Immutable, pure-Java snapshot of an arena configuration.
 *
 * <p>Holds both the legacy shared geometry ({@code trackBounds} / {@code paths})
 * and the per-lane geometry ({@code trackBoundsPerLane} / {@code pathsPerLane})
 * so that a save can never silently drop or shadow the sections the runtime
 * ({@code Track}) actually prefers. Every list is defensively copied on
 * construction and on read; no Bukkit types are referenced.</p>
 *
 * <p>{@code name} is the arena identifier (file name / {@code config.yml} arenas
 * entry), not a top-level key inside {@code <arenaName>.yml}.</p>
 */
public record ArenaDefinition(
        String name,
        String worldName,
        boolean enabled,
        Vec3i lobbyLocation,
        Vec3i playerSpawn,
        List<Vec3i> trackSpawns,
        List<Vec3i> trackBounds,
        List<List<Vec3i>> trackBoundsPerLane,
        List<List<Vec3i>> paths,
        List<List<List<Vec3i>>> pathsPerLane,
        String towerPlaceMaterial) {

    public ArenaDefinition {
        trackSpawns = ArenaCopies.points(trackSpawns);
        trackBounds = ArenaCopies.points(trackBounds);
        trackBoundsPerLane = ArenaCopies.rects(trackBoundsPerLane);
        paths = ArenaCopies.pathLists(paths);
        pathsPerLane = ArenaCopies.lanePathLists(pathsPerLane);
    }

    /** Parses and validates a raw arena YAML mapping into an immutable definition. */
    public static ArenaDefinition fromYamlMap(String name, Map<String, Object> raw) {
        ValidationResult result = ArenaGeometryValidator.validateYamlMap(name, raw);
        if (!result.isValid()) {
            throw new IllegalArgumentException("Invalid arena '" + name + "': "
                    + result.joinedErrors("; "));
        }
        return new ArenaDefinition(
                name,
                (String) raw.get("worldName"),
                Boolean.TRUE.equals(raw.get("enabled")),
                raw.get("lobbyLocation") == null
                        ? null : ArenaGeometryValidator.parsePoint(raw.get("lobbyLocation")),
                raw.get("playerSpawn") == null
                        ? null : ArenaGeometryValidator.parsePoint(raw.get("playerSpawn")),
                parsePointList(raw.get("trackSpawns")),
                raw.get("trackBounds") == null
                        ? null : ArenaGeometryValidator.parseRect(raw.get("trackBounds")),
                parsePerLaneRects(raw.get("trackBoundsPerLane")),
                raw.get("paths") == null
                        ? null : ArenaGeometryValidator.parsePaths(raw.get("paths")),
                parsePerLanePaths(raw.get("pathsPerLane")),
                (String) raw.get("towerPlaceMaterial"));
    }

    private static List<Vec3i> parsePointList(Object raw) {
        if (!(raw instanceof List<?> list)) return null;
        List<Vec3i> out = new ArrayList<>(list.size());
        for (Object item : list) out.add(ArenaGeometryValidator.parsePoint(item));
        return out;
    }

    private static List<List<Vec3i>> parsePerLaneRects(Object raw) {
        if (!(raw instanceof List<?> list)) return null;
        List<List<Vec3i>> out = new ArrayList<>(list.size());
        for (Object item : list) out.add(ArenaGeometryValidator.parseRect(item));
        return out;
    }

    private static List<List<List<Vec3i>>> parsePerLanePaths(Object raw) {
        if (!(raw instanceof List<?> list)) return null;
        List<List<List<Vec3i>>> out = new ArrayList<>(list.size());
        for (Object item : list) out.add(ArenaGeometryValidator.parsePaths(item));
        return out;
    }

    public ValidationResult validate() {
        return ArenaGeometryValidator.validate(this);
    }

    public boolean hasPerLaneBounds() {
        return trackBoundsPerLane != null && !trackBoundsPerLane.isEmpty();
    }

    public boolean hasPerLanePaths() {
        return pathsPerLane != null && !pathsPerLane.isEmpty();
    }

    /** Bounds for one lane, with the same precedence as {@code Track}: per-lane first, then shared. */
    public List<Vec3i> boundsForLane(int laneIndex) {
        if (hasPerLaneBounds() && laneIndex >= 0 && laneIndex < trackBoundsPerLane.size()) {
            return trackBoundsPerLane.get(laneIndex);
        }
        return trackBounds;
    }

    /** Paths for one lane, with the same precedence as {@code Track}: per-lane first, then shared. */
    public List<List<Vec3i>> pathsForLane(int laneIndex) {
        if (hasPerLanePaths() && laneIndex >= 0 && laneIndex < pathsPerLane.size()) {
            return pathsPerLane.get(laneIndex);
        }
        return paths;
    }

    /**
     * Plain-Java YAML-ready map for atomic persistence via Bukkit
     * {@code FileConfiguration.set} or SnakeYAML. Optional sections are omitted
     * rather than written as nulls. The arena name is not a key in the map.
     */
    public Map<String, Object> toYamlMap() {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("worldName", worldName);
        out.put("enabled", enabled);
        if (lobbyLocation != null) out.put("lobbyLocation", lobbyLocation.toYamlList());
        if (playerSpawn != null) out.put("playerSpawn", playerSpawn.toYamlList());
        if (towerPlaceMaterial != null) out.put("towerPlaceMaterial", towerPlaceMaterial);
        if (trackSpawns != null) out.put("trackSpawns", pointLists(trackSpawns));
        if (trackBounds != null) out.put("trackBounds", pointLists(trackBounds));
        if (trackBoundsPerLane != null) out.put("trackBoundsPerLane", rectLists(trackBoundsPerLane));
        if (paths != null) out.put("paths", pathLists(paths));
        if (pathsPerLane != null) out.put("pathsPerLane", lanePathLists(pathsPerLane));
        return out;
    }

    /** Deterministic YAML lines suitable for an atomic temp-file + replace save. */
    public List<String> toYamlLines() {
        List<String> lines = new ArrayList<>();
        for (Map.Entry<String, Object> entry : toYamlMap().entrySet()) {
            Object value = entry.getValue();
            if (value instanceof List<?> list) {
                lines.add(entry.getKey() + ":");
                emitSequence(list, "  - ", 2, lines);
            } else {
                lines.add(entry.getKey() + ": " + scalar(value));
            }
        }
        return lines;
    }

    /** Convenience: {@link #toYamlLines()} joined with LF and a trailing newline. */
    public String toYaml() {
        return String.join("\n", toYamlLines()) + "\n";
    }

    private static void emitSequence(List<?> seq, String firstPrefix, int itemIndent, List<String> out) {
        for (int i = 0; i < seq.size(); i++) {
            String prefix = (i == 0) ? firstPrefix : " ".repeat(itemIndent) + "- ";
            Object item = seq.get(i);
            if (item instanceof List<?> nested) {
                emitSequence(nested, prefix + "- ", itemIndent + 2, out);
            } else {
                out.add(prefix + scalar(item));
            }
        }
    }

    private static String scalar(Object value) {
        if (value instanceof Vec3i p) {
            return p.toYamlList().toString();
        }
        if (value instanceof List<?> list) {
            StringBuilder sb = new StringBuilder("[");
            for (int i = 0; i < list.size(); i++) {
                if (i > 0) sb.append(", ");
                sb.append(list.get(i));
            }
            return sb.append(']').toString();
        }
        if (value instanceof Boolean || value instanceof Number) {
            return String.valueOf(value);
        }
        String text = String.valueOf(value);
        return "\"" + text.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }

    private static List<List<Integer>> pointLists(List<Vec3i> points) {
        List<List<Integer>> out = new ArrayList<>(points.size());
        for (Vec3i p : points) out.add(p == null ? null : p.toYamlList());
        return out;
    }

    private static List<List<List<Integer>>> rectLists(List<List<Vec3i>> rects) {
        List<List<List<Integer>>> out = new ArrayList<>(rects.size());
        for (List<Vec3i> rect : rects) out.add(rect == null ? null : pointLists(rect));
        return out;
    }

    private static List<List<List<Integer>>> pathLists(List<List<Vec3i>> paths) {
        List<List<List<Integer>>> out = new ArrayList<>(paths.size());
        for (List<Vec3i> path : paths) out.add(path == null ? null : pointLists(path));
        return out;
    }

    private static List<List<List<List<Integer>>>> lanePathLists(List<List<List<Vec3i>>> lanes) {
        List<List<List<List<Integer>>>> out = new ArrayList<>(lanes.size());
        for (List<List<Vec3i>> lane : lanes) out.add(lane == null ? null : pathLists(lane));
        return out;
    }
}
