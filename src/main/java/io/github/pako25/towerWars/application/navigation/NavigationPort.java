package io.github.pako25.towerWars.application.navigation;

/**
 * Port isolating every pathfinding operation from the single NMS adapter.
 *
 * <p>Gameplay code (mobs, abilities, towers) depends only on this interface,
 * so unit tests can supply a deterministic fake navigator without loading
 * CraftBukkit/NMS classes.</p>
 */
public interface NavigationPort {

    void startNavigation();

    int resumeFromNearestWaypoint();

    int getNearestWaypointIndex();

    double getPathLeft();

    void teleportBack();

    void walkBackwards(int duration);

    void idiNaprej();

    void skipBlocks(int amount);

    boolean isNavigationStarted();

    /** True when the native path is absent or already finished. */
    boolean isNavigationDone();

    /** Stops the native path without touching any NMS type in callers. */
    void stopNavigation();

    boolean isHodiNazaj();

    double getLastPathLeft();

    void setHodiNazaj(boolean hodiNazaj);

    int getHodiNazajTimer();

    void decreaseHodiNazajTimer();
}
