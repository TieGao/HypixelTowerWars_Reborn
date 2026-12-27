package io.github.pako25.towerWars.domain.mode;

import java.util.List;

/**
 * Splits a startable queue into lanes/teams. Implementations receive the
 * already party-ordered player list and return one group per lane.
 */
public interface TeamAllocator {

    <T> List<List<T>> allocate(List<T> players);
}
