package io.github.pako25.towerWars.infrastructure.navigation;

import io.github.pako25.towerWars.arena.TWMob;
import io.github.pako25.towerWars.application.navigation.NavigationResumeRules;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.Path;
import org.bukkit.Location;
import org.bukkit.craftbukkit.entity.CraftLivingEntity;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.ListIterator;

public final class NmsPathNavigator implements io.github.pako25.towerWars.application.navigation.NavigationPort {
    private PathNavigation navigation;
    private final ArrayList<Vector> path;
    private final Location trackSpawn;
    private final TWMob twMob;
    private boolean walkingBack = false;
    private double lastPathLeft = 0;
    private int walkingBackTimer = 0;
    /** False until a vanilla path was successfully built and handed to the navigator. */
    private boolean navigationStarted = false;

    public NmsPathNavigator(ArrayList<Vector> path, Location trackSpawn, TWMob twMob) {
        this.path = path;
        this.trackSpawn = trackSpawn;
        this.twMob = twMob;
    }

    public void startNavigation() {
        // The constructor schedules this 3 ticks later. The mob may already be
        // dead (killed mini zombie) or removed by closeTrack()/gameEnd() by
        // then; touching its navigation would NPE on an invalid entity.
        if (!twMob.isAlive() || twMob.getCreature() == null || !twMob.getCreature().isValid()) {
            return;
        }
        navigation = ((PathfinderMob) ((CraftLivingEntity) twMob.getNavigatableCreature()).getHandle()).getNavigation();
        navigation.setCanFloat(true);
        if (path.size() < 2) {
            navigationStarted = false;
            warn("path has fewer than 2 waypoints; navigation not started for " + twMob.getMobType());
            return;
        }
        Path navigationPath = null;
        for (int i = 1; i < path.size(); i++) {
            Vector waypoint = path.get(i);
            Location goal = trackSpawn.clone().add(waypoint).add(0.5, 0, 0.5);
            if (i == 1) {
                navigationPath = createPathOrNull(goal.getBlockX(), goal.getBlockY(), goal.getBlockZ());
                if (navigationPath == null) {
                    navigationStarted = false;
                    return;
                }
                navigationPath.nodes.clear();
            }
            navigationPath.nodes.add(new Node(goal.getBlockX(), goal.getBlockY(), goal.getBlockZ()));
        }

        if (navigationPath == null) {
            navigationStarted = false;
            return;
        }
        navigationStarted = navigation.moveTo(navigationPath, Math.sqrt(twMob.getSpeed()));
    }

    /**
     * Resumes navigation from the waypoint after the one nearest to the mob's
     * current position. Starting at the nearest waypoint can give vanilla
     * navigation a sub-block goal that it finishes immediately, trapping the
     * mob in a retry loop. If the next waypoint cannot be reached, tries each
     * following waypoint in order; when none is reachable falls back to a full
     * startNavigation() from the beginning.
     *
     * @return the index the resumed path was built from, or -1 if the fallback
     *         startNavigation() was used
     */
    public int resumeFromNearestWaypoint() {
        if (navigation == null || path.isEmpty()) {
            startNavigation();
            return -1;
        }

        int nearestIndex = getNearestWaypointIndex();
        int startIndex = NavigationResumeRules.nextResumeIndex(nearestIndex, path.size());
        for (int index = startIndex; index < path.size(); index++) {
            if (moveToWaypoint(index)) {
                return index;
            }
        }
        // Nothing ahead is reachable (or the mob is in a wall); retry from the
        // beginning, which also resets the navigationStarted flag on failure.
        startNavigation();
        return -1;
    }

    /**
     * Index of the path waypoint closest to the mob's current position. The
     * path is stored relative to trackSpawn, so every waypoint is converted to
     * an absolute Location before comparing.
     */
    public int getNearestWaypointIndex() {
        if (path.isEmpty()) return -1;
        Location current = twMob.getLocation();
        int nearestIndex = 0;
        double nearestDistance = Double.MAX_VALUE;
        for (int i = 0; i < path.size(); i++) {
            Location waypoint = trackSpawn.clone().add(path.get(i));
            double dx = current.getX() - waypoint.getX();
            double dy = current.getY() - waypoint.getY();
            double dz = current.getZ() - waypoint.getZ();
            double distance = dx * dx + dy * dy + dz * dz;
            if (distance < nearestDistance) {
                nearestDistance = distance;
                nearestIndex = i;
            }
        }
        return nearestIndex;
    }

    /**
     * Builds and starts a path whose nodes are path[startIndex..end].
     *
     * @return true when moveTo() accepted the rebuilt path
     */
    private boolean moveToWaypoint(int startIndex) {
        if (navigation == null || startIndex < 0 || startIndex >= path.size()) return false;

        Vector firstWaypoint = path.get(startIndex);
        Location firstGoal = trackSpawn.clone().add(firstWaypoint).add(0.5, 0, 0.5);
        // Resume probing is retried every 2 seconds; log only the eventual
        // TWMob-level warning instead of one line per unreachable waypoint.
        Path resumedPath = createPathOrNull(firstGoal.getBlockX(), firstGoal.getBlockY(), firstGoal.getBlockZ(), false);
        if (resumedPath == null) return false;

        resumedPath.nodes.clear();
        for (int i = startIndex; i < path.size(); i++) {
            Location goal = trackSpawn.clone().add(path.get(i)).add(0.5, 0, 0.5);
            resumedPath.nodes.add(new Node(goal.getBlockX(), goal.getBlockY(), goal.getBlockZ()));
        }
        navigation.stop();
        navigationStarted = navigation.moveTo(resumedPath, Math.sqrt(twMob.getSpeed()));
        return navigationStarted;
    }

    public double getPathLeft() {
        if (navigation == null || !navigationStarted) return 0;
        if (walkingBack) return lastPathLeft;
        Path currentPath = navigation.getPath();
        if (currentPath == null) return 0;
        List<Node> nodeList = currentPath.nodes;
        if (nodeList == null) return 0;
        Node nextNode = nextNodeOrNull(currentPath);
        if (nextNode == null) return 0;
        double pathLeft = customVectorDistance(twMob.getLocation().toVector(), nodeToVector(nextNode));

        ListIterator<Node> it = nodeList.listIterator();
        while (it.hasNext()) {
            Node node = it.next();
            if (node.x == nextNode.x && node.z == nextNode.z) break;
        }
        Node previousNode = nextNode;
        int i = 1;
        while (it.hasNext()) {
            i++;
            Node currentNode = it.next();
            pathLeft = pathLeft + customVectorDistance(nodeToVector(previousNode), nodeToVector(currentNode));
            previousNode = currentNode;
        }
        lastPathLeft = pathLeft;
        return pathLeft;
    }

    private Vector nodeToVector(Node node) {
        return new Vector(node.x, node.y, node.z);
    }

    private double customVectorDistance(Vector v1, Vector v2) {
        double dx = Math.abs(v1.getX() - v2.getX());
        double dz = Math.abs(v1.getZ() - v2.getZ());
        return dx + dz;
    }

    public void teleportBack() {
        twMob.getNavigatableCreature().teleport(trackSpawn.clone().add(path.getFirst()));
        if (twMob.getMobType().usesCustomNavigator()) {
            twMob.getNavigatableCreature().removePassenger(twMob.getCreature());
            twMob.getCreature().teleport(trackSpawn.clone().add(path.getFirst()));
            twMob.getNavigatableCreature().teleport(trackSpawn.clone().add(path.getFirst()));
            twMob.getNavigatableCreature().addPassenger(twMob.getCreature());
        }
        if (navigation != null) navigation.stop();
        startNavigation();
    }

    public void walkBackwards(int duration) {
        if (walkingBack) {
            walkingBackTimer = duration;
            return;
        }

        if (navigation == null || navigation.getPath() == null) {
            startNavigation();
            return;
        }
        Node nextNode = nextNodeOrNull(navigation.getPath());
        if (nextNode == null) {
            startNavigation();
            return;
        }
        List<Node> previousNodes = new ArrayList<>();
        for (Vector waypoint : path) {
            Location goal = trackSpawn.clone().add(waypoint).add(0.5, 0, 0.5);
            Node node = new Node(goal.getBlockX(), goal.getBlockY(), goal.getBlockZ());
            if (node.equals(nextNode)) break;
            previousNodes.add(node);
        }
        Collections.reverse(previousNodes);
        Location spawn = trackSpawn.clone().add(path.getFirst());
        previousNodes.add(new Node(spawn.getBlockX(), spawn.getBlockY(), spawn.getBlockZ())); //doda spawn če ga obrne čisto na začetku
        navigation.stop();

        //novi path za nazaj
        Path backwardsPath = createPathOrNull(nextNode.x, nextNode.y, nextNode.z);
        if (backwardsPath == null) {
            walkingBack = false;
            startNavigation();
            return;
        }
        backwardsPath.nodes.clear();
        backwardsPath.nodes.addAll(previousNodes);
        navigation.moveTo(backwardsPath, Math.sqrt(twMob.getSpeed()));

        walkingBackTimer = duration;
        walkingBack = true;
    }

    public void moveForward() {
        if (navigation == null || navigation.getPath() == null) {
            startNavigation();
            return;
        }
        Path currentPath = navigation.getPath();
        if (currentPath.getNextNodeIndex() == currentPath.nodes.size()) {
            startNavigation();
            return;
        }

        Node nextNode = nextNodeOrNull(currentPath);
        if (nextNode == null) {
            startNavigation();
            return;
        }
        navigation.stop();
        //novi path za naprej
        Path forwardPath = createPathOrNull(nextNode.x, nextNode.y, nextNode.z);
        if (forwardPath == null) {
            startNavigation();
            return;
        }
        forwardPath.nodes.clear();
        boolean reachedNextNode = false;
        for (Vector waypoint : path) {
            Location goal = trackSpawn.clone().add(waypoint).add(0.5, 0, 0.5);
            Node node = new Node(goal.getBlockX(), goal.getBlockY(), goal.getBlockZ());
            if (reachedNextNode) {
                forwardPath.nodes.add(node);
            }
            if (node.equals(nextNode)) {
                reachedNextNode = true;
            }
        }
        navigation.moveTo(forwardPath, Math.sqrt(twMob.getSpeed()));
    }

    public void skipBlocks(int amount) {
        if (navigation == null || navigation.getPath() == null) {
            startNavigation();
            return;
        }
        Location mobLocation = twMob.getLocation().clone();
        Node nextNode = nextNodeOrNull(navigation.getPath());
        if (nextNode == null) {
            startNavigation();
            return;
        }

        Vector mobLocationVector = mobLocation.toVector();
        Vector lastWaypoint = mobLocation.toVector();
        Vector nextWaypoint = nodeToVector(nextNode);
        double distance = customVectorDistance(lastWaypoint, nextWaypoint);

        if (distance >= amount) {
            Vector endVector = nextWaypoint.clone().subtract(lastWaypoint).normalize().multiply(amount);
            Location newPosition = mobLocationVector.clone().add(endVector).toLocation(mobLocation.getWorld());
            twMob.getCreature().teleport(newPosition);
            return;
        }

        Vector endVector = nextWaypoint.clone().subtract(lastWaypoint);

        int i = path.indexOf(nextWaypoint.clone().subtract(trackSpawn.toVector())) + 1;

        while (distance < amount && i < path.size()) {
            lastWaypoint = nextWaypoint;
            nextWaypoint = trackSpawn.clone().toVector().add(path.get(i));
            double segmentLength = customVectorDistance(lastWaypoint, nextWaypoint);
            distance += segmentLength;
            if (distance >= amount) {
                endVector.add(nextWaypoint.clone().subtract(lastWaypoint).normalize().multiply(segmentLength - (distance - amount)));
            } else {
                endVector.add(nextWaypoint.clone().subtract(lastWaypoint));
            }
            i++;
        }

        Location newPosition = mobLocationVector.clone().add(endVector).toLocation(mobLocation.getWorld());
        newPosition.setY(mobLocation.getY());
        navigation.stop();
        twMob.getCreature().teleport(newPosition);

        Path forwardPath = createPathOrNull(nextNode.x, nextNode.y, nextNode.z);
        if (forwardPath == null) {
            // The old code did forwardPath.nodes.clear() right here and crashed
            // with an NPE whenever the server could not build a path (observed
            // through TPOnHit/Endermite). Rebuilding from the current position is
            // the safest recovery.
            startNavigation();
            return;
        }
        forwardPath.nodes.clear();
        boolean reachedNextNode = false;
        forwardPath.nodes.add(new Node(nextWaypoint.getBlockX(), nextWaypoint.getBlockY(), nextWaypoint.getBlockZ()));
        for (Vector waypoint : path) {
            Vector absoluteVector = trackSpawn.clone().toVector().add(waypoint);
            if (reachedNextNode) {
                forwardPath.nodes.add(new Node(absoluteVector.getBlockX(), absoluteVector.getBlockY(), absoluteVector.getBlockZ()));
            }
            if (absoluteVector.equals(nextWaypoint)) {
                reachedNextNode = true;
            }
        }
        navigation.moveTo(forwardPath, Math.sqrt(twMob.getSpeed()));
    }

    public PathNavigation getNavigation() {
        return navigation;
    }

    public boolean isNavigationStarted() {
        return navigationStarted;
    }

    @Override
    public boolean isNavigationDone() {
        return navigation == null || navigation.isDone();
    }

    @Override
    public void stopNavigation() {
        if (navigation != null) navigation.stop();
    }

    public boolean isWalkingBack() {
        return walkingBack;
    }

    public double getLastPathLeft() {
        return lastPathLeft;
    }

    public void setWalkingBack(boolean walkingBack) {
        this.walkingBack = walkingBack;
    }

    public int getWalkingBackTimer() {
        return walkingBackTimer;
    }

    public void decreaseWalkingBackTimer() {
        walkingBackTimer--;
    }

    /**
     * createPath() legitimately returns null when the server cannot build a
     * path (unreachable node, chunk not loaded, pathfinder failure). Callers
     * must never dereference the result blindly.
     */
    private Path createPathOrNull(int x, int y, int z) {
        return createPathOrNull(x, y, z, true);
    }

    private Path createPathOrNull(int x, int y, int z, boolean logFailure) {
        Path created = navigation.createPath(x, y, z, 0);
        if (created == null && logFailure) {
            warn("createPath(" + x + ", " + y + ", " + z + ") returned null for "
                    + twMob.getMobType() + "; navigation will be retried");
        }
        return created;
    }

    /**
     * Returns the next node of a path, or null when the path is missing or has
     * already reached its end. Path#getNextNode() throws when nextNodeIndex is
     * past the node list, so callers must not use it raw while a path can be done.
     */
    private Node nextNodeOrNull(Path path) {
        if (path == null || path.nodes == null) return null;
        int nextNodeIndex = path.getNextNodeIndex();
        if (nextNodeIndex < 0 || nextNodeIndex >= path.nodes.size()) return null;
        return path.getNextNode();
    }

    private void warn(String message) {
        try {
            twMob.getTrack().getPlugin().getLogger().warning("NmsPathNavigator: " + message);
        } catch (RuntimeException ignored) {
            // Never let diagnostics break navigation.
        }
    }
}
