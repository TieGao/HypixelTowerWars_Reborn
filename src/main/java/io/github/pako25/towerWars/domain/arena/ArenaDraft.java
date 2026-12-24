package io.github.pako25.towerWars.domain.arena;

import java.util.ArrayList;
import java.util.List;

/**
 * Mutable edit session for an arena, initialized from an {@link ArenaDefinition}
 * (or empty for a new arena).
 *
 * <p>The source definition is never mutated. Every getter returns a defensive
 * copy, so external code cannot change the draft by holding onto a returned
 * list. {@link #validate()} runs the shared {@link ArenaGeometryValidator} with
 * no UI side effects; {@link #freeze()} produces a deep-copy immutable
 * {@link ArenaDefinition} ready for atomic persistence.</p>
 */
public final class ArenaDraft {

    private String name;
    private String worldName;
    private boolean enabled;
    private Vec3i lobbyLocation;
    private Vec3i playerSpawn;
    private List<Vec3i> trackSpawns;
    private List<Vec3i> trackBounds;
    private List<List<Vec3i>> trackBoundsPerLane;
    private List<List<Vec3i>> paths;
    private List<List<List<Vec3i>>> pathsPerLane;
    private String towerPlaceMaterial;

    /** Creates an empty draft for a brand-new arena. */
    public ArenaDraft() {
    }

    /** Deep-copies an existing definition into an independent edit session. */
    public ArenaDraft(ArenaDefinition source) {
        if (source == null) return;
        this.name = source.name();
        this.worldName = source.worldName();
        this.enabled = source.enabled();
        this.lobbyLocation = source.lobbyLocation();
        this.playerSpawn = source.playerSpawn();
        this.trackSpawns = ArenaCopies.mutablePoints(source.trackSpawns());
        this.trackBounds = ArenaCopies.mutablePoints(source.trackBounds());
        this.trackBoundsPerLane = ArenaCopies.mutableRects(source.trackBoundsPerLane());
        this.paths = ArenaCopies.mutablePathLists(source.paths());
        this.pathsPerLane = ArenaCopies.mutableLanePathLists(source.pathsPerLane());
        this.towerPlaceMaterial = source.towerPlaceMaterial();
    }

    public static ArenaDraft forNewArena(String name) {
        ArenaDraft draft = new ArenaDraft();
        draft.setName(name);
        return draft;
    }

    // -------------------------------------------------------------------------
    // Read access (defensive copies)
    // -------------------------------------------------------------------------

    public String getName() { return name; }
    public String getWorldName() { return worldName; }
    public boolean isEnabled() { return enabled; }
    public Vec3i getLobbyLocation() { return lobbyLocation; }
    public Vec3i getPlayerSpawn() { return playerSpawn; }
    public String getTowerPlaceMaterial() { return towerPlaceMaterial; }

    public List<Vec3i> getTrackSpawns() { return ArenaCopies.points(trackSpawns); }
    public List<Vec3i> getTrackBounds() { return ArenaCopies.points(trackBounds); }
    public List<List<Vec3i>> getTrackBoundsPerLane() { return ArenaCopies.rects(trackBoundsPerLane); }
    public List<List<Vec3i>> getPaths() { return ArenaCopies.pathLists(paths); }
    public List<List<List<Vec3i>>> getPathsPerLane() { return ArenaCopies.lanePathLists(pathsPerLane); }

    public boolean hasPerLaneBounds() { return trackBoundsPerLane != null && !trackBoundsPerLane.isEmpty(); }
    public boolean hasPerLanePaths() { return pathsPerLane != null && !pathsPerLane.isEmpty(); }
    public int laneCount() { return trackSpawns == null ? 0 : trackSpawns.size(); }

    /** Bounds for one lane with runtime precedence: per-lane first, then shared. */
    public List<Vec3i> boundsForLane(int laneIndex) {
        if (hasPerLaneBounds() && laneIndex >= 0 && laneIndex < trackBoundsPerLane.size()) {
            return ArenaCopies.points(trackBoundsPerLane.get(laneIndex));
        }
        return getTrackBounds();
    }

    /** Paths for one lane with runtime precedence: per-lane first, then shared. */
    public List<List<Vec3i>> pathsForLane(int laneIndex) {
        if (hasPerLanePaths() && laneIndex >= 0 && laneIndex < pathsPerLane.size()) {
            return ArenaCopies.pathLists(pathsPerLane.get(laneIndex));
        }
        return getPaths();
    }

    // -------------------------------------------------------------------------
    // Scalar and spawn setters (used by the editor)
    // -------------------------------------------------------------------------

    public void setName(String name) { this.name = name; }
    public void setWorldName(String worldName) { this.worldName = worldName; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
    public void setLobbyLocation(Vec3i lobbyLocation) { this.lobbyLocation = lobbyLocation; }
    public void setPlayerSpawn(Vec3i playerSpawn) { this.playerSpawn = playerSpawn; }
    public void setTowerPlaceMaterial(String towerPlaceMaterial) { this.towerPlaceMaterial = towerPlaceMaterial; }

    public void setTrackSpawns(List<Vec3i> trackSpawns) {
        this.trackSpawns = ArenaCopies.mutablePoints(trackSpawns);
    }

    public void addTrackSpawn(Vec3i spawn) {
        if (trackSpawns == null) trackSpawns = new ArrayList<>();
        trackSpawns.add(spawn);
    }

    public Vec3i removeTrackSpawn(int index) {
        checkNonNull(trackSpawns, "trackSpawns");
        return trackSpawns.remove(index);
    }

    public Vec3i removeLastTrackSpawn() {
        checkNonNull(trackSpawns, "trackSpawns");
        return trackSpawns.removeLast();
    }

    // -------------------------------------------------------------------------
    // Shared rectangle setters
    // -------------------------------------------------------------------------

    public void setTrackBounds(List<Vec3i> trackBounds) {
        this.trackBounds = ArenaCopies.mutablePoints(trackBounds);
    }

    public void setTrackBound(int index, Vec3i corner) {
        if (trackBounds == null) trackBounds = new ArrayList<>();
        while (trackBounds.size() <= index) trackBounds.add(null);
        trackBounds.set(index, corner);
    }

    public void addTrackBound(Vec3i corner) {
        if (trackBounds == null) trackBounds = new ArrayList<>();
        trackBounds.add(corner);
    }

    public Vec3i removeLastTrackBound() {
        checkNonNull(trackBounds, "trackBounds");
        return trackBounds.removeLast();
    }

    // -------------------------------------------------------------------------
    // Per-lane rectangle setters
    // -------------------------------------------------------------------------

    public void setTrackBoundsPerLane(List<List<Vec3i>> trackBoundsPerLane) {
        this.trackBoundsPerLane = ArenaCopies.mutableRects(trackBoundsPerLane);
    }

    /** Sets one lane's rectangle; creates the per-lane section if needed. */
    public void setLaneBounds(int laneIndex, List<Vec3i> rect) {
        if (trackBoundsPerLane == null) trackBoundsPerLane = new ArrayList<>();
        while (trackBoundsPerLane.size() <= laneIndex) trackBoundsPerLane.add(null);
        trackBoundsPerLane.set(laneIndex, ArenaCopies.mutablePoints(rect));
    }

    /** Removes the per-lane section so edits to shared {@code trackBounds} take effect. */
    public void clearPerLaneBounds() {
        this.trackBoundsPerLane = null;
    }

    // -------------------------------------------------------------------------
    // Shared path setters
    // -------------------------------------------------------------------------

    public void setPaths(List<List<Vec3i>> paths) {
        this.paths = ArenaCopies.mutablePathLists(paths);
    }

    public void setPath(int pathIndex, List<Vec3i> waypoints) {
        if (paths == null) paths = new ArrayList<>();
        while (paths.size() <= pathIndex) paths.add(null);
        paths.set(pathIndex, ArenaCopies.mutablePoints(waypoints));
    }

    public void addPath(List<Vec3i> waypoints) {
        if (paths == null) paths = new ArrayList<>();
        paths.add(ArenaCopies.mutablePoints(waypoints));
    }

    public List<Vec3i> removePath(int pathIndex) {
        checkNonNull(paths, "paths");
        return paths.remove(pathIndex);
    }

    public void addWaypoint(int pathIndex, Vec3i waypoint) {
        checkNonNull(paths, "paths");
        if (pathIndex < 0 || pathIndex >= paths.size()) {
            throw new IndexOutOfBoundsException("path index " + pathIndex + " out of range [0, " + paths.size() + ")");
        }
        if (paths.get(pathIndex) == null) paths.set(pathIndex, new ArrayList<>());
        paths.get(pathIndex).add(waypoint);
    }

    public Vec3i removeWaypoint(int pathIndex, int waypointIndex) {
        checkNonNull(paths, "paths");
        if (pathIndex < 0 || pathIndex >= paths.size() || paths.get(pathIndex) == null) {
            throw new IndexOutOfBoundsException("no path at index " + pathIndex);
        }
        return paths.get(pathIndex).remove(waypointIndex);
    }

    // -------------------------------------------------------------------------
    // Per-lane path setters
    // -------------------------------------------------------------------------

    public void setPathsPerLane(List<List<List<Vec3i>>> pathsPerLane) {
        this.pathsPerLane = ArenaCopies.mutableLanePathLists(pathsPerLane);
    }

    /** Sets one lane's path list; creates the per-lane section if needed. */
    public void setLanePaths(int laneIndex, List<List<Vec3i>> lanePaths) {
        if (pathsPerLane == null) pathsPerLane = new ArrayList<>();
        while (pathsPerLane.size() <= laneIndex) pathsPerLane.add(null);
        pathsPerLane.set(laneIndex, ArenaCopies.mutablePathLists(lanePaths));
    }

    /** Removes the per-lane section so edits to shared {@code paths} take effect. */
    public void clearPerLanePaths() {
        this.pathsPerLane = null;
    }

    // -------------------------------------------------------------------------
    // Validation and immutable snapshot
    // -------------------------------------------------------------------------

    public ValidationResult validate() {
        return ArenaGeometryValidator.validate(this);
    }

    /** Produces a deep-copy immutable {@link ArenaDefinition} of the current draft. */
    public ArenaDefinition freeze() {
        return new ArenaDefinition(
                name, worldName, enabled, lobbyLocation, playerSpawn,
                getTrackSpawns(), getTrackBounds(), getTrackBoundsPerLane(),
                getPaths(), getPathsPerLane(), towerPlaceMaterial);
    }

    private static void checkNonNull(List<?> list, String field) {
        if (list == null) throw new IllegalStateException(field + " has not been initialized");
    }
}
